package pl.zse.bydgoszcz.elektron.data.remote.vulcan

import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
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
    fun contextRequiringJavascriptDuringSsoUsesWebViewBeforeRequestingSignIn() {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val body = if (req.url.encodedPath.endsWith("/api/Context")) {
                """<form action="/signin-oidc"></form><script>document.forms[0].submit()</script>"""
            } else "Panel"
            response(req, 200, body).build()
        }.build()
        val result = VulcanApiClient(client).tryRefreshViaSso(account("Sso=portal"))
        assertEquals(VulcanApiClient.ERR_OIDC_WEBVIEW_NEEDED, result.exceptionOrNull()?.message)
        assertFalse(result.exceptionOrNull() is EduVulcanSessionExpiredException)
    }

    @Test
    fun ssoCannotConfirmAnotherStudentsDiary() {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val body = if (req.url.encodedPath.endsWith("/api/Context")) {
                """{"uczniowie":[{"key":"another","idDziennik":42}]}"""
            } else "Panel"
            response(req, 200, body).build()
        }.build()
        val result = VulcanApiClient(client).tryRefreshViaSso(account("Sso=portal"))
        assertTrue(result.exceptionOrNull() is EduVulcanSessionExpiredException)
    }

    @Test
    fun incompleteContextDuringSsoDoesNotDemandCredentials() {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val body = if (req.url.encodedPath.endsWith("/api/Context")) """{"uczniowie":null}""" else "Panel"
            response(req, 200, body).build()
        }.build()

        val error = VulcanApiClient(client).tryRefreshViaSso(account("Sso=portal")).exceptionOrNull()
        assertTrue(error is java.io.IOException && error !is EduVulcanSessionExpiredException)
    }

    @Test
    fun ssoLoginRedirectLoopStopsWithoutDemandingCredentials() {
        var calls = 0
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            calls++
            response(chain.request(), 302).header("Location", "https://eduvulcan.pl/logowanie").build()
        }.build()

        val error = VulcanApiClient(client).tryRefreshViaSso(account("Sso=portal")).exceptionOrNull()
        assertTrue(error is java.io.IOException && error !is EduVulcanSessionExpiredException)
        assertEquals(2, calls)
    }

    @Test
    fun coldRestartFollowsTrustedLoginGatewayAndRotatesOnlyTheDiaryCookie() {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val cookies = request.header("Cookie").orEmpty()
            when (request.url.host to request.url.encodedPath) {
                "eduvulcan.pl" to "/dostep-do-dziennika/" -> {
                    assertEquals("Sso=portal", cookies)
                    response(request, 302)
                        .header("Location", "https://logowanie.eduvulcan.pl/connect/authorize?next=/logowanie")
                        .build()
                }
                "logowanie.eduvulcan.pl" to "/connect/authorize" -> {
                    assertEquals("Sso=gateway", cookies)
                    response(request, 302)
                        .header("Location", "https://uczen.eduvulcan.pl/bydgoszcz/signin-oidc")
                        .build()
                }
                "uczen.eduvulcan.pl" to "/bydgoszcz/signin-oidc" -> response(request, 302)
                    .header("Location", "/bydgoszcz/App")
                    .addHeader("Set-Cookie", "Sso=diary_fresh; Path=/bydgoszcz; HttpOnly; Secure")
                    .build()
                "uczen.eduvulcan.pl" to "/bydgoszcz/App" -> response(request, 200).build()
                "uczen.eduvulcan.pl" to "/bydgoszcz/api/Context" -> {
                    assertEquals("Sso=diary_fresh", cookies)
                    response(request, 200, """{"uczniowie":[]}""").build()
                }
                else -> error("Nieoczekiwany adres w scenariuszu testowym")
            }
        }.build()
        val restored = VulcanApiClient(client).tryRefreshViaSso(account(
            "@scope=eduvulcan.pl|/|1; Sso=portal\n" +
                "@scope=logowanie.eduvulcan.pl|/connect|1; Sso=gateway\n" +
                "@scope=uczen.eduvulcan.pl|/bydgoszcz|1; Sso=diary_stale"
        )).getOrThrow()

        assertTrue(restored.contains("Sso=portal"))
        assertTrue(restored.contains("Sso=gateway"))
        assertTrue(restored.contains("Sso=diary_fresh"))
        assertFalse(restored.contains("Sso=diary_stale"))
    }

    @Test
    fun autoSubmitOnTrustedLoginGatewayRequestsWebViewFallback() {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            when (request.url.host) {
                "eduvulcan.pl" -> response(request, 302)
                    .header("Location", "https://logowanie.eduvulcan.pl/account/login")
                    .build()
                "logowanie.eduvulcan.pl" -> response(request, 200, """
                    <form method="post" action="https://uczen.eduvulcan.pl/bydgoszcz/signin-oidc">
                    <input type="hidden" name="code" value="synthetic"></form>
                    <script>document.forms[0].submit();</script>
                """.trimIndent()).build()
                else -> error("Nieoczekiwany adres w scenariuszu testowym")
            }
        }.build()

        val result = VulcanApiClient(client).tryRefreshViaSso(account("@scope=eduvulcan.pl|/|1; Sso=portal"))

        assertEquals(VulcanApiClient.ERR_OIDC_WEBVIEW_NEEDED, result.exceptionOrNull()?.message)
    }

    @Test
    fun untrustedRedirectStopsTheChainAndDoesNotReportExpiredSession() {
        var calls = 0
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            calls++
            response(chain.request(), 302).header("Location", "https://outside.example/login").build()
        }.build()

        val result = VulcanApiClient(client).tryRefreshViaSso(account("@scope=eduvulcan.pl|/|1; Sso=portal"))

        assertTrue(result.isFailure)
        assertFalse(result.exceptionOrNull() is EduVulcanSessionExpiredException)
        assertEquals(1, calls)
    }

    private fun response(request: Request, code: Int, body: String = "") = Response.Builder()
        .request(request).protocol(Protocol.HTTP_1_1).code(code).message("Synthetic")
        .body(body.toResponseBody())

    private fun account(cookies: String) = VulcanAccount(
        pupilId = 42, symbol = "bydgoszcz", domain = "eduvulcan.pl",
        studentKey = "k1", pupilName = "Jan Kowalski", schoolName = "ZSE",
        restUrl = "https://uczen.eduvulcan.pl/bydgoszcz", isEduVulcan = true,
        cookiesHeader = cookies
    )

    @Test
    fun portalLinksRequireAnUnambiguousTrustedProfile() {
        val api = VulcanApiClient(OkHttpClient())
        fun select(html: String) = api.extractProfileHrefFromHtml(
            html, "https://eduvulcan.pl/dostep-do-dziennika/", "bydgoszcz", "Jan Kowalski"
        )
        val tile = """<a href="/dziennik?ticket=a&amp;x=1"><span>Jan</span> Kowalski</a>"""
        assertEquals("https://eduvulcan.pl/dziennik?ticket=a&x=1", select(
            """<a href="/dziennik?ticket=b">Anna Kowalska</a>""" + tile
        ))
        assertEquals(null, select(tile + tile.replace("ticket=a", "ticket=c")))
        assertEquals(null, select("""<a href="//example.org/dziennik?a">Jan Kowalski</a>"""))
        assertEquals(null, select("""<a href="/konto?next=/dziennik?a">Jan Kowalski</a>"""))
    }

    @Test
    fun tryRefreshViaSsoFollowsPortalTicketWithoutDirectStudentLink() {
        verifyTile("/dziennik?ticket=test&amp;x=1", "https://eduvulcan.pl/dziennik?ticket=test&x=1")
    }

    @Test
    fun tryRefreshViaSsoFollowsProfileTileAndRefreshesContextWithoutWebView() {
        verifyTile("https://uczen.eduvulcan.pl/bydgoszcz/App")
    }

    private fun verifyTile(href: String, expectedUrl: String = href) {
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val url = req.url.toString()
                val htmlType = "text/html; charset=utf-8".toMediaType()
                val jsonType = "application/json; charset=utf-8".toMediaType()
                when {
                    url.startsWith("https://eduvulcan.pl/dostep-do-dziennika") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body("""<html><body><a class="panel-access__profile" href="$href">Jan Kowalski</a></body></html>""".toResponseBody(htmlType))
                        .build()
                    url == expectedUrl -> Response.Builder()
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
                    .request(req).protocol(Protocol.HTTP_1_1).code(if (req.url.encodedPath == "/logowanie") 200 else 302)
                    .message("Synthetic")
                    .apply {
                        if (req.url.encodedPath != "/logowanie") {
                            header("Location", "https://eduvulcan.pl/logowanie?ReturnUrl=%2Fdostep-do-dziennika%2F")
                        }
                    }
                    .body("""<form><input name="UserName"><input name="Password"></form>""".toResponseBody())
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
