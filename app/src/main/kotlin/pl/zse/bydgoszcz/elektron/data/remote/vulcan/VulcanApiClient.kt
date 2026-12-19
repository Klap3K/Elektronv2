package pl.zse.bydgoszcz.elektron.data.remote.vulcan

import android.util.Log
import android.webkit.CookieManager
import okhttp3.Cookie
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import pl.zse.bydgoszcz.elektron.data.remote.http.OkHttpClientProvider.RetryCookies
import pl.zse.bydgoszcz.elektron.domain.model.SchoolEvent
import pl.zse.bydgoszcz.elektron.domain.model.SchoolEventType
import pl.zse.bydgoszcz.elektron.domain.model.StudentGrade
import pl.zse.bydgoszcz.elektron.domain.model.SubjectAttendance
import pl.zse.bydgoszcz.elektron.domain.model.VulcanAccount
import pl.zse.bydgoszcz.elektron.domain.model.VulcanRegistrationInput
import java.io.IOException
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.ReentrantLock
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Zarządza ciasteczkami sesyjnymi dla zapytań OkHttp do eduVULCAN:
 * - izoluje ciasteczka per host/domena i ścieżka (eduvulcan.pl vs uczen.eduvulcan.pl),
 * - zachowuje pełną kompatybilność ze starym formatem płaskich ciasteczek (`k=v; k2=v2`),
 * - wchłania nagłówki Set-Cookie (sliding expiration / rotacja tokenów) oraz synchronizuje je z CookieManagerem.
 */
internal class EduVulcanSessionCookieStore(
    initialHeader: String,
    private val syncToWebViewCookieManager: Boolean = true,
    private val legacyDomain: String? = null
) {
    private data class ScopedCookieEntry(
        val domain: String,
        val path: String,
        val hostOnly: Boolean,
        val name: String,
        val value: String,
        val expiresAtMillis: Long? = null,
        // Kolejność otrzymania wartości; najnowsza wygrywa przy tej samej nazwie ciasteczka.
        val seq: Long = 0L,
        val httpOnly: Boolean = false,
        val legacySymbolPath: Boolean = false
    ) {
        fun key(): String = "${domain.lowercase(Locale.ROOT)}|$path|${if (hostOnly) 1 else 0}|$name"

        fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
            expiresAtMillis != null && expiresAtMillis <= nowMs

        fun matches(url: HttpUrl): Boolean {
            if (isExpired()) return false
            val host = url.host.lowercase(Locale.ROOT)
            val d = domain.lowercase(Locale.ROOT)
            val domainMatches = if (hostOnly) {
                host == d
            } else {
                host == d || host.endsWith(".$d")
            }
            if (!domainMatches) return false
            val reqPath = url.encodedPath
            return if (path == "/") true
            else reqPath == path || reqPath.startsWith(if (path.endsWith("/")) path else "$path/")
        }

        fun specificityScore(): Int = (if (hostOnly) 10_000 else 0) + domain.length * 100 + path.length
    }

    private val unscopedCookies = LinkedHashMap<String, String>()
    private val scopedCookies = LinkedHashMap<String, ScopedCookieEntry>()
    private var nextSeq = 0L

    @Volatile
    var changed: Boolean = false
        private set

    init {
        mergeHeader(initialHeader, markChanged = false, restoreLegacyScope = true)
    }

    @Synchronized
    fun mergeHeader(rawHeader: String, markChanged: Boolean = false) {
        mergeHeader(rawHeader, markChanged, restoreLegacyScope = false)
    }

    private fun mergeHeader(rawHeader: String, markChanged: Boolean, restoreLegacyScope: Boolean) {
        if (rawHeader.isBlank()) return
        val lines = rawHeader.lines()
        for (line in lines) {
            val trimmedLine = line.trim()
            if (trimmedLine.isBlank()) continue
            if (trimmedLine.startsWith(SCOPE_PREFIX)) {
                val semiIdx = trimmedLine.indexOf(';')
                if (semiIdx <= SCOPE_PREFIX.length) continue
                val meta = trimmedLine.substring(SCOPE_PREFIX.length, semiIdx)
                val pair = trimmedLine.substring(semiIdx + 1).trim()
                val eq = pair.indexOf('=')
                if (eq <= 0) continue
                val name = pair.substring(0, eq).trim()
                val value = pair.substring(eq + 1).trim()
                if (name.isBlank()) continue
                val metaParts = meta.split("|")
                val domain = metaParts.getOrNull(0)?.trim().orEmpty().trimStart('.').lowercase(Locale.ROOT)
                val path = metaParts.getOrNull(1)?.trim().orEmpty().ifBlank { "/" }
                val hostOnly = metaParts.getOrNull(2)?.trim() == "1"
                val expiry = metaParts.getOrNull(3)?.trim().orEmpty()
                val expiresAtMillis = if (expiry.isBlank()) null else expiry.toLongOrNull() ?: continue
                if (!EduVulcanWebSecurity.isTrustedDiaryDomain(domain) || !isCookiePath(path)) continue
                if (expiresAtMillis != null && expiresAtMillis <= System.currentTimeMillis()) continue
                // Starszy zapis bez numeru sekwencji: kolejność wierszy jest kolejnością otrzymania.
                val persistedSeq = metaParts.getOrNull(4)?.trim()?.toLongOrNull()
                val seq = persistedSeq?.takeIf { it >= 0L } ?: ++nextSeq
                if (seq > nextSeq) nextSeq = seq
                val httpOnly = metaParts.getOrNull(5)?.trim() == "1"
                // WebView 2.3.1 zapisywał ścieżkę odczytu /<symbol> w trzyczęściowym zakresie.
                // Pełny stary zapis z sekwencją nie pozwala ustalić pochodzenia ścieżki.
                val legacySymbolPath = hostOnly && domain.startsWith("uczen.") && LEGACY_SYMBOL_PATH.matches(path) &&
                    (metaParts.getOrNull(6) == LEGACY_SYMBOL_SCOPE || (restoreLegacyScope && metaParts.size == 3))
                val entry = ScopedCookieEntry(
                    domain, path, hostOnly, name, value, expiresAtMillis, seq, httpOnly, legacySymbolPath
                )
                val k = entry.key()
                val prev = scopedCookies[k]
                if (prev?.copy(seq = seq) != entry) {
                    scopedCookies[k] = entry
                    if (markChanged) changed = true
                }
            } else {
                trimmedLine.split(";").forEach { part ->
                    val trimmed = part.trim()
                    val eq = trimmed.indexOf('=')
                    if (eq > 0) {
                        val k = trimmed.substring(0, eq).trim()
                        val v = trimmed.substring(eq + 1).trim()
                        if (k.isNotBlank()) mergeLegacyPair(k, v, markChanged)
                    }
                }
            }
        }
    }

    private fun mergeLegacyPair(name: String, value: String, markChanged: Boolean) {
        val domain = legacyDomain?.lowercase(Locale.ROOT)
        if (domain == null) {
            if (unscopedCookies.put(name, value) != value && markChanged) changed = true
            return
        }
        if (!EduVulcanWebSecurity.isTrustedDiaryDomain(domain)) return
        // Płaski zapis 2.x nie miał hosta. Odtwarzamy go tylko na dwóch hostach konta,
        // dla których WebView obsługiwał ten format, niezależnie od późniejszych rotacji.
        for (host in listOf(domain, "uczen.$domain")) {
            val entry = ScopedCookieEntry(host, "/", true, name, value)
            if (scopedCookies.putIfAbsent(entry.key(), entry) == null && markChanged) changed = true
        }
    }

    @Synchronized
    fun absorbSetCookies(setCookieHeaders: List<String>, sourceUrl: String) {
        if (setCookieHeaders.isEmpty()) return
        if (!EduVulcanWebSecurity.isTrustedUrl(sourceUrl)) return
        val parsedUrl = sourceUrl.toHttpUrlOrNull() ?: return
        val cm = if (syncToWebViewCookieManager) {
            runCatching { CookieManager.getInstance() }.getOrNull()
        } else null

        var absorbedAny = false
        for (rawCookie in setCookieHeaders) {
            val cookie = Cookie.parse(parsedUrl, rawCookie) ?: continue
            if (!EduVulcanWebSecurity.isTrustedDiaryDomain(cookie.domain) || !isCookiePath(cookie.path)) continue
            val entry = ScopedCookieEntry(
                domain = cookie.domain,
                path = cookie.path,
                hostOnly = cookie.hostOnly,
                name = cookie.name,
                value = cookie.value,
                expiresAtMillis = cookie.expiresAt.takeIf { cookie.persistent },
                httpOnly = cookie.httpOnly
            )
            val key = entry.key()
            // Root zastępuje historyczną kopię tylko na hoście i ścieżce bieżącego żądania.
            if (entry.path == "/" && scopedCookies.entries.removeAll { (_, stored) ->
                    stored.legacySymbolPath && stored.name == entry.name &&
                        stored.domain == parsedUrl.host && stored.matches(parsedUrl)
                }) {
                changed = true
            }
            if (entry.isExpired() || entry.value.isEmpty()) {
                val removedScoped = scopedCookies.remove(key) != null
                val removedUnscoped = unscopedCookies.remove(entry.name) != null
                if (removedScoped || removedUnscoped) {
                    changed = true
                }
            } else {
                val prev = scopedCookies[key]
                if (prev == null || prev.copy(seq = 0L) != entry) {
                    scopedCookies[key] = entry.copy(seq = ++nextSeq)
                    changed = true
                }
            }
            if (cm != null) {
                runCatching { cm.setCookie(sourceUrl, rawCookie) }
                absorbedAny = true
            }
        }
        if (absorbedAny && cm != null) {
            runCatching { cm.flush() }
        }
    }

    @Synchronized
    fun headerFor(url: HttpUrl): String =
        if (EduVulcanWebSecurity.isTrustedUrl(url.toString())) {
            mergeForHeader(scopedCookies.values.filter { it.matches(url) })
        } else ""

    @Synchronized
    fun hasCookies(): Boolean = unscopedCookies.isNotEmpty() || scopedCookies.values.any { !it.isExpired() }

    @Synchronized
    fun header(): String {
        val nowMs = System.currentTimeMillis()
        return mergeForHeader(scopedCookies.values.filter { !it.isExpired(nowMs) })
    }

    private fun mergeForHeader(candidates: List<ScopedCookieEntry>): String {
        data class Chosen(val value: String, val seq: Long, val specificity: Int)
        val chosen = LinkedHashMap<String, Chosen>()
        fun consider(name: String, value: String, seq: Long, specificity: Int) {
            val prev = chosen[name]
            // Najnowsza otrzymana wartość wygrywa; specyficzność rozstrzyga tylko remisy.
            if (prev == null || seq > prev.seq || (seq == prev.seq && specificity >= prev.specificity)) {
                chosen[name] = Chosen(value, seq, specificity)
            }
        }
        unscopedCookies.forEach { (name, value) -> consider(name, value, 0L, 0) }
        candidates.forEach { consider(it.name, it.value, it.seq, it.specificityScore()) }
        return chosen.entries.joinToString("; ") { "${it.key}=${it.value.value}" }
    }

    @Synchronized
    fun serialize(): String {
        val nowMs = System.currentTimeMillis()
        val liveScoped = scopedCookies.values.filter { !it.isExpired(nowMs) }
        if (liveScoped.isEmpty()) {
            return unscopedCookies.entries.joinToString("; ") { "${it.key}=${it.value}" }.ifEmpty { EMPTY_SNAPSHOT }
        }
        val lines = mutableListOf<String>()
        if (unscopedCookies.isNotEmpty()) {
            lines.add(unscopedCookies.entries.joinToString("; ") { "${it.key}=${it.value}" })
        }
        liveScoped.forEach { entry ->
            val expires = entry.expiresAtMillis?.toString().orEmpty()
            val suffix = when {
                entry.legacySymbolPath -> "|${if (entry.httpOnly) 1 else 0}|$LEGACY_SYMBOL_SCOPE"
                entry.httpOnly -> "|1"
                else -> ""
            }
            lines.add(
                "$SCOPE_PREFIX${entry.domain}|${entry.path}|${if (entry.hostOnly) 1 else 0}|$expires|${entry.seq}$suffix; " +
                    "${entry.name}=${entry.value}"
            )
        }
        return lines.joinToString("\n")
    }

    companion object {
        internal const val SCOPE_PREFIX = "@scope="
        // Ostatnie usunięcie też musi dotrzeć do DataStore zamiast reaktywować starsze konto.
        private const val EMPTY_SNAPSHOT = "${SCOPE_PREFIX}empty"
        private const val LEGACY_SYMBOL_SCOPE = "legacy-symbol"
        private val LEGACY_SYMBOL_PATH = Regex("/[A-Za-z0-9_-]+")

        private fun isCookiePath(path: String): Boolean =
            path.startsWith("/") && path.none { it == '|' || it == ';' || it.isISOControl() }

        fun semanticSignature(raw: String?): String {
            if (raw.isNullOrBlank()) return ""
            val store = EduVulcanSessionCookieStore(raw, syncToWebViewCookieManager = false)
            return store.serialize()
        }

        data class ScopedSeed(
            val domain: String,
            val path: String,
            val pair: String,
            val hostOnly: Boolean,
            val httpOnly: Boolean,
            val expiresAtMillis: Long?
        )

        fun parseScopedPairs(raw: String, legacyDomain: String? = null): List<ScopedSeed> {
            val store = EduVulcanSessionCookieStore(raw, syncToWebViewCookieManager = false, legacyDomain = legacyDomain)
            return store.scopedCookies.values.filterNot { it.isExpired() }.map {
                ScopedSeed(it.domain, it.path, "${it.name}=${it.value}", it.hostOnly, it.httpOnly, it.expiresAtMillis)
            }
        }
    }
}

private data class EduVulcanHttpResult(
    val code: Int,
    val finalUrl: String,
    val body: String
) {
    val isSuccessful: Boolean get() = code in 200..299
}

/**
 * Wyjątek oznaczający wygaśnięcie ciasteczek sesyjnych eduVULCAN (wymagane ciche odświeżenie sesji).
 */
class EduVulcanSessionExpiredException(message: String) : IOException(message)

/**
 * HTTP 403 od eduVULCAN: brak dostępu lub blokada po stronie serwera. Nie oznacza to automatycznie
 * wygaśnięcia sesji, więc nie kierujemy użytkownika do ponownego logowania.
 */
class EduVulcanAccessDeniedException(message: String) : IOException(message)

/**
 * Klient API eduVULCAN (uczen.eduvulcan.pl) oraz starszego API mobilnego VULCAN UONET+ (Hebe).
 * Obsługuje pobieranie sprawdzianów, kartkówek, zadań domowych oraz statystyk frekwencji.
 */
@Singleton
open class VulcanApiClient @Inject constructor(
    okHttp: OkHttpClient
) {

    private val okHttp = okHttp.newBuilder()
        .apply { interceptors().removeAll { it is okhttp3.logging.HttpLoggingInterceptor } }
        .cache(null)
        .followRedirects(false).followSslRedirects(false).build()

    private data class CachedContext(
        val baseUrl: String,
        val json: JSONObject,
        val verifiedAtMs: Long
    )

    private val latestCookiesByAccount = ConcurrentHashMap<String, String>()
    private val verifiedContextByAccount = ConcurrentHashMap<String, CachedContext>()

    // Jedno konto = jedna sesja: równoległe pobieranie ocen/frekwencji i sync w tle nie mogą
    // rotować ciasteczek nawzajem. Blokada jest per konto, więc różne konta się nie blokują.
    private val sessionLocks = ConcurrentHashMap<String, ReentrantLock>()
    private val lastRequestAtMs = AtomicLong(0L)

    private fun <T> withSessionLock(account: VulcanAccount, block: () -> Result<T>): Result<T> {
        val lock = sessionLocks.computeIfAbsent(accountCookieKey(account)) { ReentrantLock() }
        lock.lock()
        try {
            return block()
        } finally {
            lock.unlock()
        }
    }

    private fun throttleRequest() {
        while (true) {
            val old = lastRequestAtMs.get()
            val now = System.currentTimeMillis()
            val waitMs = REQUEST_MIN_GAP_MS - (now - old)
            if (waitMs <= 0L) {
                if (lastRequestAtMs.compareAndSet(old, now)) return
            } else {
                val targetTime = old + REQUEST_MIN_GAP_MS
                if (lastRequestAtMs.compareAndSet(old, targetTime)) {
                    try {
                        Thread.sleep(waitMs)
                    } catch (e: InterruptedException) {
                        Thread.currentThread().interrupt()
                        throw IOException("Przerwano oczekiwanie na serwer eduVULCAN.", e)
                    }
                    return
                }
            }
        }
    }

    private fun accountCookieKey(account: VulcanAccount): String =
        "${account.domain.ifBlank { "eduvulcan.pl" }}|${account.symbol.trim()}|${account.studentKey.ifBlank { account.token }.trim()}"

    fun latestCookiesFor(account: VulcanAccount): String =
        latestCookiesByAccount[accountCookieKey(account)] ?: account.cookiesHeader

    fun updateCachedCookies(account: VulcanAccount, cookiesHeader: String) {
        if (cookiesHeader.isNotBlank()) {
            latestCookiesByAccount[accountCookieKey(account)] = cookiesHeader
        }
    }

    internal fun cacheRefreshIfUnchanged(account: VulcanAccount, previous: String, fresh: String) {
        if (fresh.isBlank()) return
        val key = accountCookieKey(account)
        latestCookiesByAccount.compute(key) { _, cached ->
            if (cached == null || cached == previous) fresh else cached
        }
    }

    fun clearCachedCookies(account: VulcanAccount? = null) {
        if (account == null) {
            latestCookiesByAccount.clear()
            verifiedContextByAccount.clear()
        } else {
            val k = accountCookieKey(account)
            latestCookiesByAccount.remove(k)
            verifiedContextByAccount.remove(k)
        }
    }

    private fun accountBaseUrl(account: VulcanAccount): String? {
        val domain = account.domain.ifBlank { "eduvulcan.pl" }
        val symbol = account.symbol.trim()
        if (!EduVulcanWebSecurity.isTrustedDiaryDomain(domain)) return null
        if (!Regex("[A-Za-z0-9_-]+").matches(symbol)) return null
        val url = "https://uczen.$domain/$symbol"
        return url.takeIf { EduVulcanWebSecurity.isTrustedUrl(it) }
    }

    private fun apiUrl(value: String) = value.toHttpUrlOrNull()
        ?: throw IOException("Nieprawidłowy adres API VULCAN.")

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    /**
     * Pobiera sprawdziany, kartkówki i zadania domowe z konta eduVULCAN (lub starszego Hebe).
     */
    fun fetchEvents(account: VulcanAccount): Result<List<SchoolEvent>> {
        return if (account.isEduVulcan || account.restUrl.contains("uczen.")) {
            fetchEduVulcanEvents(account)
        } else {
            fetchHebeEvents(account)
        }
    }

    private fun createCookieStoreForAccount(account: VulcanAccount): EduVulcanSessionCookieStore? {
        val domain = account.domain.ifBlank { "eduvulcan.pl" }
        val saved = latestCookiesFor(account)
        if (saved.isBlank()) return null
        val store = EduVulcanSessionCookieStore(saved, legacyDomain = domain)
        if (store.hasCookies()) return store
        persistCookiesIfChanged(account, store)
        return null
    }

    /**
     * Pobiera sprawdziany, kartkówki, klasówki i zadania domowe z portalu uczen.eduvulcan.pl.
     */
    fun fetchEduVulcanEvents(account: VulcanAccount): Result<List<SchoolEvent>> =
        withSessionLock(account) { fetchEduVulcanEventsLocked(account) }

    private fun fetchEduVulcanEventsLocked(account: VulcanAccount): Result<List<SchoolEvent>> {
        val symbol = account.symbol.trim()
        val key = account.studentKey.ifBlank { account.token }.trim()
        val baseUrl = accountBaseUrl(account)
            ?: return Result.failure(IOException("Nieprawidłowa domena lub symbol konta eduVULCAN."))

        val cookieStore = createCookieStoreForAccount(account)
            ?: return Result.failure(EduVulcanSessionExpiredException("Brak ciasteczek sesji eduVULCAN."))

        val accountKey = accountCookieKey(account)
        try {
            // 1. Odświeżenie kontekstu na serwerze uczen.eduvulcan.pl (zapobiega błędom HTTP 403)
            warmUpAndVerifyContext(baseUrl, cookieStore, accountKey = accountKey)

            // 2. Pobranie listy sprawdzianów, prac klasowych, kartkówek i zadań domowych z szerokiego okna semestralnego
            val now = LocalDate.now()
            val startDate = minOf(now.withDayOfMonth(1).minusDays(1), now.minusDays(60))
            val dataOd = "${startDate}T00:00:00.000Z"
            val dataDo = "${now.plusDays(120)}T23:59:59.999Z"

            val listUrl = apiUrl("$baseUrl/api/SprawdzianyZadaniaDomowe")
                .newBuilder()
                .addQueryParameter("key", key)
                .addQueryParameter("dataOd", dataOd)
                .addQueryParameter("dataDo", dataDo)
                .build()

            val listRes = executeEduVulcanGet(
                url = listUrl,
                cookieStore = cookieStore,
                accept = "application/json, text/plain, */*",
                referer = "$baseUrl/App"
            )
            if (!listRes.isSuccessful) {
                return Result.failure(IOException("Błąd pobierania terminarza eduVULCAN (HTTP ${listRes.code})"))
            }

            val trimmed = listRes.body.trim()
            if (trimmed.isBlank()) {
                // Puste 200 nie jest potwierdzeniem "brak wydarzeń" - nie wolno nim wyczyścić magazynu.
                return Result.failure(IOException("Pusta odpowiedź terminarza eduVULCAN."))
            }

            val events = parseEduVulcanEventsJson(trimmed) { detailEndpoint, itemId ->
                fetchDetailJson(baseUrl, detailEndpoint, key, itemId, cookieStore)
            } ?: return Result.failure(IOException("Nieprawidłowa odpowiedź terminarza eduVULCAN."))

            return Result.success(events)
        } catch (e: EduVulcanSessionExpiredException) {
            return Result.failure(e)
        } catch (e: Exception) {
            return Result.failure(e)
        } finally {
            persistCookiesIfChanged(account, cookieStore)
        }
    }

    internal fun parseEduVulcanEventsJson(
        trimmed: String,
        detailProvider: (endpoint: String, itemId: String) -> JSONObject? = { _, _ -> null }
    ): List<SchoolEvent>? {
        if (trimmed.isBlank()) return emptyList()

        // Obsługa zarówno tablicy JSON z eduVULCAN, jak i obiektu opakowującego
        val itemsArray: JSONArray
        if (trimmed.startsWith("[")) {
            itemsArray = runCatching { JSONArray(trimmed) }.getOrNull() ?: return null
        } else if (trimmed.startsWith("{")) {
            val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return null
            val knownKeys = listOf("sprawdzianyZadaniaDomowe", "sprawdziany", "items", "lista")
            val items = obj.optJSONArray("sprawdzianyZadaniaDomowe")
                ?: obj.optJSONArray("sprawdziany")
                ?: obj.optJSONArray("items")
                ?: obj.optJSONArray("lista")
            if (items != null) {
                itemsArray = items
            } else {
                // Klucz istnieje, ale nie jest tablicą: uszkodzona odpowiedź, nie "zero wydarzeń".
                if (knownKeys.any { obj.has(it) }) return null
                if (obj.has("data") && obj.optJSONArray("data") == null) return null
                if (obj.has("Envelope") && obj.optJSONObject("Envelope") == null && obj.optJSONArray("Envelope") == null) return null
                if (obj.has("Data") && obj.optJSONArray("Data") == null) return null
                if (!obj.has("data") && !obj.has("Envelope") && !obj.has("Data")) return null
                return parseLegacyOrGroupedExamsJson(trimmed)
            }
        } else {
            return null
        }

        val events = mutableListOf<SchoolEvent>()

        for (i in 0 until itemsArray.length()) {
            val item = itemsArray.optJSONObject(i) ?: continue
            val rawItemId = item.opt("id")?.toString()?.takeIf { it.isNotBlank() && it != "null" }
                ?: item.opt("idSprawdzian")?.toString()?.takeIf { it.isNotBlank() && it != "null" }
                ?: item.opt("idZadanieDomowe")?.toString()?.takeIf { it.isNotBlank() && it != "null" }
                ?: item.opt("Id")?.toString()?.takeIf { it.isNotBlank() && it != "null" }
            val itemId = rawItemId ?: "idx_$i"

            val listTyp = item.optInt("typ", -1).takeIf { it > 0 }
                ?: item.optInt("rodzaj", -1).takeIf { it > 0 }
                ?: item.optInt("typSprawdzianu", -1).takeIf { it > 0 }
                ?: item.optInt("Rodzaj", -1).takeIf { it > 0 }
                ?: 1

            val listTypeHints = listOf(
                item.optString("typNazwa"),
                item.optString("rodzajNazwa"),
                item.optString("kategoria"),
                item.optString("typ").takeIf { it.toIntOrNull() == null }.orEmpty()
            ).joinToString(" ").lowercase(Locale.ROOT)

            val isHomework = listTyp == 4 || listTypeHints.contains("domow") || listTypeHints.contains("zadanie")

            // Pobieramy szczegóły wpisu (SprawdzianSzczegoly / ZadanieDomoweSzczegoly)
            val detailEndpoint = if (isHomework) "ZadanieDomoweSzczegoly" else "SprawdzianSzczegoly"
            val detailJson = if (rawItemId != null) {
                detailProvider(detailEndpoint, rawItemId)
            } else null

            // Dla sprawdzianów, prac klasowych i kartkówek priorytetem jest pole "data" (data sprawdzianu),
            // natomiast dla zadań domowych "terminOdpowiedzi" (termin oddania zadania).
            // Każde pole sprawdzamy przez parseDateOrNull (odrzuca m.in. C# DateTime.MinValue "0001-01-01").
            val dateCandidates = if (isHomework) {
                listOf(
                    detailJson?.optString("terminOdpowiedzi"),
                    item.optString("terminOdpowiedzi"),
                    detailJson?.optString("termin"),
                    item.optString("termin"),
                    detailJson?.optString("data"),
                    item.optString("data"),
                    detailJson?.optString("Data"),
                    item.optString("Data")
                )
            } else {
                listOf(
                    detailJson?.optString("data"),
                    item.optString("data"),
                    detailJson?.optString("dataSprawdzianu"),
                    item.optString("dataSprawdzianu"),
                    detailJson?.optString("termin"),
                    item.optString("termin"),
                    detailJson?.optString("Data"),
                    item.optString("Data"),
                    detailJson?.optString("terminOdpowiedzi"),
                    item.optString("terminOdpowiedzi")
                )
            }

            val date = dateCandidates.firstNotNullOfOrNull { parseDateOrNull(it) } ?: continue

            val subject = extractSubjectName(detailJson).ifBlank { extractSubjectName(item) }

            val teacher = (detailJson?.optString("nauczycielImieNazwisko")?.takeIf { it.isNotBlank() && it != "null" }
                ?: item.optString("nauczycielImieNazwisko").takeIf { it.isNotBlank() && it != "null" }
                ?: detailJson?.optString("nauczyciel")?.takeIf { it.isNotBlank() && it != "null" }
                ?: item.optString("nauczyciel").takeIf { it.isNotBlank() && it != "null" }
                ?: detailJson?.optString("prowadzacy")?.takeIf { it.isNotBlank() && it != "null" }
                ?: item.optString("prowadzacy").takeIf { it.isNotBlank() && it != "null" }
                ?: detailJson?.optString("pracownik")?.takeIf { it.isNotBlank() && it != "null" }
                ?: item.optString("pracownik").takeIf { it.isNotBlank() && it != "null" }
                ?: "").trim()

            val rawOpis = detailJson?.optString("opis")?.takeIf { it.isNotBlank() && it != "null" }
                ?: detailJson?.optString("temat")?.takeIf { it.isNotBlank() && it != "null" }
                ?: detailJson?.optString("tresc")?.takeIf { it.isNotBlank() && it != "null" }
                ?: detailJson?.optString("zagadnienia")?.takeIf { it.isNotBlank() && it != "null" }
                ?: item.optString("opis").takeIf { it.isNotBlank() && it != "null" }
                ?: item.optString("temat").takeIf { it.isNotBlank() && it != "null" }
                ?: item.optString("tresc").takeIf { it.isNotBlank() && it != "null" }
                ?: ""

            val cleanOpis = stripHtml(rawOpis)

            val detailTyp = detailJson?.optInt("rodzaj", -1)?.takeIf { it in 1..4 }
                ?: detailJson?.optInt("typ", -1)?.takeIf { it in 1..4 }
                ?: detailJson?.optInt("typSprawdzianu", -1)?.takeIf { it in 1..4 }
                ?: detailJson?.optInt("rodzajSprawdzianu", -1)?.takeIf { it in 1..4 }

            val effectiveTyp = if (isHomework) 4 else (detailTyp ?: listTyp)

            val allTypeHints = listOf(
                listTypeHints,
                detailJson?.optString("typNazwa").orEmpty(),
                detailJson?.optString("rodzajNazwa").orEmpty(),
                detailJson?.optString("kategoria").orEmpty(),
                detailJson?.optString("kategoriaNazwa").orEmpty()
            ).joinToString(" ").lowercase(Locale.ROOT)

            val lowerOpis = cleanOpis.lowercase(Locale.ROOT)

            val (typeLabel, eventType) = when {
                effectiveTyp == 4 || isHomework -> "Zadanie domowe" to SchoolEventType.HOMEWORK
                effectiveTyp == 2 || allTypeHints.contains("kartk") -> "Kartkówka" to SchoolEventType.QUIZ
                effectiveTyp == 3 ||
                    allTypeHints.contains("praca klasowa") ||
                    allTypeHints.contains("klasówk") ||
                    allTypeHints.contains("klasowk") ||
                    lowerOpis.startsWith("praca klasowa") ||
                    lowerOpis.startsWith("klasówka") -> "Praca klasowa" to SchoolEventType.EXAM
                else -> "Sprawdzian" to SchoolEventType.EXAM
            }

            val title = if (subject.isNotBlank()) "$typeLabel: $subject" else typeLabel
            val fullDescription = buildString {
                if (cleanOpis.isNotBlank()) append(cleanOpis)
                if (teacher.isNotBlank()) {
                    if (isNotEmpty()) append("\n")
                    append("Nauczyciel: ").append(teacher)
                }
            }

            events.add(
                SchoolEvent(
                    id = "eduvulcan_${effectiveTyp}_${itemId}_${date}",
                    title = title,
                    description = fullDescription.ifBlank { null },
                    type = eventType,
                    subject = subject.ifBlank { null },
                    date = date,
                    timeFrom = null,
                    timeTo = null,
                    location = null,
                    rawSummary = "$title $subject $cleanOpis"
                )
            )
        }

        // Niepusta tablica, z której nie udało się odczytać ani jednego wpisu, to zmiana formatu
        // albo uszkodzone dane - nie wolno tym wyczyścić zapisanych wydarzeń.
        if (itemsArray.length() > 0 && events.isEmpty()) return null

        return events.distinctBy { it.id }
    }

    private fun extractSubjectName(json: JSONObject?): String {
        if (json == null) return ""
        for (key in listOf("przedmiotNazwa", "nazwaPrzedmiotu", "PrzedmiotNazwa", "Nazwa")) {
            val v = json.optString(key).trim()
            if (v.isNotBlank() && v != "null") return v
        }
        val pObj = json.optJSONObject("przedmiot") ?: json.optJSONObject("Przedmiot")
        if (pObj != null) {
            val name = pObj.optString("nazwa").ifBlank { pObj.optString("Nazwa") }.trim()
            if (name.isNotBlank() && name != "null") return name
        }
        for (key in listOf("przedmiot", "Przedmiot")) {
            val v = json.optString(key).trim()
            if (v.isNotBlank() && v != "null" && !v.startsWith("{")) return v
        }
        return ""
    }

    /**
     * Pobiera statystyki frekwencji z podziałem na przedmioty z portalu uczen.eduvulcan.pl
     * dla Strażnika Frekwencji.
     */
    fun fetchEduVulcanAttendance(account: VulcanAccount): Result<List<SubjectAttendance>> =
        withSessionLock(account) { fetchEduVulcanAttendanceLocked(account) }

    private fun fetchEduVulcanAttendanceLocked(account: VulcanAccount): Result<List<SubjectAttendance>> {
        val key = account.studentKey.ifBlank { account.token }.trim()
        val baseUrl = accountBaseUrl(account)
            ?: return Result.failure(IOException("Nieprawidłowa domena lub symbol konta eduVULCAN."))

        val cookieStore = createCookieStoreForAccount(account)
            ?: return Result.failure(EduVulcanSessionExpiredException("Brak ciasteczek sesji eduVULCAN."))

        val accountKey = accountCookieKey(account)
        try {
            warmUpAndVerifyContext(baseUrl, cookieStore, accountKey = accountKey)

            // 1. Pobierz listę przedmiotów ucznia (/api/Przedmioty?key=...)
            val subjUrl = apiUrl("$baseUrl/api/Przedmioty")
                .newBuilder()
                .addQueryParameter("key", key)
                .build()

            val subjRes = executeEduVulcanGet(
                url = subjUrl,
                cookieStore = cookieStore,
                accept = "application/json",
                referer = "$baseUrl/App"
            )
            val subjBody = subjRes.body.trim()
            if (!subjRes.isSuccessful) {
                return Result.failure(IOException("Błąd pobierania przedmiotów z eduVULCAN (HTTP ${subjRes.code})"))
            }

            val subjArray = runCatching { JSONArray(subjBody) }.getOrNull()
                ?: return Result.failure(IOException("Nieprawidłowy format listy przedmiotów eduVULCAN"))

            val nowSeconds = System.currentTimeMillis() / 1000
            val resultList = mutableListOf<SubjectAttendance>()
            var succeededStats = 0
            var failedStats = 0
            var lastStatError: IOException? = null

            for (i in 0 until subjArray.length()) {
                val subjObj = subjArray.optJSONObject(i) ?: continue
                val subjId = subjObj.optInt("id", -1)
                val subjName = subjObj.optString("nazwa").trim()
                if (subjId == -1 || subjName.isBlank()) continue

                val statUrl = apiUrl("$baseUrl/api/FrekwencjaStatystyki")
                    .newBuilder()
                    .addQueryParameter("key", key)
                    .addQueryParameter("idPrzedmiot", subjId.toString())
                    .build()

                // Odstęp między żądaniami egzekwuje throttleRequest() (REQUEST_MIN_GAP_MS),
                // więc dodatkowe opóźnienie w pętli przedmiotów tylko blokowałoby wątek.
                val statRes = try {
                    executeEduVulcanGet(
                        url = statUrl,
                        cookieStore = cookieStore,
                        accept = "application/json",
                        referer = "$baseUrl/App"
                    )
                } catch (expired: EduVulcanSessionExpiredException) {
                    throw expired
                } catch (e: Exception) {
                    failedStats++
                    lastStatError = e as? IOException ?: IOException(e.message, e)
                    continue
                }
                if (!statRes.isSuccessful) {
                    failedStats++
                    lastStatError = IOException("Błąd pobierania statystyk frekwencji (HTTP ${statRes.code})")
                    continue
                }
                val statBody = statRes.body.trim()
                if (statBody.isBlank()) {
                    succeededStats++
                    continue
                }
                val statJson = runCatching { JSONObject(statBody) }.getOrNull()
                if (statJson == null) {
                    failedStats++
                    continue
                }
                succeededStats++

                val rows = statJson.optJSONArray("statystyki") ?: statJson.optJSONArray("Statystyki")
                var present = 0
                var absent = 0
                var excused = 0
                var late = 0
                var obligation = 0

                if (rows != null) {
                    for (r in 0 until rows.length()) {
                        val row = rows.optJSONObject(r) ?: continue
                        val kat = row.optInt("kategoriaFrekwencji", 0)
                        var count = row.optInt("razem", -1)
                        if (count < 0) {
                            count = 0
                            val okresy = row.optJSONArray("okresy") ?: row.optJSONArray("Okresy")
                            if (okresy != null) {
                                for (o in 0 until okresy.length()) {
                                    count += okresy.optInt(o, 0)
                                }
                            }
                        }

                        when (kat) {
                            1 -> present += count
                            2 -> absent += count
                            3 -> excused += count
                            4, 5 -> late += count
                            6, 7 -> obligation += count
                        }
                    }
                }

                val podsumowanie = statJson.optJSONObject("podsumowanie") ?: statJson.optJSONObject("Podsumowanie")
                if (podsumowanie != null && present == 0 && absent == 0 && excused == 0 && late == 0 && obligation == 0) {
                    present = podsumowanie.optInt("obecnosci", podsumowanie.optInt("Obecnosci", 0))
                    absent = podsumowanie.optInt("nieobecnosci", podsumowanie.optInt("Nieobecnosci", 0))
                    excused = podsumowanie.optInt("usprawiedliwione", podsumowanie.optInt("Usprawiedliwione", 0))
                    late = podsumowanie.optInt("spoznienia", podsumowanie.optInt("Spoznienia", 0))
                    obligation = podsumowanie.optInt("obowiazekSzkolny", podsumowanie.optInt("ObowiazekSzkolny", 0))
                }

                val total = present + absent + excused + late + obligation
                if (total > 0) {
                    resultList.add(
                        SubjectAttendance(
                            subject = subjName,
                            presentHours = present,
                            absentHours = absent,
                            excusedHours = excused,
                            lateHours = late,
                            schoolObligationHours = obligation,
                            lastUpdatedEpochSeconds = nowSeconds
                        )
                    )
                }
            }

            if (subjArray.length() > 0 && succeededStats == 0 && failedStats > 0) {
                return Result.failure(lastStatError ?: IOException("Nie udało się pobrać statystyk frekwencji z eduVULCAN."))
            }

            return Result.success(resultList)
        } catch (e: EduVulcanSessionExpiredException) {
            return Result.failure(e)
        } catch (e: Exception) {
            return Result.failure(e)
        } finally {
            persistCookiesIfChanged(account, cookieStore)
        }
    }

    /**
     * Pobiera oceny cząstkowe, proponowane i okresowe oraz średnie przedmiotów z portalu uczen.eduvulcan.pl.
     */
    open fun fetchEduVulcanGrades(account: VulcanAccount): Result<List<StudentGrade>> =
        withSessionLock(account) { fetchEduVulcanGradesLocked(account) }

    private fun fetchEduVulcanGradesLocked(account: VulcanAccount): Result<List<StudentGrade>> {
        val key = account.studentKey.ifBlank { account.token }.trim()
        val baseUrl = accountBaseUrl(account)
            ?: return Result.failure(IOException("Nieprawidłowa domena lub symbol konta eduVULCAN."))

        val cookieStore = createCookieStoreForAccount(account)
            ?: return Result.failure(EduVulcanSessionExpiredException("Brak ciasteczek sesji eduVULCAN."))

        val accountKey = accountCookieKey(account)
        try {
            val contextJson = warmUpAndVerifyContext(baseUrl, cookieStore, accountKey = accountKey)

            // Wyznacz idDziennik z konta lub z /api/Context
            var idDziennik = account.pupilId
            if (idDziennik <= 0) {
                val uczniowie = contextJson.optJSONArray("uczniowie") ?: contextJson.optJSONArray("Uczniowie")
                if (uczniowie != null) {
                    for (i in 0 until uczniowie.length()) {
                        val u = uczniowie.optJSONObject(i) ?: continue
                        val uKey = u.optString("key").ifBlank { u.optString("Key") }
                        if (uKey == key || idDziennik <= 0) {
                            val idDz = listOf("idDziennik", "IdDziennik", "idDziennikUcznia", "IdDziennikUcznia")
                                .firstNotNullOfOrNull { kName ->
                                    if (u.has(kName)) {
                                        val num = u.optInt(kName, 0)
                                        if (num > 0) num else u.optString(kName).toIntOrNull()?.takeIf { it > 0 }
                                    } else null
                                } ?: 0
                            if (idDz > 0) {
                                idDziennik = idDz
                                if (uKey == key) break
                            }
                        }
                    }
                }
            }

            if (idDziennik <= 0) {
                return Result.failure(IOException("Brak identyfikatora dziennika (idDziennik) dla tego ucznia w eduVULCAN."))
            }

            // 1. Pobierz okresy klasyfikacyjne (/api/OkresyKlasyfikacyjne?key=...&idDziennik=...)
            val periodsUrl = apiUrl("$baseUrl/api/OkresyKlasyfikacyjne")
                .newBuilder()
                .addQueryParameter("key", key)
                .addQueryParameter("idDziennik", idDziennik.toString())
                .build()

            val periodsRes = executeEduVulcanGet(
                url = periodsUrl,
                cookieStore = cookieStore,
                accept = "application/json",
                referer = "$baseUrl/App"
            )
            val periodsBody = periodsRes.body.trim()
            if (!periodsRes.isSuccessful) {
                return Result.failure(IOException("Błąd pobierania okresów klasyfikacyjnych (HTTP ${periodsRes.code})"))
            }

            val periodsArray = runCatching { JSONArray(periodsBody) }.getOrNull()
                ?: return Result.failure(IOException("Nieprawidłowy format okresów klasyfikacyjnych eduVULCAN"))

            if (periodsArray.length() == 0) {
                return Result.success(emptyList())
            }

            val today = LocalDate.now()
            var activePeriodId: String? = null
            for (i in 0 until periodsArray.length()) {
                val p = periodsArray.optJSONObject(i) ?: continue
                val pId = (p.opt("id") ?: p.opt("Id"))?.toString() ?: continue
                val fromDate = parseDateOrNull(p.optString("dataOd").ifBlank { p.optString("DataOd") })
                val toDate = parseDateOrNull(p.optString("dataDo").ifBlank { p.optString("DataDo") })
                if (fromDate != null && toDate != null && !today.isBefore(fromDate) && !today.isAfter(toDate)) {
                    activePeriodId = pId
                    break
                }
            }
            if (activePeriodId == null) {
                val lastObj = periodsArray.optJSONObject(periodsArray.length() - 1)
                activePeriodId = (lastObj?.opt("id") ?: lastObj?.opt("Id"))?.toString()
            }

            val nowSeconds = System.currentTimeMillis() / 1000
            val allGrades = mutableListOf<StudentGrade>()

            // 2. Dla każdego okresu klasyfikacyjnego pobierz oceny (/api/Oceny?key=...&idOkresKlasyfikacyjny=...&idDziennik=...)
            for (i in 0 until periodsArray.length()) {
                val p = periodsArray.optJSONObject(i) ?: continue
                val periodId = (p.opt("id") ?: p.opt("Id"))?.toString()?.takeIf { it.isNotBlank() } ?: continue
                val periodNum = p.optInt("numerOkresu", p.optInt("NumerOkresu", i + 1))
                val isActive = periodId == activePeriodId

                val gradesUrlBuilder = apiUrl("$baseUrl/api/Oceny")
                    .newBuilder()
                    .addQueryParameter("key", key)
                    .addQueryParameter("idOkresKlasyfikacyjny", periodId)
                if (idDziennik > 0) {
                    gradesUrlBuilder.addQueryParameter("idDziennik", idDziennik.toString())
                }
                val gradesUrl = gradesUrlBuilder.build()

                val gradesRes = try {
                    executeEduVulcanGet(
                        url = gradesUrl,
                        cookieStore = cookieStore,
                        accept = "application/json",
                        referer = "$baseUrl/App"
                    )
                } catch (expired: EduVulcanSessionExpiredException) {
                    throw expired
                } catch (err: Exception) {
                    throw IOException("Błąd sieci podczas pobierania ocen dla okresu $periodId: ${err.message}", err)
                }
                val gradesBody = gradesRes.body.trim()
                if (!gradesRes.isSuccessful) {
                    throw IOException("Błąd pobierania ocen dla okresu $periodId (HTTP ${gradesRes.code})")
                }
                val parsedPeriodGrades = parseEduVulcanGradesJson(
                    jsonStr = gradesBody,
                    periodId = periodId,
                    periodNumber = periodNum,
                    isActivePeriod = isActive,
                    nowSeconds = nowSeconds
                )
                allGrades.addAll(parsedPeriodGrades)
            }

            return Result.success(allGrades)
        } catch (e: EduVulcanSessionExpiredException) {
            return Result.failure(e)
        } catch (e: Exception) {
            return Result.failure(e)
        } finally {
            persistCookiesIfChanged(account, cookieStore)
        }
    }

    internal fun parseEduVulcanGradesJson(
        jsonStr: String,
        periodId: String,
        periodNumber: Int,
        isActivePeriod: Boolean,
        nowSeconds: Long
    ): List<StudentGrade> {
        val trimmed = jsonStr.trim()
        val result = mutableListOf<StudentGrade>()
        // Każdy okres musi być kompletny przed zastąpieniem ocen w bazie.
        fun invalidGrades(): Nothing = throw IOException("Nieprawidłowa odpowiedź z ocenami eduVULCAN.")

        var srednieWlaczone = true
        val przedmiotyArr: JSONArray? = if (trimmed.startsWith("[")) {
            runCatching { JSONArray(trimmed) }.getOrNull()
        } else {
            val root = runCatching { JSONObject(trimmed) }.getOrNull() ?: invalidGrades()
            srednieWlaczone = root.optJSONObject("ustawienia")?.optBoolean("isSredniaAndPunkty", true)
                ?: root.optJSONObject("Ustawienia")?.optBoolean("isSredniaAndPunkty", true)
                ?: true

            root.optJSONArray("ocenyPrzedmioty")
                ?: root.optJSONArray("OcenyPrzedmioty")
                ?: root.optJSONArray("oceny")
                ?: root.optJSONArray("Oceny")
                ?: root.optJSONObject("data")?.optJSONArray("Oceny")
                ?: root.optJSONObject("data")?.optJSONArray("oceny")
                ?: root.optJSONObject("data")?.optJSONArray("ocenyPrzedmioty")
                ?: root.optJSONObject("Data")?.optJSONArray("Oceny")
                ?: root.optJSONObject("Data")?.optJSONArray("oceny")
        }

        if (przedmiotyArr == null) invalidGrades()

        for (s in 0 until przedmiotyArr.length()) {
            val pItem = przedmiotyArr.optJSONObject(s) ?: continue
            val subjectName = listOf("przedmiotNazwa", "PrzedmiotNazwa", "przedmiot", "Przedmiot")
                .asSequence()
                .map { pItem.optString(it).trim() }
                .firstOrNull { it.isNotBlank() && it != "null" }
                .orEmpty()
                .ifBlank { "Inne" }

            val rawAvg = pItem.opt("srednia") ?: pItem.opt("Srednia") ?: pItem.opt("sredniaOcen") ?: pItem.opt("SredniaOcen")
            val apiAvg = if (srednieWlaczone && rawAvg != null && rawAvg != JSONObject.NULL) {
                rawAvg.toString().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
            } else null

            val proposed = pItem.optString("proponowanaOcenaOkresowa")
                .ifBlank { pItem.optString("ProponowanaOcenaOkresowa") }
                .ifBlank { pItem.optString("ocenaProponowana") }
                .ifBlank { pItem.optString("OcenaProponowana") }
                .trim()
                .takeIf { it.isNotBlank() && it != "null" }

            val finalG = pItem.optString("ocenaOkresowa")
                .ifBlank { pItem.optString("OcenaOkresowa") }
                .ifBlank { pItem.optString("ocenaKoncowa") }
                .ifBlank { pItem.optString("OcenaKoncowa") }
                .trim()
                .takeIf { it.isNotBlank() && it != "null" }

            val annualProposed = pItem.optString("proponowanaOcenaRoczna")
                .ifBlank { pItem.optString("ProponowanaOcenaRoczna") }
                .trim()
                .takeIf { it.isNotBlank() && it != "null" }

            val annualFinal = pItem.optString("ocenaRoczna")
                .ifBlank { pItem.optString("OcenaRoczna") }
                .trim()
                .takeIf { it.isNotBlank() && it != "null" }

            var addedForSubject = 0

            // Układ z kolumnami ocen cząstkowych
            val kolumny = pItem.optJSONArray("kolumnyOcenyCzastkowe")
                ?: pItem.optJSONArray("KolumnyOcenyCzastkowe")
                ?: pItem.optJSONArray("kolumny")
                ?: pItem.optJSONArray("Kolumny")

            if (kolumny != null) {
                for (k in 0 until kolumny.length()) {
                    val kol = kolumny.optJSONObject(k) ?: continue
                    val idKolumny = (kol.opt("idKolumny") ?: kol.opt("IdKolumny") ?: kol.opt("id") ?: kol.opt("Id"))?.toString().orEmpty().ifBlank { "$k" }
                    val kat = (kol.optString("kategoriaKolumny").ifBlank { kol.optString("KategoriaKolumny") })
                        .ifBlank { kol.optString("kodKolumny").ifBlank { kol.optString("KodKolumny") } }
                        .trim().takeIf { it.isNotBlank() && it != "null" }
                    val nazwaKol = (kol.optString("nazwaKolumny").ifBlank { kol.optString("NazwaKolumny") })
                        .ifBlank { kol.optString("opis").ifBlank { kol.optString("Opis") } }
                        .trim().takeIf { it.isNotBlank() && it != "null" }
                    val colWeight = (kol.optDouble("waga", kol.optDouble("Waga", 1.0))).let { if (it.isNaN() || it <= 0.0) 1.0 else it }

                    val ocenyArr = kol.optJSONArray("oceny") ?: kol.optJSONArray("Oceny")
                    if (ocenyArr != null) {
                        for (oIdx in 0 until ocenyArr.length()) {
                            val o = ocenyArr.optJSONObject(oIdx) ?: continue
                            val wpis = o.optString("wpis")
                                .ifBlank { o.optString("Wpis") }
                                .ifBlank { o.optString("wartosc") }
                                .ifBlank { o.optString("Wartosc") }
                                .trim()
                            if (wpis.isBlank() || wpis == "null") continue

                            val rawDate = o.optString("dataOceny")
                                .ifBlank { o.optString("DataOceny") }
                                .ifBlank { o.optString("data") }
                                .ifBlank { o.optString("Data") }
                                .trim().takeIf { it.isNotBlank() && it != "null" }
                            val formattedDate = parseDateOrNull(rawDate)?.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
                                ?: rawDate

                            val weight = (if (o.has("waga")) o.optDouble("waga", colWeight) else if (o.has("Waga")) o.optDouble("Waga", colWeight) else colWeight).let { if (it.isNaN() || it <= 0.0) colWeight else it }
                            val teacher = o.optString("nauczycielImieNazwisko")
                                .ifBlank { o.optString("NauczycielImieNazwisko") }
                                .ifBlank { o.optString("nauczyciel") }
                                .ifBlank { o.optString("Nauczyciel") }
                                .trim()
                                .takeIf { it.isNotBlank() && it != "null" }
                            val poprawionaRaw = o.opt("idOcenaPoprawiona") ?: o.opt("IdOcenaPoprawiona") ?: o.opt("poprawiona")
                            val superseded = poprawionaRaw != null && poprawionaRaw != JSONObject.NULL && poprawionaRaw.toString().let {
                                it.isNotBlank() && it != "null" && it != "0" && it != "false"
                            }

                            result.add(
                                StudentGrade(
                                    id = "ev_${periodId}_${subjectName}_${idKolumny}_${oIdx}_${wpis}",
                                    subject = subjectName,
                                    value = wpis,
                                    weight = weight,
                                    category = kat,
                                    description = nazwaKol,
                                    teacher = teacher,
                                    dateText = formattedDate,
                                    periodNumber = periodNumber,
                                    isActivePeriod = isActivePeriod,
                                    isSuperseded = superseded,
                                    apiSubjectAverage = apiAvg,
                                    proposedGrade = proposed,
                                    finalGrade = finalG,
                                    annualProposedGrade = annualProposed,
                                    annualFinalGrade = annualFinal,
                                    updatedAtEpochSeconds = nowSeconds
                                )
                            )
                            addedForSubject++
                        }
                    }
                }
            }

            // Starszy układ: OcenyCzastkowe bezpośrednio na przedmiocie
            val ocenyCzastkowe = pItem.optJSONArray("OcenyCzastkowe") ?: pItem.optJSONArray("ocenyCzastkowe")
            if (ocenyCzastkowe != null) {
                for (oIdx in 0 until ocenyCzastkowe.length()) {
                    val o = ocenyCzastkowe.optJSONObject(oIdx) ?: continue
                    val wpis = o.optString("Wpis").ifBlank { o.optString("wpis") }.trim()
                    if (wpis.isBlank() || wpis == "null") continue
                    val weight = (if (o.has("Waga")) o.optDouble("Waga", 1.0) else o.optDouble("waga", 1.0)).let { if (it.isNaN() || it <= 0.0) 1.0 else it }
                    val kat = (o.optString("KodKolumny").ifBlank { o.optString("kodKolumny") }).trim().takeIf { it.isNotBlank() && it != "null" }
                    val desc = (o.optString("NazwaKolumny").ifBlank { o.optString("nazwaKolumny") }).trim().takeIf { it.isNotBlank() && it != "null" }
                    val teacher = (o.optString("Nauczyciel").ifBlank { o.optString("nauczyciel") }).trim().takeIf { it.isNotBlank() && it != "null" }
                    val rawDate = (o.optString("DataOceny").ifBlank { o.optString("dataOceny") }).trim().takeIf { it.isNotBlank() && it != "null" }

                    result.add(
                        StudentGrade(
                            id = "ev_${periodId}_${subjectName}_legacy_${oIdx}_${wpis}",
                            subject = subjectName,
                            value = wpis,
                            weight = weight,
                            category = kat,
                            description = desc,
                            teacher = teacher,
                            dateText = rawDate,
                            periodNumber = periodNumber,
                            isActivePeriod = isActivePeriod,
                            isSuperseded = false,
                            apiSubjectAverage = apiAvg,
                            proposedGrade = proposed,
                            finalGrade = finalG,
                            annualProposedGrade = annualProposed,
                            annualFinalGrade = annualFinal,
                            updatedAtEpochSeconds = nowSeconds
                        )
                    )
                    addedForSubject++
                }
            }

            // Jeśli przedmiot ma ocenę proponowaną/okresową/roczną lub średnią, ale brak ocen cząstkowych
            if (addedForSubject == 0 && (proposed != null || finalG != null || annualProposed != null || annualFinal != null || apiAvg != null)) {
                result.add(
                    StudentGrade(
                        id = "ev_${periodId}_${subjectName}_summary",
                        subject = subjectName,
                        value = "",
                        weight = 0.0,
                        category = null,
                        description = null,
                        teacher = null,
                        dateText = null,
                        periodNumber = periodNumber,
                        isActivePeriod = isActivePeriod,
                        isSuperseded = false,
                        apiSubjectAverage = apiAvg,
                        proposedGrade = proposed,
                        finalGrade = finalG,
                        annualProposedGrade = annualProposed,
                        annualFinalGrade = annualFinal,
                        updatedAtEpochSeconds = nowSeconds
                    )
                )
            }
        }

        return result
    }

    private fun persistCookiesIfChanged(account: VulcanAccount, cookieStore: EduVulcanSessionCookieStore) {
        // Sama konwersja starszego nagłówka na nowy format nie jest rotacją.
        // Zapisanie jej po 401 przesłoniłoby nową sesję przekazaną przy ponowieniu.
        if (cookieStore.changed || !cookieStore.hasCookies()) {
            latestCookiesByAccount[accountCookieKey(account)] = cookieStore.serialize()
        }
    }

    /**
     * Szybkie odnowienie sesji dziennika przez czyste zapytania HTTP (OkHttp SSO) bez uruchamiania WebView.
     * Działa gdy ciasteczka SSO na eduvulcan.pl są wciąż ważne, a wygasła jedynie sesja na uczen.eduvulcan.pl.
     * Zaufana bramka logowania może odnowić sesję podczas przekierowania, zanim wyświetli formularz.
     */
    open fun tryRefreshViaSso(account: VulcanAccount): Result<String> =
        withSessionLock(account) { tryRefreshViaSsoLocked(account) }

    private fun tryRefreshViaSsoLocked(account: VulcanAccount): Result<String> {
        val domain = account.domain.ifBlank { "eduvulcan.pl" }
        val baseUrl = accountBaseUrl(account)
            ?: return Result.failure(IOException("Nieprawidłowa domena lub symbol konta eduVULCAN."))
        val cookieStore = createCookieStoreForAccount(account)
            ?: return Result.failure(EduVulcanSessionExpiredException("Brak zapisanych ciasteczek sesji eduVULCAN."))

        val entryUrls = buildList {
            val accessUrl = "https://$domain/dostep-do-dziennika/"
            if (EduVulcanWebSecurity.isTrustedUrl(accessUrl)) add(accessUrl)
            val prof = account.profileUrl.trim()
            if (prof.isNotBlank() && EduVulcanWebSecurity.isTrustedUrl(prof)) add(prof)
        }.distinct()

        return try {
            var contextOk = false
            var needsWebViewOidc = false
            var lastExpired: EduVulcanSessionExpiredException? = null
            // Błąd przejściowy (timeout, 5xx, brak sieci) nie może udawać wygaśnięcia sesji -
            // inaczej UI każe się logować ponownie po każdej chwilowej awarii serwera.
            var lastTransientError: Exception? = null
            for (startUrl in entryUrls) {
                try {
                    val res = executeEduVulcanGet(
                        url = apiUrl(startUrl),
                        cookieStore = cookieStore,
                        accept = "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8",
                        referer = "https://$domain/",
                        includeXRequestedWith = false,
                        maxRedirects = 10
                    )
                    val body = res.body
                    if (looksLikeAutoSubmitOidcForm(body)) {
                        needsWebViewOidc = true
                        break
                    }
                    // Jeśli /dostep-do-dziennika/ zwróciło listę kafelków uczniów, podążamy za dopasowanym profilem
                    if (res.finalUrl.contains("dostep-do-dziennika", ignoreCase = true)) {
                        val matchedProfileHref = extractProfileHrefFromHtml(body, res.finalUrl, account.symbol, account.pupilName)
                        if (matchedProfileHref != null && EduVulcanWebSecurity.isTrustedUrl(matchedProfileHref)) {
                            val profRes = executeEduVulcanGet(
                                url = apiUrl(matchedProfileHref),
                                cookieStore = cookieStore,
                                accept = "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8",
                                referer = res.finalUrl,
                                includeXRequestedWith = false,
                                maxRedirects = 10
                            )
                            if (looksLikeAutoSubmitOidcForm(profRes.body)) {
                                needsWebViewOidc = true
                                break
                            }
                        }
                    }

                    val verified = runCatching {
                        warmUpAndVerifyContext(
                            baseUrl, cookieStore, accountKey = accountCookieKey(account),
                            forceNetwork = true, ssoStudentKey = account.studentKey.ifBlank { account.token }
                        )
                    }
                    if (verified.isSuccess) {
                        contextOk = true
                        break
                    }
                    val vErr = verified.exceptionOrNull()
                    if (vErr is EduVulcanSessionExpiredException) {
                        lastExpired = vErr
                    } else if (vErr is Exception) {
                        lastTransientError = vErr
                    }
                } catch (e: EduVulcanSessionExpiredException) {
                    lastExpired = e
                } catch (e: Exception) {
                    lastTransientError = e
                }
            }

            if (contextOk) {
                Result.success(cookieStore.serialize())
            } else if (needsWebViewOidc) {
                Result.failure(IOException(ERR_OIDC_WEBVIEW_NEEDED))
            } else {
                Result.failure(
                    lastTransientError
                        ?: lastExpired
                        ?: EduVulcanSessionExpiredException("Sesja SSO eduVULCAN wymaga ponownego zalogowania.")
                )
            }
        } catch (e: EduVulcanSessionExpiredException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            persistCookiesIfChanged(account, cookieStore)
        }
    }

    /**
     * Lekkie podtrzymanie aktywności sesji eduVULCAN (/api/Context) i zapis zrotowanych ciasteczek.
     */
    open fun pingEduVulcanContext(account: VulcanAccount): Result<String> =
        withSessionLock(account) { pingEduVulcanContextLocked(account) }

    private fun pingEduVulcanContextLocked(account: VulcanAccount): Result<String> {
        val baseUrl = accountBaseUrl(account)
            ?: return Result.failure(IOException("Nieprawidłowy adres konta eduVULCAN."))
        val cookieStore = createCookieStoreForAccount(account)
            ?: return Result.failure(EduVulcanSessionExpiredException("Brak ciasteczek sesji eduVULCAN."))
        return try {
            warmUpAndVerifyContext(baseUrl, cookieStore, accountKey = accountCookieKey(account), forceNetwork = true)
            Result.success(cookieStore.serialize())
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            persistCookiesIfChanged(account, cookieStore)
        }
    }

    internal fun extractProfileHrefFromHtml(html: String, pageUrl: String, symbol: String, pupilName: String): String? {
        val page = pageUrl.toHttpUrlOrNull() ?: return null
        val cleanSym = symbol.trim().lowercase(Locale.ROOT)
        val cleanPupil = pupilName.substringBefore(" (").trim().lowercase(Locale.ROOT)
        // Portal może wystawić świeży link SSO zamiast bezpośredniego adresu ucznia.
        val links = org.jsoup.Jsoup.parse(html).select("a[href]").mapNotNull { anchor ->
            val url = page.resolve(anchor.attr("href")) ?: return@mapNotNull null
            if (!EduVulcanWebSecurity.isTrustedUrl(url.toString())) return@mapNotNull null
            val portalLink = url.host == page.host && url.encodedPath == "/dziennik" && !url.query.isNullOrBlank()
            if (!portalLink && !url.host.startsWith("uczen.")) return@mapNotNull null
            url.toString() to anchor.text()
        }.distinctBy { it.first }
        if (links.isEmpty()) return null
        if (links.size == 1) return links.first().first
        val bySym = links.filter { (url, _) ->
            val u = url.lowercase(Locale.ROOT)
            cleanSym.isNotBlank() && (u.contains("/$cleanSym/") || u.endsWith("/$cleanSym") || u.contains("/$cleanSym?"))
        }
        val pool = bySym.ifEmpty { links }
        if (pool.size == 1) return pool.first().first
        if (cleanPupil.isNotBlank()) {
            pool.singleOrNull { it.second.lowercase(Locale.ROOT).contains(cleanPupil) }?.let { return it.first }
        }
        return null
    }

    private fun looksLikeAutoSubmitOidcForm(html: String): Boolean {
        val lower = html.lowercase(Locale.ROOT)
        return (lower.contains("signin-oidc") || lower.contains("wsignin1.0") || lower.contains("document.forms[0].submit")) &&
            lower.contains("<form") && !isLoginBody(html)
    }

    private fun executeEduVulcanGet(
        url: HttpUrl,
        cookieStore: EduVulcanSessionCookieStore,
        accept: String,
        referer: String? = null,
        includeXRequestedWith: Boolean = true,
        maxRedirects: Int = 6,
        verifyingSso: Boolean = false
    ): EduVulcanHttpResult {
        if (!EduVulcanWebSecurity.isTrustedUrl(url.toString())) {
            throw IOException("Niezaufany adres eduVULCAN.")
        }
        var currentUrl = url
        var currentReferer = referer?.toHttpUrlOrNull()
        for (hop in 0..maxRedirects) {
            throttleRequest()
            val reqBuilder = Request.Builder()
                .url(currentUrl)
                .get()
                .tag(RetryCookies::class.java, RetryCookies { request, headers ->
                    cookieStore.absorbSetCookies(headers, request.url.toString())
                    cookieStore.headerFor(request.url)
                })
                .header("Cookie", cookieStore.headerFor(currentUrl))
                .header("User-Agent", EduVulcanWebAuthenticator.USER_AGENT)
                .header("Accept", accept)
            if (includeXRequestedWith) {
                reqBuilder.header("X-Requested-With", "XMLHttpRequest")
            }
            currentReferer?.let { source ->
                val safeReferer = if (source.host == currentUrl.host) {
                    source.newBuilder().fragment(null).build()
                } else {
                    source.newBuilder().encodedPath("/").query(null).fragment(null).build()
                }
                reqBuilder.header("Referer", safeReferer.toString())
            }

            okHttp.newCall(reqBuilder.build()).execute().use { res ->
                cookieStore.absorbSetCookies(res.headers("Set-Cookie"), currentUrl.toString())
                val code = res.code
                if (code == 429) {
                    throw IOException("Serwer eduVULCAN chwilowo ograniczył liczbę zapytań (HTTP 429).")
                }
                if (code in 500..599) {
                    throw IOException("Serwer eduVULCAN jest chwilowo niedostępny (HTTP $code).")
                }
                if (code == 401) {
                    throw EduVulcanSessionExpiredException("Sesja eduVULCAN wygasła (HTTP 401).")
                }
                if (code == 403) {
                    val body = res.body?.string().orEmpty()
                    if (isLoginBody(body)) {
                        throw EduVulcanSessionExpiredException("Sesja eduVULCAN wygasła (HTTP 403).")
                    }
                    throw EduVulcanAccessDeniedException("Brak dostępu do eduVULCAN (HTTP 403).")
                }
                if (code in setOf(301, 302, 303, 307, 308)) {
                    val location = res.header("Location")?.trim().orEmpty()
                    val resolved = if (location.isNotBlank()) currentUrl.resolve(location) else null
                    if (resolved == null || !EduVulcanWebSecurity.isTrustedUrl(resolved.toString())) {
                        throw IOException("Odrzucono nieprawidłowe lub niezaufane przekierowanie eduVULCAN.")
                    }
                    if (resolved == currentUrl && isLoginPage(currentUrl) && res.headers("Set-Cookie").isEmpty()) {
                        // Przerwij pętlę logowania. Zwykłe zapytanie API może jeszcze skorzystać z SSO.
                        if (includeXRequestedWith && !verifyingSso) {
                            throw EduVulcanSessionExpiredException("Dziennik eduVULCAN wymaga odnowienia przez SSO.")
                        }
                        throw IOException("Pętla przekierowań podczas odnowienia sesji eduVULCAN.")
                    }
                    currentReferer = currentUrl
                    currentUrl = resolved
                    return@use
                }
                val body = res.body?.string().orEmpty()
                if (looksLikeAutoSubmitOidcForm(body)) {
                    if (verifyingSso) throw IOException(ERR_OIDC_WEBVIEW_NEEDED)
                    if (includeXRequestedWith) {
                        throw EduVulcanSessionExpiredException("Sesja dziennika eduVULCAN wymaga odnowienia przez SSO.")
                    }
                } else if (isLoginBody(body) || (res.isSuccessful && isLoginPage(currentUrl))) {
                    throw EduVulcanSessionExpiredException("Sesja eduVULCAN wygasła – wymagane ponowne logowanie.")
                }
                return EduVulcanHttpResult(code = code, finalUrl = currentUrl.toString(), body = body)
            }
        }
        throw IOException("Zbyt wiele przekierowań podczas komunikacji z eduVULCAN.")
    }

    private fun warmUpAndVerifyContext(
        baseUrl: String,
        cookieStore: EduVulcanSessionCookieStore,
        accountKey: String? = null,
        forceNetwork: Boolean = false,
        ssoStudentKey: String? = null
    ): JSONObject {
        val verifyingSso = ssoStudentKey != null
        if (!forceNetwork && accountKey != null) {
            val cached = verifiedContextByAccount[accountKey]
            if (cached != null && cached.baseUrl == baseUrl &&
                System.currentTimeMillis() - cached.verifiedAtMs < CONTEXT_CACHE_TTL_MS
            ) {
                return cached.json
            }
        }
        if (forceNetwork && accountKey != null) {
            verifiedContextByAccount.remove(accountKey)
        }
        val ctxUrl = apiUrl("$baseUrl/api/Context")
        val res = try {
            executeEduVulcanGet(
                url = ctxUrl,
                cookieStore = cookieStore,
                accept = "application/json",
                referer = "$baseUrl/App",
                verifyingSso = verifyingSso
            )
        } catch (expired: EduVulcanSessionExpiredException) {
            if (accountKey != null) verifiedContextByAccount.remove(accountKey)
            throw expired
        }
        // Dziennik sygnalizuje brak sesji również przez 409 z komunikatem w JSON.
        if (res.code == 409) {
            val message = runCatching { JSONObject(res.body).optString("message") }.getOrNull()
            if (message?.trim()?.trimEnd('.').equals("Brak uprawnień", ignoreCase = true)) {
                if (accountKey != null) verifiedContextByAccount.remove(accountKey)
                throw EduVulcanSessionExpiredException("Sesja eduVULCAN jest nieaktywna (HTTP 409).")
            }
        }
        if (!res.isSuccessful) {
            throw IOException("Błąd sprawdzania kontekstu eduVULCAN (HTTP ${res.code}).")
        }
        val json = runCatching { JSONObject(res.body) }.getOrNull()
        val students = json?.optJSONArray("uczniowie") ?: json?.optJSONArray("Uczniowie")
        if (json == null || students == null) {
            if (accountKey != null) verifiedContextByAccount.remove(accountKey)
            // Pusta wartość listy uczniów pozwala spróbować SSO, lecz sama nie potwierdza
            // wygaśnięcia logowania do portalu, podobnie jak odpowiedź serwisowa HTML.
            if (!verifyingSso && json != null &&
                listOf("uczniowie", "Uczniowie").any { json.has(it) && json.isNull(it) }
            ) {
                throw EduVulcanSessionExpiredException("Dziennik eduVULCAN wymaga odnowienia przez SSO.")
            }
            throw IOException("Nieprawidłowa odpowiedź kontekstu eduVULCAN.")
        }
        if (!ssoStudentKey.isNullOrBlank() && students.length() > 0) {
            val matchesAccount = (0 until students.length()).any { i ->
                val student = students.optJSONObject(i) ?: return@any false
                student.optString("key").ifBlank { student.optString("Key") }.trim() == ssoStudentKey
            }
            if (!matchesAccount) {
                throw EduVulcanSessionExpiredException("Wybierz właściwy profil ucznia w oknie logowania eduVULCAN.")
            }
        }
        if (accountKey != null) {
            verifiedContextByAccount[accountKey] = CachedContext(baseUrl, json, System.currentTimeMillis())
        }
        return json
    }

    private fun fetchDetailJson(
        baseUrl: String,
        endpoint: String,
        key: String,
        itemId: String,
        cookieStore: EduVulcanSessionCookieStore
    ): JSONObject? {
        return try {
            val url = apiUrl("$baseUrl/api/$endpoint")
                .newBuilder()
                .addQueryParameter("key", key)
                .addQueryParameter("id", itemId)
                .build()

            val res = executeEduVulcanGet(
                url = url,
                cookieStore = cookieStore,
                accept = "application/json",
                referer = "$baseUrl/App"
            )
            if (res.isSuccessful) {
                val body = res.body.trim()
                when {
                    body.startsWith("{") -> JSONObject(body)
                    body.startsWith("[") -> JSONArray(body).optJSONObject(0)
                    else -> null
                }
            } else null
        } catch (expired: EduVulcanSessionExpiredException) {
            throw expired
        } catch (e: Exception) {
            Log.w("VulcanApiClient", "Nie udało się pobrać szczegółów $endpoint (${e::class.simpleName})")
            null
        }
    }

    private fun isLoginPage(url: HttpUrl): Boolean =
        LOGIN_PATH.containsMatchIn(url.encodedPath)

    private fun isLoginBody(body: String): Boolean =
        body.trimStart().startsWith('<') &&
            (LOGIN_INPUT.containsMatchIn(body) ||
                body.contains("captcha-wrapper", ignoreCase = true) ||
                body.contains("sesja wygasła", ignoreCase = true))

    companion object {
        internal const val ERR_OIDC_WEBVIEW_NEEDED = "OIDC_FORM_NEEDS_WEBVIEW"
        private const val CONTEXT_CACHE_TTL_MS = 60_000L
        private const val REQUEST_MIN_GAP_MS = 120L
        private val LOGIN_PATH = Regex("""/(?:logowanie|login(?:\.aspx)?|end/nieaktywnyuczen)/?$""", RegexOption.IGNORE_CASE)
        private val LOGIN_INPUT = Regex("""<input\b[^>]*\b(?:id|name)\s*=\s*["']?(?:username|password)["'\s/>]""", RegexOption.IGNORE_CASE)
    }

    private fun stripHtml(raw: String): String {
        if (raw.isBlank()) return ""
        return raw
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)</(p|div|li|tr)>"), "\n")
            .replace(Regex("<[^>]+>"), "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    /**
     * Starsza metoda rejestracji przez Token/Symbol/PIN (zachowana dla kompatybilności wstecznej).
     */
    fun register(input: VulcanRegistrationInput): Result<VulcanAccount> {
        val cleanToken = input.token.trim()
        val cleanSymbol = input.symbol.trim()
        val cleanPin = input.pin.trim()

        if (cleanToken.isBlank() || cleanSymbol.isBlank() || cleanPin.isBlank()) {
            return Result.failure(IllegalArgumentException("Token, Symbol i PIN nie mogą być puste"))
        }

        if (!Regex("[A-Za-z0-9_-]+").matches(cleanSymbol)) {
            return Result.failure(IllegalArgumentException("Nieprawidłowy symbol VULCAN"))
        }

        val keyPair = VulcanCrypto.generateKeyAndCertificate()

        val requestBodyJson = JSONObject().apply {
            put("pin", cleanPin)
            put("token", cleanToken)
            put("symbol", cleanSymbol)
            put("deviceModel", "Elektron-Vulcan (Android)")
            put("certificate", keyPair.certificatePem)
            put("certificateType", "X509")
            put("certificateThumbprint", keyPair.certificateThumbprintHex)
            put("selfSigned", true)
        }.toString()

        val candidateUrls = listOf(
            "https://uonetplus-komunikacja.vulcan.net.pl/$cleanSymbol/api/mobile/register/new",
            "https://uonetplus-komunikacja.vulcan.net.pl/$cleanSymbol/mobile-api/v1/register",
            "https://api.vulcan.net.pl/powiat/api/mobile/register/new",
            "https://api.vulcan.net.pl/$cleanSymbol/api/mobile/register/new"
        )

        var lastError: Exception? = null

        for (url in candidateUrls) {
            try {
                val nowGmt = DateTimeFormatter.RFC_1123_DATE_TIME.format(ZonedDateTime.now(ZoneOffset.UTC))
                val request = Request.Builder()
                    .url(url)
                    .post(requestBodyJson.toRequestBody(jsonMediaType))
                    .header("Accept", "application/json")
                    .header("vDate", nowGmt)
                    .header("vOS", "Android")
                    .header("vDeviceModel", "Elektron-Vulcan (Android)")
                    .build()

                okHttp.newCall(request).execute().use { response ->
                    val code = response.code
                    val bodyStr = response.body?.string().orEmpty()

                    if (response.isSuccessful && bodyStr.isNotBlank()) {
                        val json = JSONObject(bodyStr)
                        val status = json.optInt("Status", -1)
                        if (status == 0) {
                            val account = parseRegistrationEnvelope(json, input, keyPair)
                            return Result.success(account)
                        } else {
                            val message = json.optString("Message").ifBlank { "Błąd rejestracji VULCAN (Status $status)" }
                            lastError = IOException(message)
                        }
                    } else if (code == 400 || code == 401 || code == 403) {
                        val message = runCatching { JSONObject(bodyStr).optString("Message").takeIf { it.isNotBlank() } }.getOrNull()
                            ?: "Błędny token, symbol lub PIN (HTTP $code)"
                        lastError = IOException(message)
                    }
                }
            } catch (e: Exception) {
                lastError = e
            }
        }

        return Result.failure(lastError ?: IOException("Nie udało się połączyć z serwerem VULCAN."))
    }

    private fun fetchHebeEvents(account: VulcanAccount): Result<List<SchoolEvent>> {
        val baseRestUrl = account.restUrl.trimEnd('/')
        if (!EduVulcanWebSecurity.isTrustedApiBase(baseRestUrl)) {
            return Result.failure(IOException("Nieprawidłowy adres API VULCAN."))
        }
        val endpoints = listOf(
            "api/mobile/exam/byPupil?pupilId=${account.pupilId}",
            "api/mobile/schedule/exam?pupilId=${account.pupilId}"
        )

        val allEvents = mutableListOf<SchoolEvent>()
        val privateKey = runCatching { VulcanCrypto.parsePrivateKey(account.privateKeyPkcs8Base64) }
            .getOrElse { return Result.failure(it) }

        var fetchedAny = false
        var lastException: Exception? = null

        for (endpoint in endpoints) {
            val fullUrl = "$baseRestUrl/$endpoint"
            val canonicalPath = endpoint.substringBefore('?')

            try {
                val nowGmt = DateTimeFormatter.RFC_1123_DATE_TIME.format(ZonedDateTime.now(ZoneOffset.UTC))
                val stringToSign = "$canonicalPath\n\n$nowGmt"
                val signature = VulcanCrypto.sign(privateKey, stringToSign)

                val request = Request.Builder()
                    .url(fullUrl)
                    .get()
                    .header("Accept", "application/json")
                    .header("vDate", nowGmt)
                    .header("vOS", "Android")
                    .header("vDeviceModel", "Elektron-Vulcan (Android)")
                    .header("vCanonicalUrl", canonicalPath)
                    .header("Signature", signature)
                    .build()

                okHttp.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val bodyStr = response.body?.string().orEmpty()
                        if (bodyStr.isNotBlank()) {
                            val events = parseLegacyOrGroupedExamsJson(bodyStr)
                            allEvents.addAll(events)
                            fetchedAny = true
                        }
                    }
                }
            } catch (e: Exception) {
                lastException = e
            }
        }

        if (fetchedAny) {
            return Result.success(allEvents.distinctBy { it.id })
        }
        if (lastException != null) {
            return Result.failure(lastException)
        }
        return Result.success(emptyList())
    }

    private fun parseRegistrationEnvelope(
        json: JSONObject,
        input: VulcanRegistrationInput,
        keyPair: VulcanCrypto.KeyCertificatePair
    ): VulcanAccount {
        var envelopeObj: JSONObject? = null
        if (json.has("Envelope")) {
            val env = json.get("Envelope")
            if (env is JSONObject) {
                envelopeObj = env
            } else if (env is JSONArray && env.length() > 0) {
                envelopeObj = env.getJSONObject(0)
            }
        }

        val restUrl = envelopeObj?.optString("RestURL")
            ?.takeIf { it.isNotBlank() }
            ?: "https://uonetplus-uczen.vulcan.net.pl/${input.symbol.trim()}/"

        require(EduVulcanWebSecurity.isTrustedApiBase(restUrl)) { "Nieprawidłowy adres API VULCAN." }

        val pupilObj = envelopeObj?.optJSONObject("Pupil")
        val pupilId = pupilObj?.optInt("Id", 0) ?: envelopeObj?.optInt("PupilId", 0) ?: 0
        val firstName = pupilObj?.optString("FirstName").orEmpty()
        val lastName = pupilObj?.optString("LastName").orEmpty()
        val pupilName = if (firstName.isNotBlank() || lastName.isNotBlank()) {
            "$firstName $lastName".trim()
        } else {
            "Uczeń"
        }

        val unitObj = envelopeObj?.optJSONObject("ConstituentUnit")
            ?: envelopeObj?.optJSONObject("Unit")
        val schoolName = unitObj?.optString("Name")
            ?.ifBlank { unitObj.optString("Short") }
            ?: input.symbol.trim()

        return VulcanAccount(
            token = input.token.trim(),
            symbol = input.symbol.trim(),
            pin = input.pin.trim(),
            pupilId = pupilId,
            pupilName = pupilName,
            schoolName = schoolName,
            restUrl = restUrl,
            certificatePem = keyPair.certificatePem,
            certificateThumbprint = keyPair.certificateThumbprintHex,
            privateKeyPkcs8Base64 = keyPair.privateKeyPkcs8Base64,
            isEduVulcan = false
        )
    }

    private fun parseLegacyOrGroupedExamsJson(jsonString: String): List<SchoolEvent> {
        val events = mutableListOf<SchoolEvent>()
        val root = runCatching { JSONObject(jsonString) }.getOrNull() ?: return emptyList()

        // Obsługa SprawdzianyGroupedByDayList (UONET+)
        if (root.has("data") && root.get("data") is JSONArray) {
            val dataArr = root.getJSONArray("data")
            for (d in 0 until dataArr.length()) {
                val wrapper = dataArr.optJSONObject(d) ?: continue
                val grouped = wrapper.optJSONArray("SprawdzianyGroupedByDayList")
                if (grouped != null) {
                    for (g in 0 until grouped.length()) {
                        val dayObj = grouped.optJSONObject(g) ?: continue
                        val date = parseDateOrNull(dayObj.optString("Data")) ?: continue
                        val exams = dayObj.optJSONArray("Sprawdziany") ?: continue
                        for (e in 0 until exams.length()) {
                            val ex = exams.optJSONObject(e) ?: continue
                            val id = ex.optString("Id").ifBlank { "${date}_$e" }
                            val subject = ex.optString("Nazwa")
                            val teacher = ex.optString("Pracownik")
                            val opis = ex.optString("Opis")
                            val rodzaj = ex.optInt("Rodzaj", 1)
                            val (label, type) = when (rodzaj) {
                                1 -> "Sprawdzian" to SchoolEventType.EXAM
                                2 -> "Kartkówka" to SchoolEventType.QUIZ
                                3 -> "Praca klasowa" to SchoolEventType.EXAM
                                else -> "Sprawdzian" to SchoolEventType.EXAM
                            }
                            val title = if (subject.isNotBlank()) "$label: $subject" else label
                            val desc = buildString {
                                if (opis.isNotBlank()) append(opis)
                                if (teacher.isNotBlank()) {
                                    if (isNotEmpty()) append("\n")
                                    append("Nauczyciel: ").append(teacher)
                                }
                            }
                            events.add(
                                SchoolEvent(
                                    id = "vulcan_$id",
                                    title = title,
                                    description = desc.ifBlank { null },
                                    type = type,
                                    subject = subject.ifBlank { null },
                                    date = date,
                                    timeFrom = null,
                                    timeTo = null,
                                    location = null,
                                    rawSummary = "$title $subject $opis"
                                )
                            )
                        }
                    }
                    return events
                }
            }
        }

        val envelopeArray: JSONArray = when {
            root.has("Envelope") && root.get("Envelope") is JSONArray -> root.getJSONArray("Envelope")
            root.has("Envelope") && root.get("Envelope") is JSONObject -> JSONArray().put(root.getJSONObject("Envelope"))
            root.has("Data") && root.get("Data") is JSONArray -> root.getJSONArray("Data")
            else -> JSONArray()
        }

        for (i in 0 until envelopeArray.length()) {
            val item = envelopeArray.optJSONObject(i) ?: continue
            val id = item.optString("Id").ifBlank { "vulcan_exam_$i" }
            val subject = when {
                item.has("Subject") && item.get("Subject") is JSONObject -> {
                    val sObj = item.getJSONObject("Subject")
                    sObj.optString("Name").ifBlank { sObj.optString("Code") }
                }
                item.has("Subject") -> item.optString("Subject")
                else -> ""
            }
            val typeStr = item.optString("Type").ifBlank { item.optString("TypeName") }
            val eventType = mapEventType(typeStr)
            val content = item.optString("Content")
                .ifBlank { item.optString("Topic") }
                .ifBlank { item.optString("Description") }

            val teacher = when {
                item.has("Creator") && item.get("Creator") is JSONObject -> item.getJSONObject("Creator").optString("DisplayName")
                item.has("Teacher") && item.get("Teacher") is JSONObject -> item.getJSONObject("Teacher").optString("DisplayName")
                item.has("Creator") -> item.optString("Creator")
                else -> ""
            }

            var date: LocalDate? = null
            var time: LocalTime? = null

            if (item.has("Deadline") && item.get("Deadline") is JSONObject) {
                val dObj = item.getJSONObject("Deadline")
                date = parseDateOrNull(dObj.optString("Date"))
                time = parseTimeOrNull(dObj.optString("Time"))
            } else if (item.has("Deadline")) {
                date = parseDateOrNull(item.optString("Deadline"))
            }
            if (date == null && item.has("Date")) {
                date = parseDateOrNull(item.optString("Date"))
            }
            if (date == null) continue

            val title = buildString {
                if (typeStr.isNotBlank()) append(typeStr)
                if (subject.isNotBlank()) {
                    if (isNotEmpty()) append(": ")
                    append(subject)
                }
                if (isEmpty()) append("Wydarzenie szkolne")
            }

            val fullDescription = buildString {
                if (content.isNotBlank()) append(content)
                if (teacher.isNotBlank()) {
                    if (isNotEmpty()) append("\n")
                    append("Nauczyciel: ").append(teacher)
                }
            }

            events.add(
                SchoolEvent(
                    id = "vulcan_$id",
                    title = title,
                    description = fullDescription.ifBlank { null },
                    type = eventType,
                    subject = subject.ifBlank { null },
                    date = date,
                    timeFrom = time,
                    timeTo = null,
                    location = null,
                    rawSummary = "$title $subject $content"
                )
            )
        }

        return events
    }

    private fun mapEventType(typeStr: String): SchoolEventType {
        val lower = typeStr.lowercase(Locale.getDefault())
        return when {
            lower.contains("kartk") -> SchoolEventType.QUIZ
            lower.contains("sprawdzian") || lower.contains("klasow") || lower.contains("test") || lower.contains("egzamin") -> SchoolEventType.EXAM
            lower.contains("domow") || lower.contains("zadanie") -> SchoolEventType.HOMEWORK
            else -> SchoolEventType.OTHER
        }
    }

    private fun parseDateOrNull(str: String?): LocalDate? {
        if (str.isNullOrBlank()) return null
        val clean = str.substringBefore('T').substringBefore(' ').trim()
        if (clean.isBlank() || clean.equals("null", ignoreCase = true)) return null
        val formatters = listOf(
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("dd.MM.yyyy"),
            DateTimeFormatter.ofPattern("d.MM.yyyy"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd")
        )
        for (fmt in formatters) {
            val date = runCatching { LocalDate.parse(clean, fmt) }.getOrNull()
            if (date != null && date.year in 2020..2100) return date
        }
        return null
    }

    private fun parseTimeOrNull(str: String?): LocalTime? {
        if (str.isNullOrBlank()) return null
        val clean = str.trim().substringBefore('Z')
        val formatters = listOf(
            DateTimeFormatter.ofPattern("HH:mm:ss"),
            DateTimeFormatter.ofPattern("H:mm:ss"),
            DateTimeFormatter.ofPattern("HH:mm"),
            DateTimeFormatter.ofPattern("H:mm")
        )
        for (fmt in formatters) {
            val time = runCatching { LocalTime.parse(clean, fmt) }.getOrNull()
            if (time != null) return time
        }
        return null
    }
}
