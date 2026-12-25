package pl.zse.bydgoszcz.elektron.data.remote.vulcan

import okhttp3.Interceptor
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.data.remote.http.OkHttpClientProvider
import pl.zse.bydgoszcz.elektron.domain.model.VulcanAccount
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EduVulcanSessionPersistenceTest {

    private fun testAccount(cookies: String = "EfebSso=initial_token; PathCookie=abc") = VulcanAccount(
        pupilId = 42,
        token = "",
        studentKey = "student-key-1",
        symbol = "bydgoszcz",
        domain = "eduvulcan.pl",
        pupilName = "Jan Kowalski (4TP)",
        schoolName = "ZSE Bydgoszcz",
        restUrl = "https://uczen.eduvulcan.pl/bydgoszcz",
        isEduVulcan = true,
        cookiesHeader = cookies,
        loginUsername = "jan@zse.pl"
    )

    @Test
    fun `cookieStore absorbs Set-Cookie updates, removes expired cookies and ignores untrusted hosts`() {
        val store = EduVulcanSessionCookieStore(
            initialHeader = "EfebSso=old_val; OldCookie=keep_me",
            syncToWebViewCookieManager = false
        )
        assertFalse(store.changed)

        store.absorbSetCookies(
            listOf(
                "EfebSso=new_val; Path=/; HttpOnly; Secure",
                "XSRF-TOKEN=csrf123; Path=/bydgoszcz; SameSite=Lax",
                "OldCookie=; Max-Age=0; Path=/"
            ),
            "https://uczen.eduvulcan.pl/bydgoszcz/api/Context"
        )

        assertTrue(store.changed)
        val header = store.header()
        assertTrue(header.contains("EfebSso=new_val"))
        assertTrue(header.contains("XSRF-TOKEN=csrf123"))
        assertFalse(header.contains("OldCookie="))

        // Niezaufany host nie może modyfikować ciasteczek sesji
        store.absorbSetCookies(
            listOf("EfebSso=hijacked; Path=/"),
            "https://evil.example.com/api/Context"
        )
        assertTrue(store.header().contains("EfebSso=new_val"))
        assertFalse(store.header().contains("hijacked"))
    }

    @Test
    fun deletionAfterRestartOnlyRemovesTheMatchingCookiePath() {
        val diaryRoot = "https://uczen.eduvulcan.pl/".toHttpUrl()
        val context = diaryRoot.resolve("/bydgoszcz/api/Context")!!
        val persisted = "@scope=uczen.eduvulcan.pl|/|1||1; Sso=diary_root\n" +
            "@scope=uczen.eduvulcan.pl|/bydgoszcz|1||2; Sso=diary_symbol\n" +
            "@scope=eduvulcan.pl|/|1||3; Sso=portal"
        val restored = EduVulcanSessionCookieStore(persisted, syncToWebViewCookieManager = false)

        restored.absorbSetCookies(listOf("Sso=; Max-Age=0; Path=/"), context.toString())

        assertEquals("Sso=diary_symbol", restored.headerFor(context))
        assertEquals("", restored.headerFor(diaryRoot))
        assertEquals("Sso=portal", restored.headerFor("https://eduvulcan.pl/".toHttpUrl()))
    }

    @Test
    fun legacyDiaryRotationDoesNotOverwritePortalFallback() {
        var calls = 0
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val response = Response.Builder().request(request).protocol(Protocol.HTTP_1_1).message("Synthetic")
            when (++calls) {
                1 -> response.code(200).addHeader("Set-Cookie", "Sso=diary; Path=/")
                    .body("""{"uczniowie":[]}""".toResponseBody()).build()
                2 -> {
                    assertEquals("eduvulcan.pl", request.url.host)
                    assertEquals("Sso=original", request.header("Cookie"))
                    response.code(200).body("Panel".toResponseBody()).build()
                }
                else -> {
                    assertEquals("Sso=diary", request.header("Cookie"))
                    response.code(200).body("""{"uczniowie":[]}""".toResponseBody()).build()
                }
            }
        }.build()
        val api = VulcanApiClient(client)
        val account = testAccount("Sso=original")

        api.pingEduVulcanContext(account).getOrThrow()
        api.tryRefreshViaSso(account).getOrThrow()
    }

    @Test
    fun deletionOfLastCookieDoesNotRestoreItOnNextSyncOrRestart() {
        var calls = 0
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals(1, ++calls)
            assertEquals("Sso=stale", request.header("Cookie"))
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(401).message("Synthetic")
                .addHeader("Set-Cookie", "Sso=; Max-Age=0; Path=/").body("".toResponseBody()).build()
        }.build()
        val account = testAccount("@scope=uczen.eduvulcan.pl|/|1; Sso=stale")
        val api = VulcanApiClient(client)

        assertTrue(api.pingEduVulcanContext(account).exceptionOrNull() is EduVulcanSessionExpiredException)
        val snapshot = api.latestCookiesFor(account)
        assertFalse(snapshot.contains("Sso=stale"))
        assertTrue(api.pingEduVulcanContext(account).exceptionOrNull() is EduVulcanSessionExpiredException)
        val coldApi = VulcanApiClient(client)
        assertTrue(coldApi.pingEduVulcanContext(account.copy(cookiesHeader = snapshot))
            .exceptionOrNull() is EduVulcanSessionExpiredException)
    }

    @Test
    fun webViewRestoreSkipsExpiredCookies() {
        val live = System.currentTimeMillis() + 3_600_000L
        val past = System.currentTimeMillis() - 3_600_000L
        val seeds = EduVulcanSessionCookieStore.parseScopedPairs(
            "@scope=eduvulcan.pl|/|1|$past; expired=no\n" +
                "@scope=logowanie.eduvulcan.pl|/connect|1|$live|2|1; live=yes"
        )

        assertEquals(listOf("live=yes"), seeds.map { it.pair })
    }

    @Test
    fun webViewSnapshotPreservesCookiesVisibleAtSsoEntryAndDiaryPaths() {
        val saved = EduVulcanWebAuthenticator.snapshotCookies("eduvulcan.pl", "bydgoszcz") { url ->
            when (url) {
                "https://eduvulcan.pl/" -> "Sso=portal"
                "https://eduvulcan.pl/dostep-do-dziennika/" -> "Entry=active; Sso=portal"
                "https://logowanie.eduvulcan.pl/connect/authorize" -> "Sso=gateway"
                "https://uczen.eduvulcan.pl/" -> "Sso=diary_root"
                "https://uczen.eduvulcan.pl/bydgoszcz/" -> "Sso=diary_symbol; Sso=diary_root"
                "https://uczen.eduvulcan.pl/bydgoszcz/api/Context" -> "Sso=diary_symbol; Sso=diary_root"
                else -> ""
            }
        }
        val restored = EduVulcanSessionCookieStore(saved, syncToWebViewCookieManager = false)

        assertEquals("Sso=portal; Entry=active",
            restored.headerFor("https://eduvulcan.pl/dostep-do-dziennika/".toHttpUrl()))
        assertEquals("Sso=gateway",
            restored.headerFor("https://logowanie.eduvulcan.pl/connect/authorize".toHttpUrl()))
        assertEquals("Sso=diary_symbol",
            restored.headerFor("https://uczen.eduvulcan.pl/bydgoszcz/api/Context".toHttpUrl()))
        assertEquals("Sso=diary_root",
            restored.headerFor("https://uczen.eduvulcan.pl/inny/api/Context".toHttpUrl()))
        assertEquals("", restored.headerFor("https://wiadomosci.eduvulcan.pl/".toHttpUrl()))
    }

    @Test
    fun contextMaintenanceHtmlIsAnInvalidResponseRatherThanExpiredSession() {
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK")
                .body("<html><body>Przerwa techniczna</body></html>".toResponseBody()).build()
        }.build()
        val error = VulcanApiClient(http).pingEduVulcanContext(testAccount()).exceptionOrNull()
        assertTrue(error is IOException && error !is EduVulcanSessionExpiredException)
    }

    @Test
    fun `fetchEduVulcanGrades persists rotated Set-Cookie and sends updated cookie to subsequent requests`() {
        val sentCookiesByPath = mutableMapOf<String, String>()
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                sentCookiesByPath[path] = req.header("Cookie").orEmpty()

                val jsonType = "application/json; charset=utf-8".toMediaType()
                when {
                    path.endsWith("/api/Context") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .addHeader("Set-Cookie", "EfebSso=rotated_v2; Path=/; HttpOnly; Secure")
                        .body("""{"uczniowie":[{"key":"student-key-1","idDziennik":42,"uczen":"Jan Kowalski"}]}""".toResponseBody(jsonType))
                        .build()

                    path.endsWith("/api/OkresyKlasyfikacyjne") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .addHeader("Set-Cookie", "SlidingAuth=fresh_999; Path=/; Secure")
                        .body("""[{"id":1,"numerOkresu":1,"dataOd":"2026-09-01","dataDo":"2027-01-31"}]""".toResponseBody(jsonType))
                        .build()

                    path.endsWith("/api/Oceny") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body("""{"ocenyPrzedmioty":[{"przedmiotNazwa":"Matematyka","kolumnyOcenyCzastkowe":[{"idKolumny":10,"waga":2.0,"oceny":[{"wpis":"5"}]}]}]}""".toResponseBody(jsonType))
                        .build()

                    else -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(404).message("Not Found")
                        .body("".toResponseBody(jsonType))
                        .build()
                }
            })
            .build()

        val api = VulcanApiClient(client)
        val account = testAccount("EfebSso=initial_v1")
        val res = api.fetchEduVulcanGrades(account)

        assertTrue(res.isSuccess)
        assertEquals(1, res.getOrThrow().size)
        // Zapytanie o okresy otrzymało już ciasteczko zrotowane przez /api/Context
        assertTrue(sentCookiesByPath["/bydgoszcz/api/OkresyKlasyfikacyjne"]?.contains("EfebSso=rotated_v2") == true)
        // Zapytanie o oceny otrzymało oba zrotowane ciasteczka
        val ocCookie = sentCookiesByPath["/bydgoszcz/api/Oceny"].orEmpty()
        assertTrue(ocCookie.contains("EfebSso=rotated_v2"))
        assertTrue(ocCookie.contains("SlidingAuth=fresh_999"))
        // latestCookiesFor przechowuje świeżą sesję do zapisania w DataStore
        val latest = api.latestCookiesFor(account)
        assertTrue(latest.contains("EfebSso=rotated_v2"))
        assertTrue(latest.contains("SlidingAuth=fresh_999"))
    }

    @Test
    fun `warmUp follows trusted SSO redirect without failing as expired and absorbs new cookies`() {
        var contextCalls = 0
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val jsonType = "application/json; charset=utf-8".toMediaType()
                when {
                    path.endsWith("/api/Context") && contextCalls == 0 -> {
                        contextCalls++
                        Response.Builder()
                            .request(req).protocol(Protocol.HTTP_1_1).code(302).message("Found")
                            .addHeader("Location", "https://uczen.eduvulcan.pl/bydgoszcz/LoginEndpoint.aspx")
                            .addHeader("Set-Cookie", "EfebSso=sso_step1; Path=/")
                            .body("".toResponseBody(jsonType))
                            .build()
                    }
                    path.endsWith("/LoginEndpoint.aspx") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(302).message("Found")
                        .addHeader("Location", "https://uczen.eduvulcan.pl/bydgoszcz/api/Context")
                        .addHeader("Set-Cookie", "EfebSso=sso_refreshed; Path=/")
                        .body("".toResponseBody(jsonType))
                        .build()
                    path.endsWith("/api/Context") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body("""{"uczniowie":[{"key":"student-key-1","idDziennik":42,"uczen":"Jan Kowalski"}]}""".toResponseBody(jsonType))
                        .build()
                    path.endsWith("/api/SprawdzianyZadaniaDomowe") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body("[]".toResponseBody(jsonType))
                        .build()
                    else -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(404).message("Not Found")
                        .body("".toResponseBody(jsonType))
                        .build()
                }
            })
            .build()

        val api = VulcanApiClient(client)
        val account = testAccount("EfebSso=stale")
        val res = api.fetchEduVulcanEvents(account)

        assertTrue(res.isSuccess)
        assertTrue(api.latestCookiesFor(account).contains("EfebSso=sso_refreshed"))
    }

    @Test
    fun productionClientPreservesWebViewAgentAndRotatesCookiesBeforeRetry() {
        val dir = java.nio.file.Files.createTempDirectory("vulcan-http").toFile()
        val base = OkHttpClientProvider.create(false, "test", dir)
        var calls = 0
        val client = base.newBuilder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals(EduVulcanWebAuthenticator.USER_AGENT, request.header("User-Agent"))
            val response = Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
            if (++calls == 1) {
                response.code(503).message("Unavailable").addHeader("Set-Cookie", "EfebSso=new; Path=/")
                    .body("".toResponseBody()).build()
            } else {
                assertTrue(request.header("Cookie").orEmpty().contains("EfebSso=new"))
                response.code(200).message("OK").body("""{"uczniowie":[]}""".toResponseBody()).build()
            }
        }.build()
        try {
            val result = VulcanApiClient(client).pingEduVulcanContext(testAccount())
            assertTrue(result.getOrThrow().contains("EfebSso=new"))
            assertEquals(2, calls)
        } finally {
            base.cache?.close()
            dir.deleteRecursively()
        }
    }

    @Test
    fun onlyUnauthenticatedContextConflictTriggersRefresh() {
        fun conflict(message: String): Throwable? {
            val http = OkHttpClient.Builder().addInterceptor { chain ->
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(409).message("Conflict").body("""{"message":"$message"}""".toResponseBody()).build()
            }.build()
            return VulcanApiClient(http).pingEduVulcanContext(testAccount()).exceptionOrNull()
        }
        assertTrue(conflict("Brak uprawnień.") is EduVulcanSessionExpiredException)
        val other = conflict("Konflikt danych")
        assertTrue(other is IOException && other !is EduVulcanSessionExpiredException)
    }

    @Test
    fun cachedSnapshotDoesNotRestoreDeletedCookiesFromOlderAccount() {
        val account = testAccount("@scope=uczen.eduvulcan.pl|/|1||1; stale=old")
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val cookies = chain.request().header("Cookie").orEmpty()
            assertFalse(cookies.contains("stale="))
            assertTrue(cookies.contains("fresh=new"))
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body("""{"uczniowie":[]}""".toResponseBody()).build()
        }.build()
        val api = VulcanApiClient(client)
        api.updateCachedCookies(account, "@scope=uczen.eduvulcan.pl|/|1||2; fresh=new")
        api.pingEduVulcanContext(account).getOrThrow()
    }

    @Test
    fun `transient 503 server error does not falsely report EduVulcanSessionExpiredException`() {
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(503).message("Service Unavailable")
                    .body("<html><body>Serwer chwilowo niedostępny <input name=\"Password\"></body></html>".toResponseBody("text/html".toMediaType()))
                    .build()
            })
            .build()

        val api = VulcanApiClient(client)
        val res = api.fetchEduVulcanGrades(testAccount())

        assertTrue(res.isFailure)
        val err = res.exceptionOrNull()
        assertTrue(err is IOException)
        assertFalse(err is EduVulcanSessionExpiredException)
    }

    @Test
    fun `redirect to login page throws EduVulcanSessionExpiredException`() {
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val isLoginPage = req.url.encodedPath == "/logowanie"
                Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1)
                    .code(if (isLoginPage) 200 else 302).message("Synthetic")
                    .apply { if (!isLoginPage) header("Location", "https://eduvulcan.pl/logowanie?ReturnUrl=%2F") }
                    .body("""<form><input name="Password"></form>""".toResponseBody("text/html".toMediaType()))
                    .build()
            })
            .build()

        val api = VulcanApiClient(client)
        val res = api.fetchEduVulcanEvents(testAccount())

        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull() is EduVulcanSessionExpiredException)
    }

    @Test
    fun `fetchEduVulcanAttendance throws EduVulcanSessionExpiredException when subject stats return 401`() {
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val jsonType = "application/json; charset=utf-8".toMediaType()
                when {
                    path.endsWith("/api/Context") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body("""{"uczniowie":[{"key":"student-key-1","idDziennik":42}]}""".toResponseBody(jsonType))
                        .build()
                    path.endsWith("/api/Przedmioty") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body("""[{"id":10,"nazwa":"Matematyka"}]""".toResponseBody(jsonType))
                        .build()
                    path.endsWith("/api/FrekwencjaStatystyki") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(401).message("Unauthorized")
                        .body("".toResponseBody(jsonType))
                        .build()
                    else -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(404).message("Not Found")
                        .body("".toResponseBody(jsonType))
                        .build()
                }
            })
            .build()

        val api = VulcanApiClient(client)
        val res = api.fetchEduVulcanAttendance(testAccount())

        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull() is EduVulcanSessionExpiredException)
    }

    @Test
    fun `selectMatchingProfileTile resolves multi-profile accounts by symbol and pupil name`() {
        val tiles = listOf(
            EduVulcanProfileTile("Anna Kowalska", "SP 1 • torun", "https://uczen.eduvulcan.pl/torun/App"),
            EduVulcanProfileTile("Jan Kowalski", "ZSE • bydgoszcz", "https://uczen.eduvulcan.pl/bydgoszcz/App"),
            EduVulcanProfileTile("Piotr Kowalski", "ZSE • bydgoszcz", "https://uczen.eduvulcan.pl/bydgoszcz/App?u=2")
        )

        val matched = EduVulcanWebAuthenticator.selectMatchingProfileTile(
            tiles = tiles,
            preferredSymbol = "bydgoszcz",
            preferredDomain = "eduvulcan.pl",
            preferredPupilName = "Jan Kowalski (4TP)"
        )
        assertNotNull(matched)
        assertEquals("Jan Kowalski", matched?.title)

        // Brak pasującego symbolu oraz nazwy ucznia -> null (bez zgadywania)
        val unmatched = EduVulcanWebAuthenticator.selectMatchingProfileTile(
            tiles = tiles,
            preferredSymbol = "",
            preferredDomain = "",
            preferredPupilName = ""
        )
        assertNull(unmatched)
    }

    @Test
    fun `buildAutomationJs includes multi-profile matching and headless SSO no-creds guard`() {
        val js = EduVulcanWebAuthenticator.buildAutomationJs(
            username = "",
            password = "",
            autoSelectSingleProfile = true,
            preferredSymbol = "bydgoszcz",
            preferredPupilName = "Jan Kowalski (4TP)",
            failIfLoginFormWithoutCredentials = true
        )
        assertTrue(js.contains("prefSymbol"))
        assertTrue(js.contains("bydgoszcz"))
        assertTrue(js.contains("jan kowalski"))
        assertTrue(js.contains("SESSION_REAUTH_REQUIRED"))
        assertFalse(js.substringAfter("if (failNoCreds &&").substringBefore("SESSION_REAUTH_REQUIRED").contains("/logowanie"))
    }

    @Test
    fun reauthenticationSelectsTheSavedStudentEvenIfNamesAreIdentical() {
        val parsed = EduVulcanWebAuthenticator.parseContextJson(
            domain = "eduvulcan.pl", symbol = "bydgoszcz", loginUsername = "", loginPassword = "",
            contextJson = """{"uczniowie":[{"key":"a","uczen":"Uczeń"},{"Key":"b","uczen":"Uczeń"}]}""",
            preferredPupilName = "Uczeń", preferredStudentKey = "b"
        ).getOrThrow()
        assertEquals("b", parsed.studentKey)
    }

    @Test
    fun `parseContextJson matches preferred pupil when multiple students share context`() {
        val contextJson = """
            {
              "uczniowie": [
                {"key": "key-anna", "idDziennik": 10, "uczen": "Anna Kowalska", "jednostka": "SP1", "oddzial": "6A", "isPrzedszkolak": false},
                {"key": "key-jan", "idDziennik": 42, "uczen": "Jan Kowalski", "jednostka": "ZSE", "oddzial": "4TP", "isPrzedszkolak": false}
              ]
            }
        """.trimIndent()

        val parsed = EduVulcanWebAuthenticator.parseContextJson(
            domain = "eduvulcan.pl",
            symbol = "bydgoszcz",
            contextJson = contextJson,
            loginUsername = "rodzic@zse.pl",
            loginPassword = "pw",
            preferredPupilName = "Jan Kowalski (4TP)"
        ).getOrThrow()

        assertEquals("key-jan", parsed.studentKey)
        assertEquals(42, parsed.idDziennik)
        assertEquals("Jan Kowalski", parsed.pupilName)
    }

    @Test
    fun `context cache avoids duplicate api Context calls across sequential sync endpoints`() {
        var contextCalls = 0
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val jsonType = "application/json; charset=utf-8".toMediaType()
                when {
                    path.endsWith("/api/Context") -> {
                        contextCalls++
                        Response.Builder()
                            .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                            .body("""{"uczniowie":[{"key":"student-key-1","idDziennik":42,"uczen":"Jan Kowalski"}]}""".toResponseBody(jsonType))
                            .build()
                    }
                    path.endsWith("/api/SprawdzianyZadaniaDomowe") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body("[]".toResponseBody(jsonType)).build()
                    path.endsWith("/api/Przedmioty") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body("[]".toResponseBody(jsonType)).build()
                    path.endsWith("/api/OkresyKlasyfikacyjne") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body("[]".toResponseBody(jsonType)).build()
                    else -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(404).message("Not Found")
                        .body("".toResponseBody(jsonType)).build()
                }
            })
            .build()

        val api = VulcanApiClient(client)
        val acc = testAccount("EfebSso=alive")
        assertTrue(api.fetchEduVulcanEvents(acc).isSuccess)
        assertTrue(api.fetchEduVulcanAttendance(acc).isSuccess)
        assertTrue(api.fetchEduVulcanGrades(acc).isSuccess)
        assertEquals(1, contextCalls)
    }

    @Test
    fun `expired scoped cookies are discarded on merge and serialize`() {
        val pastMs = System.currentTimeMillis() - 60_000L
        val futureMs = System.currentTimeMillis() + 3_600_000L
        val raw = "@scope=uczen.eduvulcan.pl|/bydgoszcz|1|$pastMs; StaleCookie=old\n" +
            "@scope=eduvulcan.pl|/|0|$futureMs; FreshCookie=live"
        val store = EduVulcanSessionCookieStore(raw, syncToWebViewCookieManager = false)
        val header = store.header()
        assertFalse(header.contains("StaleCookie="))
        assertTrue(header.contains("FreshCookie=live"))
        assertFalse(store.serialize().contains("StaleCookie="))
    }

    @Test
    fun `fetchEduVulcanGrades throws EduVulcanSessionExpiredException when Oceny returns a login form`() {
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val jsonType = "application/json; charset=utf-8".toMediaType()
                when {
                    path.endsWith("/api/Context") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body("""{"uczniowie":[{"key":"student-key-1","idDziennik":42}]}""".toResponseBody(jsonType)).build()
                    path.endsWith("/api/OkresyKlasyfikacyjne") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body("""[{"id":1,"numerOkresu":1,"dataOd":"2026-09-01","dataDo":"2027-01-31"}]""".toResponseBody(jsonType)).build()
                    path.endsWith("/api/Oceny") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body("""<form><input name="UserName"><input name="Password"></form>""".toResponseBody("text/html".toMediaType())).build()
                    else -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(404).message("Not Found")
                        .body("".toResponseBody(jsonType)).build()
                }
            })
            .build()

        val res = VulcanApiClient(client).fetchEduVulcanGrades(testAccount())
        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull() is EduVulcanSessionExpiredException)
    }

    @Test
    fun `fetchEduVulcanAttendance fails when all subject stat requests return 429`() {
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                val jsonType = "application/json; charset=utf-8".toMediaType()
                when {
                    path.endsWith("/api/Context") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body("""{"uczniowie":[{"key":"student-key-1","idDziennik":42}]}""".toResponseBody(jsonType)).build()
                    path.endsWith("/api/Przedmioty") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body("""[{"id":10,"nazwa":"Matematyka"}]""".toResponseBody(jsonType)).build()
                    path.endsWith("/api/FrekwencjaStatystyki") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(429).message("Too Many Requests")
                        .body("".toResponseBody(jsonType)).build()
                    else -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(404).message("Not Found")
                        .body("".toResponseBody(jsonType)).build()
                }
            })
            .build()

        val res = VulcanApiClient(client).fetchEduVulcanAttendance(testAccount())
        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull()?.message?.contains("429") == true)
    }

    /** Klient z trzema przedmiotami; [statistics] zwraca kod i treść odpowiedzi dla danego przedmiotu. */
    private fun attendanceClient(requested: MutableList<String>, statistics: (String) -> Pair<Int, String>) =
        OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            val req = chain.request()
            val path = req.url.encodedPath
            val (code, body) = when {
                path.endsWith("/api/Context") -> 200 to """{"uczniowie":[{"key":"student-key-1","idDziennik":42}]}"""
                path.endsWith("/api/Przedmioty") ->
                    200 to """[{"id":10,"nazwa":"Matematyka"},{"id":11,"nazwa":"Fizyka"},{"id":12,"nazwa":"Chemia"}]"""
                path.endsWith("/api/FrekwencjaStatystyki") -> {
                    val id = listOf("10", "11", "12").first { id -> req.url.queryParameterNames.any { req.url.queryParameter(it) == id } }
                    requested += id
                    statistics(id)
                }
                else -> 404 to ""
            }
            Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(code).message("x")
                .body(body.toResponseBody("application/json; charset=utf-8".toMediaType())).build()
        }).build()

    @Test
    fun `rate limit stops asking about the remaining subjects and keeps the fetched ones`() {
        val requested = mutableListOf<String>()
        val client = attendanceClient(requested) { id ->
            if (id == "10") 200 to """{"statystyki":[{"kategoriaFrekwencji":1,"razem":20}]}""" else 429 to ""
        }

        val error = VulcanApiClient(client).fetchEduVulcanAttendance(testAccount()).exceptionOrNull()

        assertTrue(error is PartialAttendanceException)
        assertEquals(listOf("Matematyka"), (error as PartialAttendanceException).partial.map { it.subject })
        assertEquals(listOf("10", "11"), requested.distinct())
    }

    @Test
    fun `single failed subject does not hide the others`() {
        val requested = mutableListOf<String>()
        val client = attendanceClient(requested) { id ->
            if (id == "11") 500 to "" else 200 to """{"statystyki":[{"kategoriaFrekwencji":1,"razem":20}]}"""
        }

        val error = VulcanApiClient(client).fetchEduVulcanAttendance(testAccount()).exceptionOrNull()

        assertEquals(listOf("Matematyka", "Chemia"), (error as PartialAttendanceException).partial.map { it.subject })
    }
}
