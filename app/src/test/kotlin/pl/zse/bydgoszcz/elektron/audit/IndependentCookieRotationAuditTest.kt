package pl.zse.bydgoszcz.elektron.audit

import android.webkit.CookieManager
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.EduVulcanSessionCookieStore
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.EduVulcanWebAuthenticator

/**
 * Niezależny audyt: czy klient przyjmuje nowe ciasteczko sesji wysłane przez serwer,
 * gdy zapisana kopia ma węższy/rozszerzony zakres hosta lub ścieżki.
 *
 * WebView w wersji 2.3.1 zapisywał ciasteczka odczytane pod https://uczen.<domena>/<symbol>/...
 * jako host-only ze ścieżką odczytu /<symbol>, niezależnie od atrybutu Path.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class IndependentCookieRotationAuditTest {

    private val diaryUrl = "https://uczen.eduvulcan.pl/bydgoszcz/api/Context".toHttpUrl()
    private val listUrl = "https://uczen.eduvulcan.pl/bydgoszcz/api/SprawdzianyZadaniaDomowe".toHttpUrl()
    private val persisted = "@scope=uczen.eduvulcan.pl|/bydgoszcz|1; EfebSso=stale_token"

    @Test
    fun `root-path rotation must replace persisted symbol-path cookie`() {
        val store = EduVulcanSessionCookieStore(persisted, syncToWebViewCookieManager = false)

        store.absorbSetCookies(
            listOf("EfebSso=fresh_token; Path=/; HttpOnly; Secure"),
            diaryUrl.toString()
        )

        assertEquals("EfebSso=fresh_token", store.headerFor(diaryUrl))
        assertFalse(store.serialize().contains("stale_token"))

        val restored = EduVulcanSessionCookieStore(store.serialize(), syncToWebViewCookieManager = false)
        restored.absorbSetCookies(listOf("EfebSso=; Max-Age=0; Path=/"), diaryUrl.toString())
        assertEquals("", restored.headerFor(diaryUrl))
    }

    @Test
    fun `domain-scoped rotation must replace persisted host-only cookie`() {
        val store = EduVulcanSessionCookieStore(persisted, syncToWebViewCookieManager = false)

        store.absorbSetCookies(
            listOf("EfebSso=fresh_token; Domain=.eduvulcan.pl; Path=/; HttpOnly; Secure"),
            diaryUrl.toString()
        )

        assertEquals("EfebSso=fresh_token", store.headerFor(diaryUrl))
        assertFalse(store.serialize().contains("stale_token"))
    }

    @Test
    fun `server deletion with root path must remove persisted symbol-path cookie`() {
        val store = EduVulcanSessionCookieStore(persisted, syncToWebViewCookieManager = false)
        val restored = EduVulcanSessionCookieStore(store.serialize(), syncToWebViewCookieManager = false)
        assertEquals("EfebSso=stale_token", restored.headerFor(diaryUrl))

        restored.absorbSetCookies(
            listOf("EfebSso=; Max-Age=0; Path=/; HttpOnly; Secure"),
            diaryUrl.toString()
        )

        assertTrue(restored.changed)
        assertEquals("", restored.headerFor(diaryUrl))
        val reloaded = EduVulcanSessionCookieStore(restored.serialize(), syncToWebViewCookieManager = false)
        assertFalse(reloaded.hasCookies())
    }

    @Test
    fun `legacy root deletion keeps cookies on other paths and hosts`() {
        val raw = listOf(
            persisted,
            "@scope=uczen.eduvulcan.pl|/bydgoszcz/api|1||2; EfebSso=api",
            "@scope=uczen.eduvulcan.pl|/bydgoszcz2|1; EfebSso=sibling",
            "@scope=uczen.vulcan.net.pl|/bydgoszcz|1; EfebSso=other_diary",
            "@scope=eduvulcan.pl|/|0||0; EfebSso=shared",
            "@scope=eduvulcan.pl|/|1; EfebSso=portal"
        ).joinToString("\n")
        val store = EduVulcanSessionCookieStore(raw, syncToWebViewCookieManager = false)

        store.absorbSetCookies(listOf("EfebSso=; Max-Age=0; Path=/"), diaryUrl.toString())

        val restored = EduVulcanSessionCookieStore(store.serialize(), syncToWebViewCookieManager = false)
        assertEquals("EfebSso=shared", restored.headerFor(diaryUrl.resolve("/bydgoszcz/App")!!))
        assertEquals("EfebSso=api", restored.headerFor(diaryUrl))
        assertEquals("EfebSso=sibling", restored.headerFor(diaryUrl.resolve("/bydgoszcz2/api/Context")!!))
        assertEquals(
            "EfebSso=other_diary",
            restored.headerFor("https://uczen.vulcan.net.pl/bydgoszcz/api/Context".toHttpUrl())
        )
        assertEquals("EfebSso=portal", restored.headerFor("https://eduvulcan.pl/".toHttpUrl()))
    }

    @Test
    fun `Set-Cookie confirms the symbol path even if the value is unchanged`() {
        val store = EduVulcanSessionCookieStore(persisted, syncToWebViewCookieManager = false)
        store.absorbSetCookies(listOf("EfebSso=stale_token; Path=/bydgoszcz"), diaryUrl.toString())

        val restored = EduVulcanSessionCookieStore(store.serialize(), syncToWebViewCookieManager = false)
        restored.absorbSetCookies(listOf("EfebSso=; Max-Age=0; Path=/"), diaryUrl.toString())

        assertEquals("EfebSso=stale_token", restored.headerFor(diaryUrl))
    }

    @Test
    fun `cookie without Path attribute defaults to request directory and must update`() {
        val store = EduVulcanSessionCookieStore(persisted, syncToWebViewCookieManager = false)

        // Bez Path obowiązuje ścieżka katalogu żądania, czyli /bydgoszcz/api.
        store.absorbSetCookies(
            listOf("EfebSso=fresh_token; HttpOnly; Secure"),
            diaryUrl.toString()
        )

        assertEquals("EfebSso=fresh_token", store.headerFor(diaryUrl))
    }

    @Test
    fun `session persistence keeps the root path and honors server deletion`() {
        val cm = CookieManager.getInstance()
        cm.setCookie(diaryUrl.toString(), "EfebSso=stale_token; Path=/; Secure")

        val persistedHeader = EduVulcanWebAuthenticator.collectStructuredCookies("eduvulcan.pl", "bydgoszcz")
        val diaryScopes = EduVulcanSessionCookieStore.parseScopedPairs(persistedHeader)
            .filter { it.domain == diaryUrl.host && it.pair == "EfebSso=stale_token" }

        assertEquals(listOf("/"), diaryScopes.map { it.path })
        val store = EduVulcanSessionCookieStore(persistedHeader, syncToWebViewCookieManager = false)
        assertEquals("EfebSso=stale_token", store.headerFor(diaryUrl))
        store.absorbSetCookies(listOf("EfebSso=; Max-Age=0; Path=/"), diaryUrl.toString())

        val restored = EduVulcanSessionCookieStore(store.serialize(), syncToWebViewCookieManager = false)
        assertEquals("", restored.headerFor(diaryUrl))
    }

    @Test
    fun `current WebView snapshot keeps a cookie only visible under the symbol`() {
        val symbolUrl = diaryUrl.resolve("/bydgoszcz")!!
        val saved = EduVulcanWebAuthenticator.snapshotCookies("eduvulcan.pl", "bydgoszcz") { url ->
            if (url == symbolUrl.toString() || url == diaryUrl.toString()) "EfebSso=diary" else ""
        }
        val restored = EduVulcanSessionCookieStore(saved, syncToWebViewCookieManager = false)

        restored.absorbSetCookies(listOf("EfebSso=; Max-Age=0; Path=/"), diaryUrl.toString())

        assertEquals("EfebSso=diary", restored.headerFor(diaryUrl))
    }

    @Test
    fun `cookie for sibling path must not leak`() {
        val store = EduVulcanSessionCookieStore(persisted, syncToWebViewCookieManager = false)
        assertTrue(store.headerFor(listUrl).contains("EfebSso=stale_token"))
        assertFalse(store.headerFor("https://uczen.eduvulcan.pl/bydgoszcz2/api/Context".toHttpUrl()).contains("EfebSso"))
    }

    @Test
    fun `newest value wins across root and diary scopes, also after serialize round-trip`() {
        val initial = "@scope=eduvulcan.pl|/|0||1; EfebSso=root\n" +
            "@scope=uczen.eduvulcan.pl|/bydgoszcz|1||2; EfebSso=diary"
        val store = EduVulcanSessionCookieStore(initial, syncToWebViewCookieManager = false)
        assertEquals("EfebSso=diary", store.headerFor(diaryUrl))

        store.absorbSetCookies(
            listOf("EfebSso=rotated; Domain=.eduvulcan.pl; Path=/; Secure"),
            diaryUrl.toString()
        )
        assertEquals("EfebSso=rotated", store.headerFor(diaryUrl))

        val reloaded = EduVulcanSessionCookieStore(store.serialize(), syncToWebViewCookieManager = false)
        assertEquals("EfebSso=rotated", reloaded.headerFor(diaryUrl))
    }
}
