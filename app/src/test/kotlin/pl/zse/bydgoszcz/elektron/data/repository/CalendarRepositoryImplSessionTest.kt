package pl.zse.bydgoszcz.elektron.data.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.data.local.AesGcmCredentialCipher
import pl.zse.bydgoszcz.elektron.data.local.AttendanceDao
import pl.zse.bydgoszcz.elektron.data.local.AttendanceEntity
import pl.zse.bydgoszcz.elektron.data.local.CredentialCipher
import pl.zse.bydgoszcz.elektron.data.local.GradeDao
import pl.zse.bydgoszcz.elektron.data.local.GradeEntity
import pl.zse.bydgoszcz.elektron.data.local.SchoolEventDao
import pl.zse.bydgoszcz.elektron.data.local.SchoolEventEntity
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.EduVulcanSessionExpiredException
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.EduVulcanWebAuthenticator
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.VulcanApiClient
import pl.zse.bydgoszcz.elektron.domain.model.EduVulcanSession
import pl.zse.bydgoszcz.elektron.domain.model.VulcanAccount
import pl.zse.bydgoszcz.elektron.work.NotificationSink
import java.security.GeneralSecurityException
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CalendarRepositoryImplSessionTest {

    private class FakeSchoolEventDao : SchoolEventDao {
        private val items = mutableListOf<SchoolEventEntity>()
        private val flow = MutableStateFlow<List<SchoolEventEntity>>(emptyList())

        override fun observeForDate(dateEpochDay: Long): Flow<List<SchoolEventEntity>> = flow
        override fun observeForRange(fromEpochDay: Long, toEpochDay: Long): Flow<List<SchoolEventEntity>> = flow
        override fun observeUpcoming(fromEpochDay: Long, limit: Int): Flow<List<SchoolEventEntity>> = flow
        override suspend fun getForRange(fromEpochDay: Long, toEpochDay: Long): List<SchoolEventEntity> = items.toList()
        override suspend fun upsertAll(events: List<SchoolEventEntity>) {
            items.removeAll { existing -> events.any { it.id == existing.id } }
            items.addAll(events)
            flow.value = items.toList()
        }
        override suspend fun clear() {
            items.clear()
            flow.value = emptyList()
        }
        override suspend fun clearVulcanEvents() {
            items.removeAll { it.id.startsWith("vulcan_") || it.id.startsWith("eduvulcan_") || it.id.startsWith("notif_eduvulcan_") }
            flow.value = items.toList()
        }
        override suspend fun clearApiEvents() {
            items.removeAll { it.id.startsWith("vulcan_") || it.id.startsWith("eduvulcan_") }
            flow.value = items.toList()
        }
        override suspend fun clearIcalEvents() {
            items.removeAll { !it.id.startsWith("vulcan_") && !it.id.startsWith("eduvulcan_") && !it.id.startsWith("notif_eduvulcan_") }
            flow.value = items.toList()
        }
        override suspend fun deleteOlderThan(beforeDay: Long) {
            items.removeAll { it.dateEpochDay < beforeDay }
            flow.value = items.toList()
        }
    }

    private class FakeAttendanceDao : AttendanceDao {
        private val items = mutableListOf<AttendanceEntity>()
        private val flow = MutableStateFlow<List<AttendanceEntity>>(emptyList())
        override fun getAll(): Flow<List<AttendanceEntity>> = flow
        override suspend fun upsertAll(stats: List<AttendanceEntity>) {
            items.removeAll { existing -> stats.any { it.subject == existing.subject } }
            items.addAll(stats)
            flow.value = items.toList()
        }
        override suspend fun clear() {
            items.clear()
            flow.value = emptyList()
        }
    }

    private class FakeGradeDao : GradeDao {
        private val items = mutableListOf<GradeEntity>()
        private val flow = MutableStateFlow<List<GradeEntity>>(emptyList())
        override fun observeAll(): Flow<List<GradeEntity>> = flow
        override suspend fun getAll(): List<GradeEntity> = items.toList()
        override suspend fun upsertAll(grades: List<GradeEntity>) {
            items.removeAll { existing -> grades.any { it.id == existing.id } }
            items.addAll(grades)
            flow.value = items.toList()
        }
        override suspend fun upsert(grade: GradeEntity) {
            items.removeAll { it.id == grade.id }
            items.add(grade)
            flow.value = items.toList()
        }
        override suspend fun deleteById(id: String) {
            items.removeAll { it.id == id }
            flow.value = items.toList()
        }
        override suspend fun clear() {
            items.clear()
            flow.value = emptyList()
        }
        override suspend fun replaceAll(grades: List<GradeEntity>) {
            items.clear()
            items.addAll(grades)
            flow.value = items.toList()
        }
    }

    private class NoOpNotificationSink : NotificationSink {
        override suspend fun postSubstitution(sub: pl.zse.bydgoszcz.elektron.domain.model.Substitution, originalSubject: String?) {}
        override suspend fun postAnnouncement(ann: pl.zse.bydgoszcz.elektron.domain.model.Announcement) {}
        override suspend fun postGeneric(title: String, body: String, deepLink: String?) {}
    }

    @Test
    fun reauthSameAccountWithoutPasswordPreservesExistingGradesAndCredentialsAndPersistsRotatedCookies() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val eventDao = FakeSchoolEventDao()
        val attendanceDao = FakeAttendanceDao()
        val gradeDao = FakeGradeDao()
        val jsonType = "application/json; charset=utf-8".toMediaType()
        val okHttp = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val path = req.url.encodedPath
                when {
                    path.endsWith("/api/Context") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .addHeader("Set-Cookie", "EfebSso=rotated_cookie_v2; Path=/; Secure")
                        .body("""{"uczniowie":[{"key":"student-key-1","idDziennik":42,"uczen":"Jan Kowalski"}]}""".toResponseBody(jsonType))
                        .build()
                    path.endsWith("/api/SprawdzianyZadaniaDomowe") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body("[]".toResponseBody(jsonType))
                        .build()
                    path.endsWith("/api/Przedmioty") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body("[]".toResponseBody(jsonType))
                        .build()
                    path.endsWith("/api/OkresyKlasyfikacyjne") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(503).message("Service Unavailable")
                        .body("".toResponseBody(jsonType))
                        .build()
                    else -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(404).message("Not Found")
                        .body("".toResponseBody(jsonType))
                        .build()
                }
            })
            .build()

        val apiClient = VulcanApiClient(okHttp)
        val repo = CalendarRepositoryImpl(
            context = context,
            schoolEventDao = eventDao,
            attendanceDao = attendanceDao,
            gradeDao = gradeDao,
            okHttp = okHttp,
            vulcanApiClient = apiClient,
            eduVulcanAuthenticator = EduVulcanWebAuthenticator(context),
            notificationSink = NoOpNotificationSink()
        )
        val baseCipher = AesGcmCredentialCipher { SecretKeySpec(ByteArray(16) { 5 }, "AES") }
        repo.credentialCipher = baseCipher

        // 1. Zapis pierwszej sesji z loginem i hasłem
        val firstSession = EduVulcanSession(
            domain = "eduvulcan.pl",
            symbol = "bydgoszcz",
            studentKey = "student-key-1",
            idDziennik = 42,
            pupilName = "Jan Kowalski",
            schoolName = "ZSE Bydgoszcz",
            className = "4TP",
            cookiesHeader = "EfebSso=initial_v1",
            loginUsername = "jan@zse.pl",
            loginPassword = "super-secret-password"
        )
        val firstRes = repo.connectEduVulcan(firstSession)
        assertTrue(firstRes.exceptionOrNull()?.stackTraceToString() ?: "no error", firstRes.isSuccess)

        // Dodajmy ocenę w lokalnej bazie Room (symulacja zapisanych ocen przed ponownym logowaniem)
        gradeDao.upsert(
            GradeEntity(
                id = "ev_1_Matematyka_1_0_5",
                subject = "Matematyka",
                value = "5",
                weight = 2.0,
                category = "Sprawdzian",
                description = null,
                teacher = null,
                dateText = "01.10.2026",
                periodNumber = 1,
                isActivePeriod = true,
                isSuperseded = false,
                apiSubjectAverage = 5.0,
                proposedGrade = null,
                finalGrade = null,
                updatedAtEpochSeconds = 1700000000L
            )
        )

        // 2. Ponowne połączenie tego samego ucznia z pustym loginem/hasłem (np. tryb "Okno przeglądarki")
        //    przy chwilowej awarii API ocen (503) — NIE może wyczyścić istniejących ocen ani loginu!
        val browserOnlyReauth = EduVulcanSession(
            domain = "eduvulcan.pl",
            symbol = "bydgoszcz",
            studentKey = "student-key-1",
            idDziennik = 42,
            pupilName = "Jan Kowalski",
            schoolName = "ZSE Bydgoszcz",
            className = "4TP",
            cookiesHeader = "EfebSso=browser_v2",
            loginUsername = "",
            loginPassword = ""
        )
        repo.connectEduVulcan(browserOnlyReauth)

        val savedAccount = repo.vulcanAccount.first()
        assertNotNull(savedAccount)
        // Zachowany login oraz zrotowane przez OkHttp ciasteczko EfebSso=rotated_cookie_v2!
        assertEquals("jan@zse.pl", savedAccount?.loginUsername)
        assertTrue(savedAccount?.cookiesHeader?.contains("EfebSso=rotated_cookie_v2") == true)
        // Istniejące oceny w bazie zostały zachowane mimo błędu 503 dla ocen
        assertEquals(1, gradeDao.getAll().size)

        // 3. Uszkodzenie odszyfrowania jednego niekrytycznego pola nie wysypuje całego Flow vulcanAccount
        repo.credentialCipher = object : CredentialCipher {
            override fun encrypt(value: String, purpose: String): String = baseCipher.encrypt(value, purpose)
            override fun decrypt(value: String, purpose: String): String {
                if (purpose == "encrypted_edu_login") {
                    throw GeneralSecurityException("Simulated transient keystore glitch on single key")
                }
                return baseCipher.decrypt(value, purpose)
            }
        }
        val resilientAccount = repo.vulcanAccount.first()
        assertNotNull(resilientAccount)
        assertEquals("bydgoszcz", resilientAccount?.symbol)
    }

    @Test
    fun keepAliveRotatingCookieOn401StillRenewsSessionAndRejectsLateWrite() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val http = OkHttpClient.Builder().addInterceptor(chattyDiaryInterceptor()).build()
        val api = object : VulcanApiClient(http) {
            override fun pingEduVulcanContext(account: VulcanAccount): Result<String> {
                updateCachedCookies(account, "EfebSso=rejected")
                return Result.failure(EduVulcanSessionExpiredException("HTTP 401"))
            }

            override fun tryRefreshViaSso(account: VulcanAccount) = Result.success("EfebSso=renewed")
        }
        val repo = newRepo(context, http, api)
        repo.connectEduVulcan(session("EfebSso=old")).getOrThrow()
        repo.keepAliveEduVulcanSession()
        assertEquals("EfebSso=renewed", repo.vulcanAccount.first()?.cookiesHeader)
        repo.updateEduVulcanCookies("EfebSso=rejected")
        assertEquals("EfebSso=renewed", repo.vulcanAccount.first()?.cookiesHeader)
    }

    @Test
    fun failedSsoPreservesNetworkErrorAfterUnauthorizedResponse() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(401).message("Unauthorized").body("".toResponseBody()).build()
        }.build()
        val api = object : VulcanApiClient(http) {
            override fun tryRefreshViaSso(account: VulcanAccount): Result<String> =
                Result.failure(IOException("HTTP 503"))
        }
        val repo = newRepo(context, http, api)
        repo.connectEduVulcan(session("EfebSso=old")).getOrThrow()
        assertEquals("HTTP 503", repo.lastSyncError.first())
        assertEquals("HTTP 503", runCatching { repo.keepAliveEduVulcanSession() }.exceptionOrNull()?.message)
    }

    @Test
    fun expiredSsoRequiresSignInAfterRestartUntilReconnected() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val expired = AtomicBoolean(false)
        val diary = chattyDiaryInterceptor()
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            if (!expired.get()) return@addInterceptor diary.intercept(chain)
            val response = Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
            if (chain.request().url.encodedPath == "/logowanie") {
                response.code(200).message("OK")
                    .body("""<form><input name="UserName"><input name="Password"></form>""".toResponseBody()).build()
            } else {
                response.code(302).message("Found").header("Location", "https://eduvulcan.pl/logowanie")
                    .body("".toResponseBody()).build()
            }
        }.build()
        val repo = newRepo(context, http, VulcanApiClient(http))
        repo.connectEduVulcan(session("EfebSso=initial")).getOrThrow()
        assertFalse(repo.eduVulcanReauthRequired.first())
        expired.set(true)
        assertTrue(repo.sync().exceptionOrNull() is EduVulcanSessionExpiredException)
        val restarted = newRepo(context, http, VulcanApiClient(http))
        assertTrue(restarted.eduVulcanReauthRequired.first())
        assertNotNull(restarted.vulcanAccount.first())
        expired.set(false)
        restarted.connectEduVulcan(session("EfebSso=fresh")).getOrThrow()
        assertFalse(restarted.eduVulcanReauthRequired.first())
    }

    @Test
    fun interruptedSsoPreservesRotatedCookieForRetryAfterProcessDeath() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val phase = AtomicInteger(0)
        val diary = chattyDiaryInterceptor()
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val response = Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .body("".toResponseBody())
            when {
                phase.get() == 0 -> diary.intercept(chain)
                phase.get() == 2 && request.url.host == "eduvulcan.pl" -> {
                    assertEquals("portal=new", request.header("Cookie"))
                    response.code(302).message("Found")
                        .header("Location", "https://uczen.eduvulcan.pl/bydgoszcz/App").build()
                }
                phase.get() == 2 && request.url.encodedPath.endsWith("/App") ->
                    response.code(200).message("OK")
                        .addHeader("Set-Cookie", "diary=renewed; Path=/bydgoszcz; Secure; HttpOnly").build()
                phase.get() == 2 && request.header("Cookie") == "diary=renewed" -> diary.intercept(chain)
                request.url.host == "eduvulcan.pl" -> response.code(503).message("Unavailable")
                    .addHeader("Set-Cookie", "portal=new; Path=/; Secure; HttpOnly").build()
                else -> response.code(401).message("Unauthorized").build()
            }
        }.build()
        val repo = newRepo(context, http, VulcanApiClient(http))
        repo.connectEduVulcan(session("@scope=eduvulcan.pl|/|1; portal=old")).getOrThrow()
        phase.set(1)
        val error = runCatching { repo.keepAliveEduVulcanSession() }.exceptionOrNull()
        assertTrue(error is IOException && error !is EduVulcanSessionExpiredException)
        val restarted = newRepo(context, http, VulcanApiClient(http))
        assertFalse(restarted.eduVulcanReauthRequired.first())
        assertTrue(restarted.vulcanAccount.first()!!.cookiesHeader.contains("portal=new"))
        phase.set(2)
        restarted.sync().getOrThrow()
        val saved = restarted.vulcanAccount.first()!!.cookiesHeader
        assertTrue(saved.contains("diary=renewed"))
        assertTrue(saved.contains("portal=new"))
        assertFalse(restarted.eduVulcanReauthRequired.first())
    }

    @Test
    fun serverDeletingLastCookieDoesNotCountAsSuccessfulRefresh() = runBlocking {
        val http = OkHttpClient.Builder().addInterceptor(chattyDiaryInterceptor()).build()
        val api = VulcanApiClient(http)
        val repo = newRepo(ApplicationProvider.getApplicationContext(), http, api)
        val account = repo.connectEduVulcan(session("EfebSso=initial")).getOrThrow()
        api.updateCachedCookies(account, "@scope=empty")

        val result = repo.refreshEduVulcanSession(account.cookiesHeader)

        assertTrue(result.exceptionOrNull() is EduVulcanSessionExpiredException)
        assertTrue(repo.eduVulcanReauthRequired.first())
        assertEquals("@scope=empty", repo.vulcanAccount.first()!!.cookiesHeader)
    }

    @Test
    fun diaryRejectingRenewedSessionDoesNotLeaveAccountConnected() = runBlocking {
        val refused = AtomicBoolean(false)
        val diary = chattyDiaryInterceptor()
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            if (!refused.get() || req.url.host == "eduvulcan.pl" || req.url.encodedPath.endsWith("/api/Context")) {
                diary.intercept(chain)
            } else {
                Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(401)
                    .message("Unauthorized").body("".toResponseBody()).build()
            }
        }.build()
        val repo = newRepo(ApplicationProvider.getApplicationContext(), http, VulcanApiClient(http))
        repo.connectEduVulcan(session("EfebSso=initial")).getOrThrow()
        refused.set(true)
        assertTrue(repo.sync().exceptionOrNull() is EduVulcanSessionExpiredException)
        assertTrue(repo.eduVulcanReauthRequired.first())
        refused.set(false)
        repo.sync().getOrThrow()
        assertFalse(repo.eduVulcanReauthRequired.first())
    }

    @Test
    fun concurrentSessionRefreshPerformsSingleSsoRefresh() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val okHttp = OkHttpClient.Builder().addInterceptor(chattyDiaryInterceptor()).build()
        val ssoCalls = AtomicInteger()

        class CountingClient(okHttp: OkHttpClient) : VulcanApiClient(okHttp) {
            override fun tryRefreshViaSso(account: VulcanAccount): Result<String> {
                ssoCalls.incrementAndGet()
                Thread.sleep(50)
                return Result.success("EfebSso=fresh_v2")
            }
        }

        val repo = newRepo(context, okHttp, CountingClient(okHttp))
        val connect = repo.connectEduVulcan(session("EfebSso=old_v1"))
        assertTrue(connect.exceptionOrNull()?.stackTraceToString() ?: "no error", connect.isSuccess)

        val results = listOf(
            async(Dispatchers.IO) { repo.refreshEduVulcanSession("EfebSso=old_v1") },
            async(Dispatchers.IO) { repo.refreshEduVulcanSession("EfebSso=old_v1") }
        ).awaitAll()

        assertTrue(results.all { it.isSuccess })
        assertEquals("only one SSO refresh must reach the network", 1, ssoCalls.get())
    }

    @Test
    fun networkFailureDuringSyncKeepsCachedGradesAndReturnsError() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val failAll = AtomicBoolean(false)
        val base = chattyDiaryInterceptor()
        val okHttp = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                if (failAll.get()) throw IOException("timeout")
                base.intercept(chain)
            })
            .build()
        val gradeDao = FakeGradeDao()
        val repo = newRepo(context, okHttp, VulcanApiClient(okHttp), gradeDao = gradeDao)
        assertTrue(repo.connectEduVulcan(session("EfebSso=old_v1")).isSuccess)
        gradeDao.upsert(
            GradeEntity(
                id = "ev_1_Matematyka_1_0_5",
                subject = "Matematyka",
                value = "5",
                weight = 2.0,
                category = "Sprawdzian",
                description = null,
                teacher = null,
                dateText = "01.10.2026",
                periodNumber = 1,
                isActivePeriod = true,
                isSuperseded = false,
                apiSubjectAverage = 5.0,
                proposedGrade = null,
                finalGrade = null,
                updatedAtEpochSeconds = 1700000000L
            )
        )

        failAll.set(true)
        val res = repo.sync()

        assertFalse(res.isSuccess)
        assertEquals("cached grades must survive a network failure", 1, gradeDao.getAll().size)
        assertEquals("bydgoszcz", repo.vulcanAccount.first()?.symbol)
    }

    @Test
    fun failedEventsEndpointDoesNotWipeStoredEventsWhenGradesSucceed() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val failEvents = AtomicBoolean(false)
        val jsonType = "application/json; charset=utf-8".toMediaType()
        val okHttp = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            val req = chain.request()
            val path = req.url.encodedPath
            val code = if (failEvents.get() && path.endsWith("/api/SprawdzianyZadaniaDomowe")) 500 else 200
            val body = when {
                path.endsWith("/api/Context") ->
                    """{"uczniowie":[{"key":"student-key-1","idDziennik":42,"uczen":"Jan Kowalski"}]}"""
                else -> "[]"
            }
            Response.Builder()
                .request(req).protocol(Protocol.HTTP_1_1).code(code).message("OK")
                .body(body.toResponseBody(jsonType))
                .build()
        }).build()
        val eventDao = FakeSchoolEventDao()
        val repo = newRepo(context, okHttp, VulcanApiClient(okHttp), eventDao = eventDao)
        assertTrue(repo.connectEduVulcan(session("EfebSso=old_v1")).isSuccess)

        val today = LocalDate.now().toEpochDay()
        eventDao.upsertAll(listOf(
            SchoolEventEntity(
                id = "vulcan_exam_1",
                title = "Sprawdzian",
                description = null,
                eventType = "EXAM",
                subject = "Matematyka",
                dateEpochDay = today + 3,
                timeFrom = null,
                timeTo = null,
                location = null,
                rawSummary = "Sprawdzian"
            )
        ))

        failEvents.set(true)
        val res = repo.sync()

        assertTrue(res.exceptionOrNull()?.stackTraceToString() ?: "no error", res.isSuccess)
        assertEquals("stored events must survive a failed events fetch", 1, eventDao.getForRange(today, today + 30).size)
        assertEquals(
            "Nie udało się odświeżyć sprawdzianów z eduVULCAN.",
            repo.lastSyncError.first()
        )
    }

    private fun session(cookies: String) = EduVulcanSession(
        domain = "eduvulcan.pl",
        symbol = "bydgoszcz",
        studentKey = "student-key-1",
        idDziennik = 42,
        pupilName = "Jan Kowalski",
        schoolName = "ZSE Bydgoszcz",
        className = "4TP",
        cookiesHeader = cookies,
        loginUsername = "jan@zse.pl",
        loginPassword = "super-secret-password"
    )

    private fun newRepo(
        context: Context,
        okHttp: OkHttpClient,
        apiClient: VulcanApiClient,
        gradeDao: FakeGradeDao = FakeGradeDao(),
        eventDao: FakeSchoolEventDao = FakeSchoolEventDao()
    ): CalendarRepositoryImpl = CalendarRepositoryImpl(
        context = context,
        schoolEventDao = eventDao,
        attendanceDao = FakeAttendanceDao(),
        gradeDao = gradeDao,
        okHttp = okHttp,
        vulcanApiClient = apiClient,
        eduVulcanAuthenticator = EduVulcanWebAuthenticator(context),
        notificationSink = NoOpNotificationSink()
    ).also { repo ->
        repo.credentialCipher = AesGcmCredentialCipher { SecretKeySpec(ByteArray(16) { 5 }, "AES") }
    }

    private fun chattyDiaryInterceptor(): Interceptor {
        val jsonType = "application/json; charset=utf-8".toMediaType()
        return Interceptor { chain ->
            val req = chain.request()
            val body = when {
                req.url.encodedPath.endsWith("/api/Context") ->
                    """{"uczniowie":[{"key":"student-key-1","idDziennik":42,"uczen":"Jan Kowalski"}]}"""
                else -> "[]"
            }
            Response.Builder()
                .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(body.toResponseBody(jsonType))
                .build()
        }
    }
}
