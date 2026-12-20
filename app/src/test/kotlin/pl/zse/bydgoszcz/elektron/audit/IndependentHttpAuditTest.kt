package pl.zse.bydgoszcz.elektron.audit

import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.Source
import okio.Timeout
import okio.buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.EduVulcanAccessDeniedException
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.EduVulcanSessionExpiredException
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.VulcanApiClient
import pl.zse.bydgoszcz.elektron.domain.model.VulcanAccount
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class IndependentHttpAuditTest {

    private val contextJson = """{"uczniowie":[{"key":"k1","idDziennik":42,"uczen":"Jan Kowalski"}]}"""
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val htmlType = "text/html; charset=utf-8".toMediaType()

    private fun response(
        req: Request,
        code: Int,
        body: String = "",
        type: okhttp3.MediaType = jsonType,
        setCookies: List<String> = emptyList(),
        location: String? = null
    ): Response = Response.Builder()
        .request(req)
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message("AUDIT_$code")
        .apply {
            setCookies.forEach { addHeader("Set-Cookie", it) }
            if (location != null) addHeader("Location", location)
        }
        .body(body.toResponseBody(type))
        .build()

    private fun api(responder: (Request, Int) -> Response): VulcanApiClient {
        val counter = AtomicInteger()
        return VulcanApiClient(
            OkHttpClient.Builder()
                .addInterceptor(Interceptor { chain -> responder(chain.request(), counter.incrementAndGet()) })
                .build()
        )
    }

    private fun account(cookies: String = "@scope=uczen.eduvulcan.pl|/bydgoszcz|1; EfebSso=stale_token") =
        VulcanAccount(
            pupilId = 42,
            symbol = "bydgoszcz",
            domain = "eduvulcan.pl",
            studentKey = "k1",
            pupilName = "Jan Kowalski",
            schoolName = "ZSE",
            restUrl = "https://uczen.eduvulcan.pl/bydgoszcz",
            isEduVulcan = true,
            cookiesHeader = cookies
        )

    private fun isExpired(t: Throwable?) = t is EduVulcanSessionExpiredException

    // --- rotacja sesji w prawdziwym żądaniu HTTP ---------------------------------------------

    @Test
    fun `rotated root-path cookie is sent on the next API request`() {
        var sentOnList = "<not sent>"
        val client = api { req, _ ->
            when {
                req.url.encodedPath.endsWith("/api/Context") ->
                    response(
                        req, 200, contextJson,
                        setCookies = listOf("EfebSso=fresh_token; Path=/; HttpOnly; Secure")
                    )
                req.url.encodedPath.endsWith("/api/SprawdzianyZadaniaDomowe") -> {
                    sentOnList = req.header("Cookie").orEmpty()
                    response(req, 200, "[]")
                }
                else -> response(req, 404, "")
            }
        }

        val res = client.fetchEduVulcanEvents(account())
        assertTrue("fetch failed: ${res.exceptionOrNull()}", res.isSuccess)
        assertTrue("Cookie po rotacji: $sentOnList", sentOnList.contains("EfebSso=fresh_token"))
    }

    @Test
    fun `rotated domain cookie is sent on the next API request`() {
        var sentOnList = "<not sent>"
        val client = api { req, _ ->
            when {
                req.url.encodedPath.endsWith("/api/Context") ->
                    response(
                        req, 200, contextJson,
                        setCookies = listOf("EfebSso=fresh_token; Domain=.eduvulcan.pl; Path=/; HttpOnly; Secure")
                    )
                req.url.encodedPath.endsWith("/api/SprawdzianyZadaniaDomowe") -> {
                    sentOnList = req.header("Cookie").orEmpty()
                    response(req, 200, "[]")
                }
                else -> response(req, 404, "")
            }
        }

        val res = client.fetchEduVulcanEvents(account())
        assertTrue("fetch failed: ${res.exceptionOrNull()}", res.isSuccess)
        assertTrue("Cookie po rotacji: $sentOnList", sentOnList.contains("EfebSso=fresh_token"))
    }

    @Test
    fun `sso refresh uses the cookie rotated while entering the diary`() {
        var cookieSentToContext = "<not sent>"
        val client = api { req, _ ->
            when {
                req.url.host == "eduvulcan.pl" -> response(
                    req, 200,
                    """<a class="panel-access__profile" href="https://uczen.eduvulcan.pl/bydgoszcz/App">Jan Kowalski</a>""",
                    htmlType
                )
                req.url.encodedPath.endsWith("/App") -> response(
                    req, 200, "<html>App</html>", htmlType,
                    setCookies = listOf("EfebSso=fresh_token; Path=/; HttpOnly; Secure")
                )
                req.url.encodedPath.endsWith("/api/Context") -> {
                    cookieSentToContext = req.header("Cookie").orEmpty()
                    if (cookieSentToContext.contains("EfebSso=fresh_token")) {
                        response(req, 200, contextJson)
                    } else {
                        response(req, 401, "")
                    }
                }
                else -> response(req, 404, "")
            }
        }

        val res = client.tryRefreshViaSso(account())
        assertTrue(
            "Odświeżenie SSO nie użyło nowego ciasteczka; wysłano: $cookieSentToContext; błąd: ${res.exceptionOrNull()}",
            res.isSuccess
        )
    }

    // --- kody HTTP ----------------------------------------------------------------------------

    @Test
    fun `401 is classified as expired session`() {
        val res = api { req, _ -> response(req, 401, "") }.fetchEduVulcanEvents(account())
        assertTrue("err=${res.exceptionOrNull()}", isExpired(res.exceptionOrNull()))
    }

    @Test
    fun `403 is access denied, not expired session`() {
        val res = api { req, _ -> response(req, 403, "") }.fetchEduVulcanEvents(account())
        val err = res.exceptionOrNull()
        assertTrue("expected EduVulcanAccessDeniedException, was $err", err is EduVulcanAccessDeniedException)
        assertFalse("403 must not force re-login", isExpired(err))
        assertTrue("message should contain HTTP code", err?.message?.contains("403") == true)
    }

    @Test
    fun `429 and 5xx are transient errors, not expired session`() {
        for (code in listOf(429, 500, 502, 503)) {
            val res = api { req, _ -> response(req, code, "") }.fetchEduVulcanEvents(account())
            val err = res.exceptionOrNull()
            assertTrue("HTTP $code should be IOException, was $err", err is IOException)
            assertFalse("HTTP $code must not force re-login", isExpired(err))
        }
    }

    @Test
    fun `context with null instead of students array is rejected`() {
        val res = api { req, _ ->
            response(req, 200, """{"uczniowie":null}""")
        }.fetchEduVulcanEvents(account())
        assertTrue("err=${res.exceptionOrNull()}", isExpired(res.exceptionOrNull()))
    }

    @Test
    fun `200 with login form HTML is expired session`() {
        val res = api { req, _ ->
            response(req, 200, "<html><input id=\"UserName\"><input id=\"Password\"></html>", htmlType)
        }.fetchEduVulcanEvents(account())
        assertTrue("err=${res.exceptionOrNull()}", isExpired(res.exceptionOrNull()))
    }

    @Test
    fun `redirect to login is expired session`() {
        val res = api { req, _ ->
            response(
                req, 302, "",
                location = "https://eduvulcan.pl/logowanie?ReturnUrl=%2Fdostep-do-dziennika%2F"
            )
        }.fetchEduVulcanEvents(account())
        assertTrue("err=${res.exceptionOrNull()}", isExpired(res.exceptionOrNull()))
    }

    @Test
    fun `connection cut mid-body is an IOException and does not force re-login`() {
        val brokenBody = ResponseBody.create(
            jsonType,
            -1L,
            object : Source {
                private var alreadyRead = false
                override fun read(sink: Buffer, byteCount: Long): Long {
                    if (!alreadyRead) {
                        alreadyRead = true
                        sink.writeUtf8("{\"uczniowie\":[")
                        return 13L
                    }
                    throw IOException("AUDIT broken pipe")
                }
                override fun timeout(): Timeout = Timeout.NONE
                override fun close() = Unit
            }.buffer()
        )
        val res = VulcanApiClient(
            OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("AUDIT")
                    .body(brokenBody)
                    .build()
            }).build()
        ).fetchEduVulcanEvents(account())

        val err = res.exceptionOrNull()
        assertTrue("expected IOException, was $err", err is IOException)
        assertFalse("cut connection must not force re-login", isExpired(err))
    }

    // --- równoległe żądania / rotacja tokenu --------------------------------------------------

    @Test
    fun `two concurrent syncs must not invalidate each other when server rotates cookie once`() {
        val firstArrived = CountDownLatch(1)
        val releaseFirst = CountDownLatch(1)
        val firstContext = AtomicInteger()
        val currentToken = java.util.concurrent.atomic.AtomicReference("stale_token")
        val client = api { req, _ ->
            when {
                req.url.encodedPath.endsWith("/api/Context") -> {
                    if (firstContext.getAndIncrement() == 0) {
                        // Pierwsze żądanie od razu rotuje token, ale czeka, aż test uruchomi oba.
                        currentToken.set("fresh_token")
                        firstArrived.countDown()
                        releaseFirst.await(5, TimeUnit.SECONDS)
                        response(
                            req, 200, contextJson,
                            setCookies = listOf("EfebSso=fresh_token")
                        )
                    } else if (req.header("Cookie").orEmpty().contains("EfebSso=${currentToken.get()}")) {
                        response(req, 200, contextJson)
                    } else {
                        response(req, 401, "")
                    }
                }
                req.url.encodedPath.endsWith("/api/SprawdzianyZadaniaDomowe") ->
                    response(req, 200, "[]")
                else -> response(req, 404, "")
            }
        }

        val results = runBlocking {
            val a = async(Dispatchers.IO) { client.fetchEduVulcanEvents(account()) }
            val b = async(Dispatchers.IO) { client.fetchEduVulcanEvents(account()) }
            assertTrue("pierwsze żądanie nie dotarło", firstArrived.await(5, TimeUnit.SECONDS))
            releaseFirst.countDown()
            listOf(a.await(), b.await())
        }

        assertTrue(
            "Równoległy sync: ${results.map { it.exceptionOrNull() }}",
            results.all { it.isSuccess }
        )
    }

    // --- parsery / nietypowe payloady ---------------------------------------------------------

    @Test
    fun `valid empty lists are empty, unrecognized structures are rejected`() {
        val client = VulcanApiClient(OkHttpClient())
        for (payload in listOf("", "[]", """{"sprawdzianyZadaniaDomowe":[]}""", """{"data":[]}""")) {
            assertTrue("payload=$payload", client.parseEduVulcanEventsJson(payload)?.isEmpty() == true)
        }
        for (payload in listOf(
            "{}", "null",
            """{"sprawdzianyZadaniaDomowe":null}""",
            """{"sprawdziany":{}}""",
            """{"data":{}}""",
            """{"Envelope":null}""",
            """{"Data":"x"}""",
            """[{"id":1,"data":null}]"""
        )) {
            assertNull("payload=$payload", client.parseEduVulcanEventsJson(payload))
        }
    }

    @Test
    fun `events parser survives nulls, wrong types and MinValue dates`() {
        val client = VulcanApiClient(OkHttpClient())
        val payload = """
            [
              {"id":null,"data":null,"przedmiotNazwa":null,"typ":null},
              {"id":{},"data":12345,"przedmiotNazwa":[],"typ":"x"},
              {"id":2,"data":"0001-01-01T00:00:00.000Z","przedmiotNazwa":"Matematyka","typ":1},
              {"id":3,"data":"2026-12-10T00:00:00.000Z","przedmiotNazwa":"Fizyka","typ":2},
              {"id":4,"data":"2026-12-11","przedmiotNazwa":"Informatyka","typ":4}
            ]
        """.trimIndent()

        val events = client.parseEduVulcanEventsJson(payload)
        assertTrue("parser returned null", events != null)
        assertEquals(
            "Tylko dwa wpisy mają poprawną datę i powinny przetrwać",
            2,
            events!!.size
        )
    }

    @Test
    fun `grades parser survives nulls, wrong container types and bad numbers`() {
        val client = VulcanApiClient(OkHttpClient())
        val payload = """
            {
              "ustawienia":{"isSredniaAndPunkty":null},
              "ocenyPrzedmioty":[
                null,
                {"przedmiotNazwa":null,"srednia":"5,25",
                 "kolumnyOcenyCzastkowe":{}},
                {"przedmiotNazwa":"Matematyka","srednia":"NaN",
                 "kolumnyOcenyCzastkowe":[
                   {"idKolumny":1,"waga":"x","oceny":[
                     {"wpis":null},
                     {"wpis":5,"waga":0},
                     {"wpis":"4","waga":null}
                   ]}
                 ]},
                {"przedmiotNazwa":"Fizyka","ocenyCzastkowe":"not-an-array"}
              ]
            }
        """.trimIndent()

        val grades = client.parseEduVulcanGradesJson(
            jsonStr = payload,
            periodId = "1",
            periodNumber = 1,
            isActivePeriod = true,
            nowSeconds = 0L
        )

        assertEquals("Dwa wpisy ocen + podsumowanie przedmiotu Inne", 3, grades.size)
        assertEquals(2, grades.count { it.subject == "Matematyka" })
        assertTrue(
            "grades=${grades.map { it.subject to it.apiSubjectAverage }}",
            grades.any { it.subject == "Inne" && it.apiSubjectAverage == 5.25 }
        )
        assertTrue(grades.any { it.subject == "Matematyka" })
    }

    @Test
    fun `list of N events causes one detail request per event`() {
        val requests = AtomicInteger()
        val items = (1..25).joinToString(",") {
            """{"id":$it,"data":"2026-12-10","przedmiotNazwa":"Matematyka","typ":1}"""
        }
        val client = api { req, _ ->
            requests.incrementAndGet()
            when {
                req.url.encodedPath.endsWith("/api/Context") -> response(req, 200, contextJson)
                req.url.encodedPath.endsWith("/api/SprawdzianyZadaniaDomowe") ->
                    response(req, 200, "[$items]")
                req.url.encodedPath.contains("Szczegoly") -> response(req, 200, "{}")
                else -> response(req, 404, "")
            }
        }

        val res = client.fetchEduVulcanEvents(account())
        assertTrue(res.isSuccess)
        // 1x /api/Context + 1x lista + 25x szczegóły
        assertEquals("Liczba żądań HTTP dla 25 wpisów", 27, requests.get())
    }

    @Test
    fun `malformed attendance values are handled without crash`() {
        val client = api { req, _ ->
            when {
                req.url.encodedPath.endsWith("/api/Context") -> response(req, 200, contextJson)
                req.url.encodedPath.endsWith("/api/Przedmioty") -> response(
                    req, 200,
                    """[{"id":1,"nazwa":"Matematyka"},{"id":2,"nazwa":"Fizyka"}]"""
                )
                req.url.encodedPath.endsWith("/api/FrekwencjaStatystyki") -> {
                    if (req.url.queryParameter("idPrzedmiot") == "1") {
                        response(req, 200, """{"statystyki":[{"kategoriaFrekwencji":null,"razem":"abc"}]}""")
                    } else {
                        response(req, 200, "null")
                    }
                }
                else -> response(req, 404, "")
            }
        }

        val res = client.fetchEduVulcanAttendance(account())
        assertTrue("Oczekiwano kontrolowanego wyniku, było: ${res.exceptionOrNull()}", res.isSuccess)
        assertTrue(res.getOrThrow().isEmpty())
    }

    @Test
    fun `malformed subject list is a format error, not expired session`() {
        val client = api { req, _ ->
            when {
                req.url.encodedPath.endsWith("/api/Context") -> response(req, 200, contextJson)
                req.url.encodedPath.endsWith("/api/Przedmioty") -> response(req, 200, "{}")
                else -> response(req, 404, "")
            }
        }

        val res = client.fetchEduVulcanAttendance(account())
        val err = res.exceptionOrNull()
        assertTrue("expected IOException, was $err", err is IOException)
        assertFalse("malformed subjects must not force re-login", isExpired(err))
    }

    @Test
    fun `missing diary id is resolved only for the selected student`() {
        val requested = mutableListOf<String?>()
        val client = api { req, _ ->
            if (req.url.encodedPath.endsWith("/api/Context")) {
                response(req, 200, """{"uczniowie":[{"key":"other","idDziennik":7},{"Key":"k1","IdDziennik":42}]}""")
            } else {
                requested.add(req.url.queryParameter("idDziennik"))
                response(req, 200, "[]")
            }
        }
        val selected = account().copy(pupilId = 0)
        assertTrue(client.fetchEduVulcanGrades(selected.copy(studentKey = "missing")).isFailure)
        assertTrue(requested.isEmpty())
        assertTrue(client.fetchEduVulcanGrades(selected).isSuccess)
        assertEquals(listOf("42"), requested)
    }

    @Test
    fun `invalid second period cannot replace cached grades with a partial import`() {
        for (periods in listOf("""[{"id":1},{"id":null}]""", """[{"id":1},{"id":2}]""")) {
            val client = api { req, _ ->
                when {
                    req.url.encodedPath.endsWith("/api/Context") -> response(req, 200, contextJson)
                    req.url.encodedPath.endsWith("/api/OkresyKlasyfikacyjne") -> response(req, 200, periods)
                    req.url.queryParameter("idOkresKlasyfikacyjny") == "1" ->
                        response(req, 200, """[{"przedmiot":"Chemia","ocenaOkresowa":"4"}]""")
                    else -> response(req, 200, """[{"przedmiot":"Chemia","OcenyCzastkowe":"błąd"}]""")
                }
            }
            assertTrue(client.fetchEduVulcanGrades(account()).exceptionOrNull() is IOException)
        }
    }

    @Test
    fun `malformed classification periods are a format error, not expired session`() {
        val client = api { req, _ ->
            when {
                req.url.encodedPath.endsWith("/api/Context") -> response(req, 200, contextJson)
                req.url.encodedPath.endsWith("/api/OkresyKlasyfikacyjne") -> response(req, 200, "{}")
                else -> response(req, 404, "")
            }
        }

        val res = client.fetchEduVulcanGrades(account())
        val err = res.exceptionOrNull()
        assertTrue("expected IOException, was $err", err is IOException)
        assertFalse("malformed periods must not force re-login", isExpired(err))
    }
}
