package pl.zse.bydgoszcz.elektron.data.repository

import android.content.Context
import android.util.Log
import android.webkit.CookieManager
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import pl.zse.bydgoszcz.elektron.data.local.CredentialCipher
import pl.zse.bydgoszcz.elektron.data.local.CredentialMigration
import pl.zse.bydgoszcz.elektron.data.local.KeystoreCredentialCipher
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import pl.zse.bydgoszcz.elektron.domain.util.runCatchingCancellable
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import pl.zse.bydgoszcz.elektron.data.local.AttendanceDao
import pl.zse.bydgoszcz.elektron.data.local.AttendanceEntity
import pl.zse.bydgoszcz.elektron.data.local.GradeDao
import pl.zse.bydgoszcz.elektron.data.local.SchoolEventDao
import pl.zse.bydgoszcz.elektron.data.local.SchoolEventEntity
import pl.zse.bydgoszcz.elektron.data.remote.parser.IcalParser
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.EduVulcanSessionCookieStore
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.EduVulcanSessionExpiredException
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.PartialAttendanceException
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.EduVulcanWebAuthenticator
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.VulcanApiClient
import pl.zse.bydgoszcz.elektron.domain.model.EduVulcanSession
import pl.zse.bydgoszcz.elektron.domain.model.SchoolEvent
import pl.zse.bydgoszcz.elektron.domain.model.SchoolEventType
import pl.zse.bydgoszcz.elektron.domain.model.SubjectAttendance
import pl.zse.bydgoszcz.elektron.domain.model.VulcanAccount
import pl.zse.bydgoszcz.elektron.domain.model.VulcanRegistrationInput
import pl.zse.bydgoszcz.elektron.domain.repository.CalendarRepository
import pl.zse.bydgoszcz.elektron.work.NotificationSink
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

// Uszkodzony plik (np. przerwany zapis) nie może wywalić każdego ekranu ani widżetu,
// który czyta stan sesji — zaczynamy od pustego magazynu i logujemy przyczynę.
private val Context.calendarPreferences: DataStore<Preferences> by preferencesDataStore(
    name = "calendar_prefs",
    produceMigrations = { listOf(CredentialMigration(KeystoreCredentialCipher())) },
    corruptionHandler = ReplaceFileCorruptionHandler { e ->
        Log.w("CalendarRepository", "Uszkodzony magazyn ustawień kalendarza – odtwarzam pusty", e)
        emptyPreferences()
    }
)

/**
 * DataStore zmienił nazwę z `calendar_preferences` na `calendar_prefs` w 2.1.3 bez migracji pliku,
 * więc aktualizacja gubiła zapisaną sesję eduVULCAN. Skopiuj stary plik raz, ale nigdy nie
 * nadpisuj magazynu, który już zawiera dane (0 bajtów oznacza pusty magazyn).
 * Po migracji usuwa stary plik, aby nieszyfrowane poświadczenia nie trafiały do kopii zapasowej.
 */
internal fun migrateLegacyCalendarPreferences(datastoreDir: File): Boolean {
    val legacy = File(datastoreDir, "calendar_preferences.preferences_pb")
    if (!legacy.exists()) return false
    val current = File(datastoreDir, "calendar_prefs.preferences_pb")
    if (current.exists() && current.length() > 0L) {
        runCatching { legacy.delete() }
        return false
    }
    return runCatching {
        legacy.copyTo(current, overwrite = true)
        legacy.delete()
        true
    }.getOrDefault(false)
}

@Singleton
class CalendarRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val schoolEventDao: SchoolEventDao,
    private val attendanceDao: AttendanceDao,
    private val gradeDao: GradeDao,
    private val okHttp: OkHttpClient,
    private val vulcanApiClient: VulcanApiClient,
    private val eduVulcanAuthenticator: EduVulcanWebAuthenticator,
    private val notificationSink: NotificationSink
) : CalendarRepository {

    private val store: DataStore<Preferences> = context.run {
        val datastoreDir = File(filesDir, "datastore")
        if (migrateLegacyCalendarPreferences(datastoreDir)) {
            Log.i("CalendarRepository", "Zmigrowano ustawienia kalendarza (calendar_preferences → calendar_prefs)")
        }
        calendarPreferences
    }
    private val accountOperations = Mutex()
    // Pod accountOperations. Sama zmiana zapisu (np. migracja lub Set-Cookie z 401)
    // nie potwierdza, że równoległe odnowienie zakończyło się pomyślnie.
    private var lastVerifiedRefresh: String? = null
    @Volatile
    private var cachedAccountFallback: VulcanAccount? = null
    private val calendarHttp = okHttp.newBuilder()
        .apply { interceptors().removeAll { it is okhttp3.logging.HttpLoggingInterceptor } }
        .followRedirects(false)
        .followSslRedirects(false)
        .cache(null).build()
    internal var credentialCipher: CredentialCipher = KeystoreCredentialCipher()
    private val keystoreLossLogged = AtomicBoolean(false)
    private fun credential(prefs: Preferences, key: Preferences.Key<String>): String? =
        prefs[key]?.let { raw ->
            val decrypted = runCatching { credentialCipher.decrypt(raw, key.name) }
                .recoverCatching {
                    // Jednorazowe ponowienie w razie chwilowej blokady Android Keystore w tle
                    credentialCipher.decrypt(raw, key.name)
                }
            decrypted.getOrNull() ?: run {
                // Bez logu utrata dostępu do Keystore wyglądała jak zwykłe wylogowanie.
                if (keystoreLossLogged.compareAndSet(false, true)) {
                    Log.w(
                        "CalendarRepository",
                        "Nie można odszyfrować zapisanych danych sesji – Android Keystore odmówił dostępu; konto może wymagać ponownego logowania",
                        decrypted.exceptionOrNull()
                    )
                }
                null
            }
        }
    private fun encrypt(value: String, key: Preferences.Key<String>): String = credentialCipher.encrypt(value, key.name)

    private object Keys {
        val CALENDAR_URL = stringPreferencesKey("encrypted_calendar_url")
        val LAST_SYNC_EPOCH = longPreferencesKey("last_sync_epoch")
        val LAST_SYNC_ERROR = stringPreferencesKey("last_sync_error")

        // Poświadczenia i stan sesji eduVULCAN / VULCAN
        val VULCAN_TOKEN = stringPreferencesKey("encrypted_vulcan_token")
        val VULCAN_SYMBOL = stringPreferencesKey("encrypted_vulcan_symbol")
        val VULCAN_PUPIL_ID = intPreferencesKey("vulcan_pupil_id")
        val VULCAN_PUPIL_NAME = stringPreferencesKey("encrypted_vulcan_pupil_name")
        val VULCAN_SCHOOL_NAME = stringPreferencesKey("encrypted_vulcan_school_name")
        val VULCAN_REST_URL = stringPreferencesKey("encrypted_vulcan_rest_url")
        val VULCAN_CERT_PEM = stringPreferencesKey("encrypted_vulcan_cert_pem")
        val VULCAN_THUMBPRINT = stringPreferencesKey("encrypted_vulcan_thumbprint")
        val VULCAN_PRIVATE_KEY_PKCS8 = stringPreferencesKey("encrypted_vulcan_private_key_pkcs8")
        val VULCAN_IS_EDUVULCAN = booleanPreferencesKey("vulcan_is_eduvulcan")
        val VULCAN_SAVED_PASSWORD = stringPreferencesKey("encrypted_vulcan_saved_password")

        // Rozszerzone dane sesji eduVULCAN
        val EDU_DOMAIN = stringPreferencesKey("encrypted_edu_domain")
        val EDU_LOGIN = stringPreferencesKey("encrypted_edu_login")
        val EDU_STUDENT_KEY = stringPreferencesKey("encrypted_edu_student_key")
        val EDU_COOKIES = stringPreferencesKey("encrypted_edu_cookies")
        val EDU_PROFILE_URL = stringPreferencesKey("encrypted_edu_profile_url")
        val EDU_REAUTH_REQUIRED = booleanPreferencesKey("edu_reauth_required")
    }

    override val calendarUrl: Flow<String?> = store.data.map { prefs ->
        credential(prefs, Keys.CALENDAR_URL)
    }.distinctUntilChanged()

    override val eduVulcanReauthRequired: Flow<Boolean> = store.data.map { prefs ->
        prefs[Keys.VULCAN_IS_EDUVULCAN] == true && prefs[Keys.EDU_REAUTH_REQUIRED] == true
    }.distinctUntilChanged()

    override val vulcanAccount: Flow<VulcanAccount?> = store.data.map { prefs ->
        val symbol = credential(prefs, Keys.VULCAN_SYMBOL).orEmpty()
        val restUrl = credential(prefs, Keys.VULCAN_REST_URL).orEmpty()
        val isEdu = prefs[Keys.VULCAN_IS_EDUVULCAN] ?: false

        if (symbol.isBlank() && restUrl.isBlank()) {
            // Jeśli zaszyfrowane klucze istnieją w DataStore, a Keystore chwilowo odmówił dostępu w tle,
            // zwracamy ostatni poprawnie odczytany obiekt konta zamiast fałszywego stanu "wylogowano".
            if (prefs[Keys.VULCAN_SYMBOL] != null || prefs[Keys.VULCAN_REST_URL] != null) {
                cachedAccountFallback
            } else {
                cachedAccountFallback = null
                null
            }
        } else {
            VulcanAccount(
                token = credential(prefs, Keys.VULCAN_TOKEN).orEmpty(),
                symbol = symbol,
                pupilId = prefs[Keys.VULCAN_PUPIL_ID] ?: 0,
                pupilName = credential(prefs, Keys.VULCAN_PUPIL_NAME).orEmpty(),
                schoolName = credential(prefs, Keys.VULCAN_SCHOOL_NAME).orEmpty(),
                restUrl = restUrl,
                certificatePem = credential(prefs, Keys.VULCAN_CERT_PEM).orEmpty(),
                certificateThumbprint = credential(prefs, Keys.VULCAN_THUMBPRINT).orEmpty(),
                privateKeyPkcs8Base64 = credential(prefs, Keys.VULCAN_PRIVATE_KEY_PKCS8).orEmpty(),
                isEduVulcan = isEdu,
                domain = credential(prefs, Keys.EDU_DOMAIN)?.ifBlank { "eduvulcan.pl" } ?: "eduvulcan.pl",
                studentKey = credential(prefs, Keys.EDU_STUDENT_KEY).orEmpty(),
                cookiesHeader = credential(prefs, Keys.EDU_COOKIES).orEmpty(),
                loginUsername = credential(prefs, Keys.EDU_LOGIN).orEmpty(),
                profileUrl = credential(prefs, Keys.EDU_PROFILE_URL).orEmpty()
            ).also { cachedAccountFallback = it }
        }
    }.distinctUntilChanged()

    override suspend fun setCalendarUrl(url: String?) {
        val cleanUrl = url?.trim()?.takeIf { it.isNotBlank() }
        if (cleanUrl != null) {
            parseSafeIcalUrl(cleanUrl)
                ?: throw IllegalArgumentException("Nieprawidłowy adres kalendarza iCal (wymagany publiczny adres HTTPS).")
        }
        store.edit { prefs ->
            if (cleanUrl != null) {
                prefs[Keys.CALENDAR_URL] = encrypt(cleanUrl, Keys.CALENDAR_URL)
            } else {
                prefs.remove(Keys.CALENDAR_URL)
            }
            prefs.remove(Keys.LAST_SYNC_ERROR)
        }
    }

    override suspend fun connectEduVulcan(session: EduVulcanSession): Result<VulcanAccount> =
        accountOperations.withLock { runCatchingCancellable { connectEduVulcanLocked(session).getOrThrow() } }

    private suspend fun connectEduVulcanLocked(session: EduVulcanSession): Result<VulcanAccount> = withContext(Dispatchers.IO) {
        val existingAccount = vulcanAccount.first()
        val account = session.toVulcanAccount()
        val sameEduAccount = existingAccount != null &&
            existingAccount.isEduVulcan &&
            existingAccount.symbol.equals(account.symbol, ignoreCase = true) &&
            (existingAccount.studentKey.isBlank() || account.studentKey.isBlank() || existingAccount.studentKey == account.studentKey)

        if (!sameEduAccount) {
            clearPrivateSchoolData()
        }
        vulcanApiClient.clearCachedCookies()
        vulcanApiClient.updateCachedCookies(account, account.cookiesHeader)
        saveEduVulcanSessionToPrefs(session, account)
        // Natychmiastowa synchronizacja sprawdzianów oraz frekwencji
        syncLocked()
        Result.success(vulcanAccount.first() ?: account)
    }

    override suspend fun loginEduVulcanWithPassword(username: String, password: String): Result<VulcanAccount> =
        accountOperations.withLock { runCatchingCancellable { loginEduVulcanLocked(username, password).getOrThrow() } }

    private suspend fun loginEduVulcanLocked(
        @Suppress("UNUSED_PARAMETER") username: String,
        @Suppress("UNUSED_PARAMETER") password: String
    ): Result<VulcanAccount> = withContext(Dispatchers.IO) {
        val err = EduVulcanSessionExpiredException("Zaloguj się przez okno logowania eduVULCAN w aplikacji.")
        saveSyncError(err.localizedMessage ?: "Wymagane logowanie w oknie eduVULCAN.")
        Result.failure(err)
    }

    override suspend fun refreshEduVulcanSession(): Result<VulcanAccount> =
        refreshEduVulcanSession(failedCookiesHeader = null)

    override suspend fun refreshEduVulcanSession(failedCookiesHeader: String?): Result<VulcanAccount> =
        accountOperations.withLock {
            withContext(Dispatchers.IO) { refreshEduVulcanSessionLocked(failedCookiesHeader) }
        }

    override suspend fun keepAliveEduVulcanSession() {
        accountOperations.withLock {
            withContext(Dispatchers.IO) {
                val account = vulcanAccount.first() ?: return@withContext
                if (!account.isEduVulcan || eduVulcanReauthRequired.first()) return@withContext
                val pingRes = vulcanApiClient.pingEduVulcanContext(account)
                // Również odpowiedź 401/503 może zmienić zestaw ciasteczek przed kolejną próbą.
                persistCookiesIfUpdatedLocked(account)
                if (pingRes.isSuccess) {
                    return@withContext
                }
                if (pingRes.exceptionOrNull() is EduVulcanSessionExpiredException) {
                    // Ciche odświeżenie sesji dziennika przez SSO HTTP, gdy sesja SSO eduvulcan.pl nadal żyje
                    refreshEduVulcanSessionLocked(allowWebViewFallback = false).getOrThrow()
                } else {
                    pingRes.getOrThrow()
                }
            }
        }
    }

    override suspend fun updateEduVulcanCookies(cookiesHeader: String) {
        if (cookiesHeader.isBlank()) return
        accountOperations.withLock {
            withContext(Dispatchers.IO) {
                val active = vulcanAccount.first() ?: return@withContext
                val cached = vulcanApiClient.latestCookiesFor(active)
                // Spóźniony zapis po równoległym pobraniu nie może cofnąć świeższej rotacji z pamięci.
                if (cached != cookiesHeader) return@withContext
                persistCookiesIfUpdatedLocked(active)
            }
        }
    }

    private suspend fun saveCookiesLocked(
        account: VulcanAccount,
        cookiesHeader: String,
        verifiedRefresh: Boolean = false
    ): VulcanAccount {
        store.edit { prefs ->
            prefs[Keys.EDU_COOKIES] = encrypt(cookiesHeader, Keys.EDU_COOKIES)
            if (verifiedRefresh) prefs.remove(Keys.EDU_REAUTH_REQUIRED)
        }
        lastVerifiedRefresh = cookiesHeader.takeIf { verifiedRefresh }
        // Klient HTTP aktualizuje pamięć przy odbiorze odpowiedzi. Po zapisie na dysk
        // może już mieć nowsze ciasteczka z kolejnego żądania.
        return account.copy(cookiesHeader = cookiesHeader).also { cachedAccountFallback = it }
    }

    private suspend fun persistCookiesIfUpdatedLocked(account: VulcanAccount): VulcanAccount {
        if (!account.isEduVulcan) return account
        val updated = vulcanApiClient.latestCookiesFor(account)
        if (updated.isNotBlank() &&
            EduVulcanSessionCookieStore.semanticSignature(updated) !=
            EduVulcanSessionCookieStore.semanticSignature(account.cookiesHeader)
        ) {
            return saveCookiesLocked(account, updated)
        }
        return account
    }

    private suspend fun refreshEduVulcanSessionLocked(
        failedCookiesHeader: String? = null,
        allowWebViewFallback: Boolean = true
    ): Result<VulcanAccount> {
        val currentAccount = vulcanAccount.first()
            ?: return Result.failure(EduVulcanSessionExpiredException("Brak skonfigurowanego konta eduVULCAN."))

        val latestCached = vulcanApiClient.latestCookiesFor(currentAccount)
        val effectiveCookies = latestCached.ifBlank { currentAccount.cookiesHeader }
        if (!failedCookiesHeader.isNullOrBlank() && failedCookiesHeader != effectiveCookies &&
            lastVerifiedRefresh == effectiveCookies && currentAccount.cookiesHeader == effectiveCookies
        ) {
            return Result.success(currentAccount)
        }

        lastVerifiedRefresh = null
        // Poziom 1: szybkie odnowienie sesji SSO przez OkHttp (bez uruchamiania ciężkiego WebView)
        val ssoRes = vulcanApiClient.tryRefreshViaSso(currentAccount)
        if (ssoRes.isSuccess) {
            val freshCookies = ssoRes.getOrThrow()
            vulcanApiClient.cacheRefreshIfUnchanged(currentAccount, effectiveCookies, freshCookies)
            val latest = vulcanApiClient.latestCookiesFor(currentAccount)
            if (!EduVulcanSessionCookieStore(latest, syncToWebViewCookieManager = false).hasCookies()) {
                persistCookiesIfUpdatedLocked(currentAccount)
                return failedRefreshLocked(EduVulcanSessionExpiredException("Brak aktywnej sesji eduVULCAN."))
            }
            val updatedAcc = saveCookiesLocked(currentAccount, latest, verifiedRefresh = latest == freshCookies)
            return Result.success(updatedAcc)
        }

        persistCookiesIfUpdatedLocked(currentAccount)
        val ssoErr = ssoRes.exceptionOrNull()
        val needsWebViewOidc = ssoErr?.message == VulcanApiClient.ERR_OIDC_WEBVIEW_NEEDED
        // WebView otwieramy wyłącznie dla formularza OIDC wymagającego JavaScriptu. Błąd sieci,
        // HTTP 403 albo jawne przekierowanie na /logowanie nie uzasadniają uruchamiania WebView w tle.
        if (!allowWebViewFallback || !needsWebViewOidc) {
            // Przejściowa awaria sieci/serwera nie jest wygaśnięciem sesji - zachowaj jej typ,
            // żeby UI nie kazało logować się ponownie bez powodu.
            return failedRefreshLocked(ssoErr ?: IOException("Nie udało się odnowić sesji eduVULCAN."))
        }

        // Poziom 2: WebView SSO na /dostep-do-dziennika/ (tylko gdy przekierowanie OIDC wymaga JS)
        val prefs = store.data.first()
        val savedUser = credential(prefs, Keys.EDU_LOGIN).orEmpty()
        val savedCookies = vulcanApiClient.latestCookiesFor(currentAccount)
        val preferredSymbol = currentAccount.symbol
        val preferredDomain = currentAccount.domain.ifBlank { "eduvulcan.pl" }
        val preferredPupil = currentAccount.pupilName

        val refreshed = eduVulcanAuthenticator.refreshSessionSilently(
            username = savedUser,
            password = "",
            savedCookiesHeader = savedCookies,
            preferredSymbol = preferredSymbol,
            preferredDomain = preferredDomain,
            preferredPupilName = preferredPupil,
            preferredStudentKey = currentAccount.studentKey
        )
        return refreshed.fold(
            onSuccess = { session ->
                val effectiveSession = session.copy(
                    loginUsername = session.loginUsername.ifBlank { savedUser },
                    loginPassword = "",
                    profileUrl = session.profileUrl.ifBlank { currentAccount.profileUrl }
                )
                val newAccount = effectiveSession.toVulcanAccount()
                if (!currentAccount.sameDiaryAs(newAccount)) {
                    return failedRefreshLocked(EduVulcanSessionExpiredException(
                        "Wybierz właściwy profil ucznia w oknie logowania eduVULCAN."
                    ))
                }
                vulcanApiClient.updateCachedCookies(newAccount, newAccount.cookiesHeader)
                saveEduVulcanSessionToPrefs(effectiveSession, newAccount)
                lastVerifiedRefresh = newAccount.cookiesHeader
                Result.success(newAccount)
            },
            onFailure = { err ->
                // Timeout WebView/brak sieci to nie wygaśnięcie sesji - nie każ użytkownikowi
                // logować się ponownie po chwilowej awarii.
                failedRefreshLocked(err)
            }
        )
    }

    private suspend fun failedRefreshLocked(error: Throwable): Result<VulcanAccount> {
        if (error is EduVulcanSessionExpiredException) {
            store.edit { it[Keys.EDU_REAUTH_REQUIRED] = true }
        }
        return Result.failure(error)
    }

    private suspend fun saveEduVulcanSessionToPrefs(session: EduVulcanSession, account: VulcanAccount) {
        lastVerifiedRefresh = null
        val prefsSnapshot = store.data.first()
        val existingSymbol = credential(prefsSnapshot, Keys.VULCAN_SYMBOL).orEmpty()
        val existingKey = credential(prefsSnapshot, Keys.EDU_STUDENT_KEY).orEmpty()
        val sameAccount = existingSymbol.equals(account.symbol, ignoreCase = true) &&
            (existingKey.isBlank() || account.studentKey.isBlank() || existingKey == account.studentKey)
        val existingUser = if (sameAccount) credential(prefsSnapshot, Keys.EDU_LOGIN).orEmpty() else ""
        val existingProfileUrl = if (sameAccount) credential(prefsSnapshot, Keys.EDU_PROFILE_URL).orEmpty() else ""

        val effectiveUser = session.loginUsername.ifBlank { existingUser }
        val effectiveProfileUrl = session.profileUrl.ifBlank { existingProfileUrl }

        store.edit { prefs ->
            prefs[Keys.EDU_STUDENT_KEY] = encrypt(account.studentKey, Keys.EDU_STUDENT_KEY)
            prefs.remove(Keys.VULCAN_TOKEN)
            prefs.remove(Keys.VULCAN_CERT_PEM)
            prefs.remove(Keys.VULCAN_THUMBPRINT)
            prefs.remove(Keys.VULCAN_PRIVATE_KEY_PKCS8)
            prefs[Keys.VULCAN_SYMBOL] = encrypt(account.symbol, Keys.VULCAN_SYMBOL)
            prefs[Keys.VULCAN_PUPIL_ID] = account.pupilId
            prefs[Keys.VULCAN_PUPIL_NAME] = encrypt(account.pupilName, Keys.VULCAN_PUPIL_NAME)
            prefs[Keys.VULCAN_SCHOOL_NAME] = encrypt(account.schoolName, Keys.VULCAN_SCHOOL_NAME)
            prefs[Keys.VULCAN_REST_URL] = encrypt(account.restUrl, Keys.VULCAN_REST_URL)
            prefs[Keys.EDU_DOMAIN] = encrypt(account.domain, Keys.EDU_DOMAIN)
            prefs[Keys.EDU_LOGIN] = encrypt(effectiveUser, Keys.EDU_LOGIN)
            prefs[Keys.EDU_COOKIES] = encrypt(account.cookiesHeader, Keys.EDU_COOKIES)
            if (effectiveProfileUrl.isNotBlank()) {
                prefs[Keys.EDU_PROFILE_URL] = encrypt(effectiveProfileUrl, Keys.EDU_PROFILE_URL)
            } else if (!sameAccount) {
                prefs.remove(Keys.EDU_PROFILE_URL)
            }
            prefs[Keys.VULCAN_IS_EDUVULCAN] = true
            prefs.remove(Keys.EDU_REAUTH_REQUIRED)
            // Nigdy nie przechowujemy hasła użytkownika na dysku.
            prefs.remove(Keys.VULCAN_SAVED_PASSWORD)
            prefs.remove(Keys.LAST_SYNC_ERROR)
        }
        cachedAccountFallback = account.copy(
            loginUsername = effectiveUser,
            profileUrl = effectiveProfileUrl
        )
    }

    override suspend fun registerVulcan(input: VulcanRegistrationInput): Result<VulcanAccount> =
        accountOperations.withLock { runCatchingCancellable { registerVulcanLocked(input).getOrThrow() } }

    private suspend fun registerVulcanLocked(input: VulcanRegistrationInput): Result<VulcanAccount> = withContext(Dispatchers.IO) {
        val result = vulcanApiClient.register(input)
        result.fold(
            onSuccess = { account ->
                lastVerifiedRefresh = null
                clearPrivateSchoolData()
                store.edit { prefs ->
                    prefs.remove(Keys.EDU_STUDENT_KEY)
                    prefs.remove(Keys.EDU_DOMAIN)
                    prefs.remove(Keys.EDU_LOGIN)
                    prefs.remove(Keys.EDU_PROFILE_URL)
                    prefs.remove(Keys.EDU_COOKIES)
                    prefs.remove(Keys.VULCAN_SAVED_PASSWORD)
                    prefs[Keys.VULCAN_TOKEN] = encrypt(account.token, Keys.VULCAN_TOKEN)
                    prefs[Keys.VULCAN_SYMBOL] = encrypt(account.symbol, Keys.VULCAN_SYMBOL)
                    prefs[Keys.VULCAN_PUPIL_ID] = account.pupilId
                    prefs[Keys.VULCAN_PUPIL_NAME] = encrypt(account.pupilName, Keys.VULCAN_PUPIL_NAME)
                    prefs[Keys.VULCAN_SCHOOL_NAME] = encrypt(account.schoolName, Keys.VULCAN_SCHOOL_NAME)
                    prefs[Keys.VULCAN_REST_URL] = encrypt(account.restUrl, Keys.VULCAN_REST_URL)
                    prefs[Keys.VULCAN_CERT_PEM] = encrypt(account.certificatePem, Keys.VULCAN_CERT_PEM)
                    prefs[Keys.VULCAN_THUMBPRINT] = encrypt(account.certificateThumbprint, Keys.VULCAN_THUMBPRINT)
                    prefs[Keys.VULCAN_PRIVATE_KEY_PKCS8] = encrypt(account.privateKeyPkcs8Base64, Keys.VULCAN_PRIVATE_KEY_PKCS8)
                    prefs[Keys.VULCAN_IS_EDUVULCAN] = false
                    prefs.remove(Keys.EDU_REAUTH_REQUIRED)
                    prefs.remove(Keys.LAST_SYNC_ERROR)
                }
                syncLocked()
                Result.success(account)
            },
            onFailure = { error ->
                saveSyncError(error.localizedMessage ?: "Błąd rejestracji konta VULCAN")
                Result.failure(error)
            }
        )
    }

    override suspend fun clearVulcanAccount() = accountOperations.withLock { clearVulcanAccountLocked() }

    private suspend fun clearVulcanAccountLocked() {
        withContext(Dispatchers.IO) {
            // 1. Zatrzymanie aktywnych zadań synchronizacji w tle w WorkManager
            runCatching {
                val wm = androidx.work.WorkManager.getInstance(context)
                wm.cancelUniqueWork(pl.zse.bydgoszcz.elektron.work.SyncScheduler.WORK_MANUAL)
                wm.cancelUniqueWork(pl.zse.bydgoszcz.elektron.work.SyncScheduler.WORK_PUSH_SUBS)
            }

            // 2. Usunięcie zaszyfrowanych poświadczeń i kluczy sesyjnych z DataStore
            store.edit { prefs ->
                prefs.remove(Keys.VULCAN_TOKEN)
                prefs.remove(Keys.VULCAN_SYMBOL)
                prefs.remove(Keys.VULCAN_PUPIL_ID)
                prefs.remove(Keys.VULCAN_PUPIL_NAME)
                prefs.remove(Keys.VULCAN_SCHOOL_NAME)
                prefs.remove(Keys.VULCAN_REST_URL)
                prefs.remove(Keys.VULCAN_CERT_PEM)
                prefs.remove(Keys.VULCAN_THUMBPRINT)
                prefs.remove(Keys.VULCAN_PRIVATE_KEY_PKCS8)
                prefs.remove(Keys.VULCAN_IS_EDUVULCAN)
                prefs.remove(Keys.EDU_REAUTH_REQUIRED)
                prefs.remove(Keys.VULCAN_SAVED_PASSWORD)
                prefs.remove(Keys.EDU_STUDENT_KEY)
                prefs.remove(Keys.EDU_DOMAIN)
                prefs.remove(Keys.EDU_LOGIN)
                prefs.remove(Keys.EDU_COOKIES)
                prefs.remove(Keys.EDU_PROFILE_URL)
                prefs.remove(Keys.LAST_SYNC_ERROR)
            }
            cachedAccountFallback = null
            lastVerifiedRefresh = null

            // 3. Wyczyszczenie danych z bazy Room
            // Logout must remove private events even if the remaining ICS feed is offline.
            clearPrivateSchoolData()
            vulcanApiClient.clearCachedCookies()

            // 4. Wyczyszczenie ciasteczek i pamięci podręcznej WebView na wątku głównym
            withContext(Dispatchers.Main) {
                runCatching {
                    suspendCancellableCoroutine<Unit> { continuation ->
                        CookieManager.getInstance().removeAllCookies {
                            if (continuation.isActive) continuation.resume(Unit)
                        }
                    }
                    CookieManager.getInstance().flush()
                    android.webkit.WebStorage.getInstance().deleteAllData()
                }
            }
            val rawUrl = calendarUrl.first()?.trim()
            if (rawUrl.isNullOrBlank()) {
                schoolEventDao.clear()
            } else {
                syncLocked()
            }
        }
    }

    override val lastSyncEpochSeconds: Flow<Long?> = store.data.map { it[Keys.LAST_SYNC_EPOCH] }.distinctUntilChanged()

    private suspend fun clearPrivateSchoolData() {
        schoolEventDao.clearVulcanEvents()
        attendanceDao.clear()
        gradeDao.clearKeepingManual()
    }

    override val lastSyncError: Flow<String?> = store.data.map { it[Keys.LAST_SYNC_ERROR] }.distinctUntilChanged()

    override fun observeEventsForDate(date: LocalDate): Flow<List<SchoolEvent>> =
        schoolEventDao.observeForDate(date.toEpochDay())
            .map { list -> list.map { it.toDomain() } }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)

    override fun observeEventsForRange(from: LocalDate, to: LocalDate): Flow<List<SchoolEvent>> =
        schoolEventDao.observeForRange(from.toEpochDay(), to.toEpochDay())
            .map { list -> list.map { it.toDomain() } }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)

    override fun observeUpcomingEvents(limit: Int): Flow<List<SchoolEvent>> =
        schoolEventDao.observeUpcoming(pl.zse.bydgoszcz.elektron.domain.util.AppClock.today().toEpochDay(), limit)
            .map { list -> list.map { it.toDomain() } }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)

    override suspend fun <T> withAccountLock(block: suspend () -> T): T =
        accountOperations.withLock { block() }

    override suspend fun sync(): Result<Int> = accountOperations.withLock {
        runCatchingCancellable { syncLocked().getOrThrow() }
    }

    private suspend fun syncLocked(): Result<Int> = withContext(Dispatchers.IO) {
        var activeAccount = vulcanAccount.first()
        val rawUrl = calendarUrl.first()?.trim()

        if (activeAccount == null && rawUrl.isNullOrBlank()) {
            val msg = "Brak skonfigurowanego źródła (zaloguj się do eduVULCAN lub wklej link iCal)"
            return@withContext Result.failure(IllegalStateException(msg))
        }

        val vulcanEvents = mutableListOf<SchoolEvent>()
        val icalEvents = mutableListOf<SchoolEvent>()
        var successAny = false
        // Only a successful events/iCal fetch may replace that source's stored event list.
        var vulcanEventsFetched = false
        var icalEventsFetched = false
        var lastError: Exception? = null
        var eduVulcanError: Exception? = null
        var refreshAttempted = false
        var refreshSucceeded = false

        suspend fun ensureSessionRefreshed(): VulcanAccount? {
            if (refreshAttempted) {
                return if (refreshSucceeded) activeAccount else null
            }
            refreshAttempted = true
            // Cała synchronizacja odbywa się pod blokadą konta, więc nikt nie odnowił
            // sesji równolegle. Zmiana nagłówka mogła pochodzić z samego błędu 401.
            val res = refreshEduVulcanSessionLocked()
            return if (res.isSuccess) {
                val newAcc = res.getOrThrow()
                activeAccount = newAcc
                refreshSucceeded = true
                newAcc
            } else {
                refreshSucceeded = false
                val err = res.exceptionOrNull() as? Exception
                    ?: EduVulcanSessionExpiredException("Sesja eduVULCAN wygasła")
                lastError = err
                eduVulcanError = err
                null
            }
        }

        // 1. Synchronizacja przez eduVULCAN / VULCAN API
        if (activeAccount != null) {
            var vulcanRes = vulcanApiClient.fetchEvents(activeAccount!!)
            activeAccount = persistCookiesIfUpdatedLocked(activeAccount!!)

            // Jeśli sesja eduVULCAN wygasła, odświeżamy sesję w tle (OkHttp SSO / zapisane ciasteczka)
            if (vulcanRes.isFailure && vulcanRes.exceptionOrNull() is EduVulcanSessionExpiredException) {
                ensureSessionRefreshed()?.let {
                    vulcanRes = vulcanApiClient.fetchEvents(it)
                    activeAccount = persistCookiesIfUpdatedLocked(it)
                }
            }

            vulcanRes.fold(
                onSuccess = { events ->
                    vulcanEvents.addAll(events)
                    successAny = true
                    vulcanEventsFetched = true
                },
                onFailure = { err ->
                    val ex = err as? Exception ?: IOException(err.message)
                    // Nie zastępuj błędu odnowienia (np. 503) pierwotnym błędem 401.
                    if (lastError == null) lastError = ex
                    if (eduVulcanError == null) eduVulcanError = ex
                }
            )

            // Równolegle pobieramy statystyki frekwencji oraz oceny z eduVULCAN
            if (activeAccount!!.isEduVulcan && (!refreshAttempted || refreshSucceeded)) {
                var attRes = vulcanApiClient.fetchEduVulcanAttendance(activeAccount!!)
                activeAccount = persistCookiesIfUpdatedLocked(activeAccount!!)
                if (attRes.isFailure && attRes.exceptionOrNull() is EduVulcanSessionExpiredException) {
                    ensureSessionRefreshed()?.let {
                        attRes = vulcanApiClient.fetchEduVulcanAttendance(it)
                        activeAccount = persistCookiesIfUpdatedLocked(it)
                    }
                }
                attRes.fold(
                    onSuccess = { stats ->
                        successAny = true
                        if (stats.isNotEmpty()) {
                            attendanceDao.syncStats(stats.map { it.toAttendanceEntity() })
                        }
                    },
                    onFailure = { err ->
                        // Część przedmiotów pobrana: aktualizujemy je, pozostałe zostają z poprzedniej synchronizacji.
                        if (err is PartialAttendanceException && err.partial.isNotEmpty()) {
                            successAny = true
                            attendanceDao.upsertAll(err.partial.map { it.toAttendanceEntity() })
                        }
                        val ex = err as? Exception ?: IOException(err.message)
                        if (lastError == null) lastError = ex
                        if (eduVulcanError == null) eduVulcanError = ex
                    }
                )

                if (!refreshAttempted || refreshSucceeded) {
                    var gradesRes = vulcanApiClient.fetchEduVulcanGrades(activeAccount!!)
                    activeAccount = persistCookiesIfUpdatedLocked(activeAccount!!)
                    if (gradesRes.isFailure && gradesRes.exceptionOrNull() is EduVulcanSessionExpiredException) {
                        ensureSessionRefreshed()?.let {
                            gradesRes = vulcanApiClient.fetchEduVulcanGrades(it)
                            activeAccount = persistCookiesIfUpdatedLocked(it)
                        }
                    }
                    gradesRes.fold(
                        onSuccess = { remoteGrades ->
                            successAny = true
                            if (remoteGrades.isNotEmpty()) {
                                val existingIds = gradeDao.replaceRemoteKeepingManual(remoteGrades.map { it.toEntity() })

                                // Smart Diff: emituj powiadomienie tylko gdy baza nie była pusta (unikamy spamu przy 1. logowaniu)
                                if (existingIds.isNotEmpty()) {
                                    val newlyAdded = remoteGrades.filter { it.id !in existingIds && it.value.isNotBlank() }
                                    if (newlyAdded.isNotEmpty()) {
                                        if (newlyAdded.size == 1) {
                                            val g = newlyAdded.first()
                                            val desc = listOfNotNull(g.category, g.description).filter { it.isNotBlank() }.joinToString(": ")
                                            val body = if (desc.isNotBlank()) "Ocena ${g.value} ($desc)" else "Ocena ${g.value}"
                                            notificationSink.postGeneric(
                                                title = "Nowa ocena: ${g.subject}",
                                                body = body,
                                                deepLink = "grades"
                                            )
                                        } else {
                                            val subjects = newlyAdded.map { it.subject }.distinct().joinToString(", ")
                                            notificationSink.postGeneric(
                                                title = "Nowe oceny w eduVULCAN (${newlyAdded.size})",
                                                body = "Wpisano nowe oceny z przedmiotów: $subjects",
                                                deepLink = "grades"
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        onFailure = { err ->
                            val ex = err as? Exception ?: IOException(err.message)
                            if (lastError == null) {
                                lastError = ex
                            }
                            if (eduVulcanError == null) {
                                eduVulcanError = ex
                            }
                        }
                    )
                }
            }
        }

        // /Context może zadziałać, a właściwy dziennik nadal żądać logowania.
        // Oceniaj to przed iCal, którego sukces nie potwierdza sesji ucznia.
        if (refreshSucceeded && !successAny && eduVulcanError is EduVulcanSessionExpiredException) {
            lastVerifiedRefresh = null
            store.edit { it[Keys.EDU_REAUTH_REQUIRED] = true }
        }

        // 2. Synchronizacja przez iCal URL (jeśli podano)
        if (!rawUrl.isNullOrBlank()) {
            val icalRes = fetchIcalEvents(rawUrl)
            icalRes.fold(
                onSuccess = { events ->
                    icalEvents.addAll(events)
                    successAny = true
                    icalEventsFetched = true
                },
                onFailure = { err ->
                    if (lastError == null) lastError = err as? Exception ?: IOException(err.message)
                }
            )
        }

        if (successAny) {
            val eventsFetched = vulcanEventsFetched || icalEventsFetched
            var written = vulcanEvents.size + icalEvents.size
            // Partial success must not hide that exams/school events/grades/attendance stayed stale.
            val partialError = when {
                !eventsFetched && lastError != null -> "Nie udało się odświeżyć sprawdzianów z eduVULCAN."
                eduVulcanError != null && eduVulcanError !is EduVulcanSessionExpiredException ->
                    "Częściowa synchronizacja z eduVULCAN: nie wszystkie dane udało się pobrać."
                else -> null
            }
            // Aktualizujemy wyłącznie źródło, które pobrało się poprawnie, by błąd jednego nie kasował drugiego.
            if (vulcanEventsFetched) {
                val entities = vulcanEvents.map { it.toEntity() }.distinctBy { it.id }
                schoolEventDao.replaceVulcanEvents(entities)
            }
            if (icalEventsFetched) {
                val entities = icalEvents.map { it.toEntity() }.distinctBy { it.id }
                schoolEventDao.replaceIcalEvents(entities)
            }

            store.edit { prefs ->
                prefs[Keys.LAST_SYNC_EPOCH] = Instant.now().epochSecond
                if (vulcanEventsFetched && eduVulcanError == null) {
                    prefs.remove(Keys.EDU_REAUTH_REQUIRED)
                }
                if (eduVulcanError is EduVulcanSessionExpiredException) {
                    prefs[Keys.LAST_SYNC_ERROR] = eduVulcanError!!.localizedMessage
                        ?: "Sesja eduVULCAN wygasła – zaloguj się ponownie."
                } else if (partialError != null) {
                    prefs[Keys.LAST_SYNC_ERROR] = partialError
                } else {
                    prefs.remove(Keys.LAST_SYNC_ERROR)
                }
            }
            Result.success(written)
        } else {
            val errorMsg = lastError?.localizedMessage ?: "Nie udało się zsynchronizować danych z eduVULCAN"
            saveSyncError(errorMsg)
            Result.failure(lastError ?: IOException(errorMsg))
        }
    }

    private fun parseSafeIcalUrl(rawUrl: String): HttpUrl? {
        val normalized = when {
            rawUrl.startsWith("webcal://", ignoreCase = true) -> "https://" + rawUrl.substring(9)
            rawUrl.startsWith("http://", ignoreCase = true) -> "https://" + rawUrl.substring(7)
            rawUrl.startsWith("https://", ignoreCase = true) -> rawUrl
            else -> "https://$rawUrl"
        }
        val parsed = normalized.toHttpUrlOrNull() ?: return null
        if (parsed.scheme != "https" || parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return null
        val host = parsed.host.lowercase()
        if (host == "localhost" || host.endsWith(".local") || host.endsWith(".internal") || host.endsWith(".localhost")) {
            return null
        }
        return parsed
    }

    private fun isPublicRemoteHost(host: String): Boolean = runCatching {
        val addrs = InetAddress.getAllByName(host)
        addrs.isNotEmpty() && addrs.none { addr ->
            addr.isAnyLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress ||
                addr.isSiteLocalAddress || addr.isMulticastAddress ||
                // Prywatne adresy IPv6 (fc00::/7) - isSiteLocalAddress zna tylko wycofane fec0::/10.
                (addr is java.net.Inet6Address && (addr.address[0].toInt() and 0xfe) == 0xfc)
        }
    }.getOrDefault(false)

    private suspend fun fetchIcalEvents(rawUrl: String): Result<List<SchoolEvent>> = withContext(Dispatchers.IO) {
        var currentUrl = parseSafeIcalUrl(rawUrl)
            ?: return@withContext Result.failure(IOException("Nieprawidłowy adres kalendarza iCal."))

        try {
            val maxRedirects = 4
            val maxBytes = 4L * 1024 * 1024
            var body = ""
            for (step in 0..maxRedirects) {
                if (!isPublicRemoteHost(currentUrl.host)) {
                    return@withContext Result.failure(IOException("Adres kalendarza wskazuje na niedozwoloną sieć lokalną."))
                }
                val request = Request.Builder()
                    .url(currentUrl)
                    .header("User-Agent", "Elektron-Vulcan-CalendarSync")
                    .header("Accept", "text/calendar, text/plain, */*")
                    .build()

                var redirectTarget: HttpUrl? = null
                calendarHttp.newCall(request).execute().use { response ->
                    if (response.code in listOf(301, 302, 303, 307, 308)) {
                        val location = response.header("Location")
                        val resolved = location?.let { currentUrl.resolve(it) }
                        if (resolved == null || parseSafeIcalUrl(resolved.toString()) == null) {
                            return@withContext Result.failure(IOException("Niedozwolone przekierowanie kalendarza iCal."))
                        }
                        redirectTarget = resolved
                        return@use
                    }
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(IOException("Błąd iCal: HTTP ${response.code}"))
                    }
                    val respBody = response.body ?: return@withContext Result.failure(IOException("Pobrany plik iCal jest pusty"))
                    val declaredLen = respBody.contentLength()
                    if (declaredLen > maxBytes) {
                        return@withContext Result.failure(IOException("Plik kalendarza iCal przekracza dozwolony rozmiar."))
                    }
                    val source = respBody.source()
                    val buffer = okio.Buffer()
                    var total = 0L
                    while (true) {
                        val read = source.read(buffer, 8192L)
                        if (read == -1L) break
                        total += read
                        if (total > maxBytes) {
                            return@withContext Result.failure(IOException("Plik kalendarza iCal przekracza dozwolony rozmiar."))
                        }
                    }
                    body = buffer.readUtf8()
                }
                if (redirectTarget != null) {
                    if (step == maxRedirects) {
                        return@withContext Result.failure(IOException("Zbyt wiele przekierowań kalendarza iCal."))
                    }
                    currentUrl = redirectTarget!!
                    continue
                }
                break
            }
            if (body.isBlank()) {
                return@withContext Result.failure(IOException("Pobrany plik iCal jest pusty"))
            }
            Result.success(IcalParser.parse(body))
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Result.failure(IOException("Nie udało się pobrać kalendarza iCal (${e::class.simpleName})."))
        }
    }

    override suspend fun clear() = accountOperations.withLock { clearLocked() }

    private suspend fun clearLocked() {
        withContext(Dispatchers.IO) {
            store.edit { prefs ->
                prefs.remove(Keys.CALENDAR_URL)
                prefs.remove(Keys.LAST_SYNC_EPOCH)
                prefs.remove(Keys.LAST_SYNC_ERROR)
            }
            clearVulcanAccountLocked()
            schoolEventDao.clear()
        }
    }

    private suspend fun saveSyncError(message: String) {
        store.edit { prefs ->
            prefs[Keys.LAST_SYNC_ERROR] = message
        }
    }

    private fun SchoolEventEntity.toDomain(): SchoolEvent = SchoolEvent(
        id = id,
        title = title,
        description = description,
        type = runCatching { SchoolEventType.valueOf(eventType) }.getOrDefault(SchoolEventType.OTHER),
        subject = subject,
        date = LocalDate.ofEpochDay(dateEpochDay),
        timeFrom = timeFrom?.let { LocalTime.parse(it) },
        timeTo = timeTo?.let { LocalTime.parse(it) },
        location = location,
        rawSummary = rawSummary
    )

    private fun SchoolEvent.toEntity(): SchoolEventEntity = SchoolEventEntity(
        id = id,
        title = title,
        description = description,
        eventType = type.name,
        subject = subject,
        dateEpochDay = date.toEpochDay(),
        timeFrom = timeFrom?.toString(),
        timeTo = timeTo?.toString(),
        location = location,
        rawSummary = rawSummary
    )

    private fun SubjectAttendance.toAttendanceEntity(): AttendanceEntity = AttendanceEntity(
        subject = subject,
        presentHours = presentHours,
        absentHours = absentHours,
        excusedHours = excusedHours,
        lateHours = lateHours,
        schoolObligationHours = schoolObligationHours,
        lastUpdatedEpochSeconds = lastUpdatedEpochSeconds
    )
}
