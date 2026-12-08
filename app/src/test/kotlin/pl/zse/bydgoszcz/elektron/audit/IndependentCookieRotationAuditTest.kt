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
 * Wzorzec zapisu pochodzi z EduVulcanWebAuthenticator.collectStructuredCookies():
 * ciasteczka zbierane z https://uczen.<domena>/<symbol>/... są zapisywane jako host-only
 * z path="/<symbol>". To nie jest oryginalny atrybut Path ciasteczka, tylko ścieżka URL,
 * z którego je odczytano.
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
    }

    @Test
    fun `domain-scoped rotation must replace persisted host-only cookie`() {
        val store = EduVulcanSessionCookieStore(persisted, syncToWebViewCookieManager = false)

        store.absorbSetCookies(
            listOf("EfebSso=fresh_token; Domain=.eduvulcan.pl; Path=/; HttpOnly; Secure"),
            diaryUrl.toString()
        )

        assertEquals("EfebSso=fresh_token", store.headerFor(diaryUrl))
    }

    @Test
    fun `server deletion with root path must remove persisted symbol-path cookie`() {
        val store = EduVulcanSessionCookieStore(persisted, syncToWebViewCookieManager = false)

        store.absorbSetCookies(
            listOf("EfebSso=; Max-Age=0; Path=/; HttpOnly; Secure"),
            diaryUrl.toString()
        )

        assertFalse(
            "Po usunięciu przez serwer klient nadal wysyła stary token: " + store.headerFor(diaryUrl),
            store.headerFor(diaryUrl).contains("EfebSso=stale_token")
        )
    }

    @Test
    fun `cookie without Path attribute defaults to request directory and must update`() {
        val store = EduVulcanSessionCookieStore(persisted, syncToWebViewCookieManager = false)

        // Bez Path: RFC 6265 daje domyślną ścieżkę katalogu żądania, czyli /bydgoszcz.
        store.absorbSetCookies(
            listOf("EfebSso=fresh_token; HttpOnly; Secure"),
            diaryUrl.toString()
        )

        assertEquals("EfebSso=fresh_token", store.headerFor(diaryUrl))
    }

    @Test
    fun `session persistence rewrites root-path cookie to symbol path`() {
        val cm = CookieManager.getInstance()
        cm.setCookie("https://uczen.eduvulcan.pl/bydgoszcz/api/Context", "EfebSso=stale_token; Path=/; Secure")

        val persistedHeader = EduVulcanWebAuthenticator.collectStructuredCookies("eduvulcan.pl", "bydgoszcz")

        assertTrue(
            "Rzeczywisty zapis sesji: $persistedHeader",
            persistedHeader.contains("@scope=uczen.eduvulcan.pl|/bydgoszcz|1; EfebSso=stale_token")
        )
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
