package pl.zse.bydgoszcz.elektron.data.remote.vulcan

import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.domain.model.VulcanAccount

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EduVulcanSsoRefreshTest {

    @Test
    fun tryRefreshViaSsoFollowsProfileTileAndRefreshesContextWithoutWebView() {
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val url = req.url.toString()
                val htmlType = "text/html; charset=utf-8".toMediaType()
                val jsonType = "application/json; charset=utf-8".toMediaType()
                when {
                    url.startsWith("https://eduvulcan.pl/dostep-do-dziennika") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body("""<html><body><a class="panel-access__profile" href="https://uczen.eduvulcan.pl/bydgoszcz/App">Jan Kowalski</a></body></html>""".toResponseBody(htmlType))
                        .build()
                    url.startsWith("https://uczen.eduvulcan.pl/bydgoszcz/App") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .addHeader("Set-Cookie", "EfebSso=sso_reentered_v2; Path=/; Secure")
                        .body("<html>App</html>".toResponseBody(htmlType))
                        .build()
                    url.startsWith("https://uczen.eduvulcan.pl/bydgoszcz/api/Context") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body("""{"uczniowie":[{"key":"k1","idDziennik":42,"uczen":"Jan Kowalski"}]}""".toResponseBody(jsonType))
                        .build()
                    else -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(404).message("Not Found")
                        .body("".toResponseBody(jsonType))
                        .build()
                }
            })
            .build()

        val api = VulcanApiClient(client)
        val account = VulcanAccount(
            pupilId = 42,
            symbol = "bydgoszcz",
            domain = "eduvulcan.pl",
            studentKey = "k1",
            pupilName = "Jan Kowalski",
            schoolName = "ZSE",
            restUrl = "https://uczen.eduvulcan.pl/bydgoszcz",
            isEduVulcan = true,
            cookiesHeader = "ASP.NET_SessionId=sso_alive"
        )

        val res = api.tryRefreshViaSso(account)
        assertTrue(res.exceptionOrNull()?.stackTraceToString() ?: "failed", res.isSuccess)
        assertTrue(res.getOrThrow().contains("EfebSso=sso_reentered_v2"))
    }

    @Test
    fun tryRefreshViaSsoStopsImmediatelyOnLoginRedirectAndGradesHtmlTriggersExpiredPreservingRotatedCookies() {
        val loginRedirectClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(302).message("Found")
                    .addHeader("Location", "https://eduvulcan.pl/logowanie?ReturnUrl=%2Fdostep-do-dziennika%2F")
                    .body("".toResponseBody("text/html".toMediaType()))
                    .build()
            })
            .build()
        val account = VulcanAccount(
            pupilId = 42,
            symbol = "bydgoszcz",
            domain = "eduvulcan.pl",
            studentKey = "k1",
            pupilName = "Jan Kowalski",
            schoolName = "ZSE",
            restUrl = "https://uczen.eduvulcan.pl/bydgoszcz",
            isEduVulcan = true,
            cookiesHeader = "EfebSso=old"
        )
        val ssoFail = VulcanApiClient(loginRedirectClient).tryRefreshViaSso(account)
        assertTrue(ssoFail.exceptionOrNull() is EduVulcanSessionExpiredException)

        var periodsRequested = false
        val htmlFailClient = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val jsonType = "application/json; charset=utf-8".toMediaType()
                val htmlType = "text/html".toMediaType()
                when {
                    path.endsWith("/api/Context") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .addHeader("Set-Cookie", "EfebSso=rotated_before_html_fail; Path=/; Secure")
                        .body("""{"uczniowie":[{"key":"k1","idDziennik":42}]}""".toResponseBody(jsonType))
                        .build()
                    path.endsWith("/api/OkresyKlasyfikacyjne") -> {
                        periodsRequested = true
                        Response.Builder()
                            .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                            .body("<html><body>Sesja wygasła</body></html>".toResponseBody(htmlType))
                            .build()
                    }
                    else -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(404).message("Not Found")
                        .body("".toResponseBody(jsonType))
                        .build()
                }
            })
            .build()
        val api2 = VulcanApiClient(htmlFailClient)
        val gradesRes = api2.fetchEduVulcanGrades(account)
        assertTrue("Expected /api/OkresyKlasyfikacyjne to be hit", periodsRequested)
        assertTrue(gradesRes.exceptionOrNull() is EduVulcanSessionExpiredException)
        assertTrue(api2.latestCookiesFor(account).contains("EfebSso=rotated_before_html_fail"))
    }

    @Test
    fun coldRestartRestoresScopedCookiesAndRecoversExpiredDiaryViaSso() {
        val htmlType = "text/html; charset=utf-8".toMediaType()
        val jsonType = "application/json; charset=utf-8".toMediaType()
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val url = req.url.toString()
                val cookie = req.header("Cookie").orEmpty()
                when {
                    url.startsWith("https://eduvulcan.pl/dostep-do-dziennika") -> {
                        if (!cookie.contains("EfebSso=root_sso_after_kill") || cookie.contains("stale_uczen_after_kill")) {
                            Response.Builder()
                                .request(req).protocol(Protocol.HTTP_1_1).code(302).message("Found")
                                .addHeader("Location", "https://eduvulcan.pl/logowanie")
                                .body("".toResponseBody(htmlType))
                                .build()
                        } else {
                            Response.Builder()
                                .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                                .body("""<a href="https://uczen.eduvulcan.pl/bydgoszcz/App">Jan Kowalski</a>""".toResponseBody(htmlType))
                                .build()
                        }
                    }
                    url.startsWith("https://uczen.eduvulcan.pl/bydgoszcz/App") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .addHeader("Set-Cookie", "EfebSso=fresh_uczen_relogged; Path=/bydgoszcz; Secure")
                        .body("<html>App</html>".toResponseBody(htmlType))
                        .build()
                    url.startsWith("https://uczen.eduvulcan.pl/bydgoszcz/api/Context") -> {
                        if (cookie.contains("EfebSso=fresh_uczen_relogged")) {
                            Response.Builder()
                                .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                                .body("""{"uczniowie":[{"key":"k1","idDziennik":42,"uczen":"Jan Kowalski"}]}""".toResponseBody(jsonType))
                                .build()
                        } else {
                            Response.Builder()
                                .request(req).protocol(Protocol.HTTP_1_1).code(401).message("Unauthorized")
                                .body("".toResponseBody(jsonType))
                                .build()
                        }
                    }
                    url.startsWith("https://uczen.eduvulcan.pl/bydgoszcz/api/SprawdzianyZadaniaDomowe") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body("""[]""".toResponseBody(jsonType))
                        .build()
                    else -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(404).message("Not Found")
                        .body("".toResponseBody(jsonType))
                        .build()
                }
            })
            .build()

        // Symulacja nowego procesu po zamknięciu aplikacji (pusta pamięć RAM VulcanApiClient)
        val coldApi = VulcanApiClient(client)
        val savedAccount = VulcanAccount(
            pupilId = 42,
            symbol = "bydgoszcz",
            domain = "eduvulcan.pl",
            studentKey = "k1",
            pupilName = "Jan Kowalski",
            schoolName = "ZSE",
            restUrl = "https://uczen.eduvulcan.pl/bydgoszcz",
            isEduVulcan = true,
            profileUrl = "https://uczen.eduvulcan.pl/bydgoszcz/App",
            cookiesHeader = "@scope=eduvulcan.pl|/|0; EfebSso=root_sso_after_kill\n@scope=uczen.eduvulcan.pl|/bydgoszcz|1; EfebSso=stale_uczen_after_kill"
        )

        val initial = coldApi.fetchEduVulcanEvents(savedAccount)
        assertTrue(initial.exceptionOrNull() is EduVulcanSessionExpiredException)

        val refreshedCookies = coldApi.tryRefreshViaSso(savedAccount).getOrThrow()
        assertTrue(refreshedCookies.contains("EfebSso=fresh_uczen_relogged"))
        assertTrue(refreshedCookies.contains("EfebSso=root_sso_after_kill"))

        val afterRecover = coldApi.fetchEduVulcanEvents(savedAccount.copy(cookiesHeader = refreshedCookies))
        assertTrue(afterRecover.isSuccess)
    }

    @Test
    fun transientServerErrorDuringSsoRefreshIsNotReportedAsExpiredSession() {
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val htmlType = "text/html; charset=utf-8".toMediaType()
                when {
                    path == "/dostep-do-dziennika/" -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body("<html>Panel</html>".toResponseBody(htmlType))
                        .build()
                    path.endsWith("/api/Context") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(503).message("Service Unavailable")
                        .body("".toResponseBody(htmlType))
                        .build()
                    else -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(404).message("Not Found")
                        .body("".toResponseBody(htmlType))
                        .build()
                }
            })
            .build()

        val account = VulcanAccount(
            pupilId = 42,
            symbol = "bydgoszcz",
            domain = "eduvulcan.pl",
            studentKey = "k1",
            pupilName = "Jan Kowalski",
            schoolName = "ZSE",
            restUrl = "https://uczen.eduvulcan.pl/bydgoszcz",
            isEduVulcan = true,
            cookiesHeader = "EfebSso=still_valid"
        )

        val res = VulcanApiClient(client).tryRefreshViaSso(account)
        assertTrue(res.isFailure)
        assertFalse(
            "HTTP 503 nie może udawać wygaśnięcia sesji",
            res.exceptionOrNull() is EduVulcanSessionExpiredException
        )
    }
}
