package pl.zse.bydgoszcz.elektron.data.remote.vulcan

import org.junit.Assert.*
import org.junit.Test
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import pl.zse.bydgoszcz.elektron.domain.model.VulcanAccount

class EduVulcanWebSecurityTest {
    @Test fun contextMustComeFromTheClaimedDiaryOrigin() {
        assertTrue(EduVulcanWebSecurity.isTrustedContext("https://uczen.eduvulcan.pl", "eduvulcan.pl", "bydgoszcz"))
        listOf("https://eduvulcan.pl", "https://other.eduvulcan.pl", "https://uczen.vulcan.net.pl",
            "http://uczen.eduvulcan.pl", "https://uczen.eduvulcan.pl:8443"
        ).forEach { assertFalse(it, EduVulcanWebSecurity.isTrustedContext(it, "eduvulcan.pl", "bydgoszcz")) }
        listOf("eduvulcan.pl/path", "eduvulcan.pl?query", "eduvulcan.pl#fragment", "eduvulcan.pl@evil.test")
            .forEach { assertFalse(it, EduVulcanWebSecurity.isTrustedDiaryDomain(it)) }
        assertFalse(EduVulcanWebSecurity.isTrustedContext("https://uczen.eduvulcan.pl", "eduvulcan.pl", "../other"))
    }

    @Test fun legacyApiRejectsUntrustedDestinationsBeforeSigningOrNetwork() {
        val api = VulcanApiClient(OkHttpClient())
        listOf("https://evil.test", "http://api.vulcan.net.pl", "https://user@api.vulcan.net.pl",
            "https://api.vulcan.net.pl:8443", "https://api.vulcan.net.pl/?x=y", "https://api.vulcan.net.pl/#x"
        ).forEach { url ->
            assertFalse(url, EduVulcanWebSecurity.isTrustedApiBase(url))
            val account = VulcanAccount(symbol = "test", pupilId = 1, pupilName = "", schoolName = "",
                restUrl = url, isEduVulcan = false)
            assertEquals("Nieprawidłowy adres API VULCAN.", api.fetchEvents(account).exceptionOrNull()?.message)
        }
        assertTrue(EduVulcanWebSecurity.isTrustedApiBase("https://uonetplus-uczen.vulcan.net.pl/bydgoszcz/"))
    }

    @Test fun onlyHttpsVulcanHostsWithoutUserInfoAreTrusted() {
        listOf("https://eduvulcan.pl/logowanie", "https://uczen.eduvulcan.pl/bydgoszcz/App",
            "https://uonetplus.vulcan.net.pl/").forEach { assertTrue(it, EduVulcanWebSecurity.isTrustedUrl(it)) }
        listOf(null, "http://eduvulcan.pl", "https://eduvulcan.pl.evil.test", "https://eviled uvulcan.pl",
            "https://eduvulcan.pl@evil.test", "https://evil@eduvulcan.pl", "https://eduvulcan.pl:8443",
            "javascript:alert(1)", "file:///test").forEach { assertFalse(it, EduVulcanWebSecurity.isTrustedUrl(it)) }
    }

    @Test fun invalidAccountIsRejectedBeforeNetworkOrCookieAccess() {
        val api = VulcanApiClient(OkHttpClient())
        val account = VulcanAccount(symbol = "bydgoszcz", pupilId = 1, pupilName = "", schoolName = "",
            restUrl = "", domain = "evil.test", cookiesHeader = "sensitive-cookie")
        assertTrue(api.fetchEduVulcanEvents(account).isFailure)
        assertTrue(api.fetchEduVulcanAttendance(account).isFailure)
        assertTrue(api.fetchEduVulcanGrades(account).isFailure)
        assertTrue(api.fetchEduVulcanEvents(account.copy(domain = "eduvulcan.pl", symbol = "../../evil")).isFailure)
        assertFalse(account.toString().contains("sensitive-cookie"))
    }

    @Test fun scopedCookieStoreIsolatesRootAndDiaryHostsAcrossSerialization() {
        val store = EduVulcanSessionCookieStore("", syncToWebViewCookieManager = false)
        store.absorbSetCookies(
            listOf("ASP.NET_SessionId=root_sso; Path=/; HttpOnly; Secure"),
            "https://eduvulcan.pl/dostep-do-dziennika/"
        )
        store.absorbSetCookies(
            listOf("ASP.NET_SessionId=uczen_diary; Path=/bydgoszcz; Secure"),
            "https://uczen.eduvulcan.pl/bydgoszcz/api/Context"
        )

        val serialized = store.serialize()
        val restored = EduVulcanSessionCookieStore(serialized, syncToWebViewCookieManager = false)

        val rootHeader = restored.headerFor("https://eduvulcan.pl/dostep-do-dziennika/".toHttpUrl())
        val uczenHeader = restored.headerFor("https://uczen.eduvulcan.pl/bydgoszcz/api/Oceny".toHttpUrl())

        assertTrue(rootHeader.contains("ASP.NET_SessionId=root_sso"))
        assertFalse(rootHeader.contains("uczen_diary"))
        assertTrue(uczenHeader.contains("ASP.NET_SessionId=uczen_diary"))
        assertFalse(uczenHeader.contains("root_sso"))
    }
}
