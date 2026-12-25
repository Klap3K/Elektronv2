package pl.zse.bydgoszcz.elektron.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.data.local.AttendanceDao
import pl.zse.bydgoszcz.elektron.data.local.AttendanceEntity
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.EduVulcanSessionExpiredException
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.VulcanApiClient
import pl.zse.bydgoszcz.elektron.domain.model.EduVulcanSession
import pl.zse.bydgoszcz.elektron.domain.model.SchoolEvent
import pl.zse.bydgoszcz.elektron.domain.model.VulcanAccount
import pl.zse.bydgoszcz.elektron.domain.model.VulcanRegistrationInput
import pl.zse.bydgoszcz.elektron.domain.repository.CalendarRepository
import pl.zse.bydgoszcz.elektron.testutil.FakeSettings
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AttendanceRepositoryImplTest {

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

    private class FakeCalendarRepo(
        initialAccount: VulcanAccount?,
        var refreshResult: Result<VulcanAccount>
    ) : CalendarRepository {
        val accountFlow = MutableStateFlow(initialAccount)
        var refreshCalls = 0
        var updatedCookies: String? = null

        override val calendarUrl: Flow<String?> = flowOf(null)
        override suspend fun setCalendarUrl(url: String?) {}
        override val lastSyncEpochSeconds: Flow<Long?> = flowOf(null)
        override val lastSyncError: Flow<String?> = flowOf(null)
        override fun observeEventsForDate(date: LocalDate): Flow<List<SchoolEvent>> = flowOf(emptyList())
        override fun observeEventsForRange(from: LocalDate, to: LocalDate): Flow<List<SchoolEvent>> = flowOf(emptyList())
        override fun observeUpcomingEvents(limit: Int): Flow<List<SchoolEvent>> = flowOf(emptyList())
        override val vulcanAccount: Flow<VulcanAccount?> = accountFlow
        override suspend fun connectEduVulcan(session: EduVulcanSession): Result<VulcanAccount> = Result.failure(UnsupportedOperationException())
        override suspend fun loginEduVulcanWithPassword(username: String, password: String): Result<VulcanAccount> = Result.failure(UnsupportedOperationException())

        override suspend fun refreshEduVulcanSession(): Result<VulcanAccount> {
            refreshCalls++
            return refreshResult
        }

        override suspend fun updateEduVulcanCookies(cookiesHeader: String) {
            updatedCookies = cookiesHeader
            accountFlow.value = accountFlow.value?.copy(cookiesHeader = cookiesHeader)
        }

        override suspend fun registerVulcan(input: VulcanRegistrationInput): Result<VulcanAccount> = Result.failure(UnsupportedOperationException())
        override suspend fun clearVulcanAccount() {}
        override suspend fun sync(): Result<Int> = Result.success(0)
        override suspend fun clear() {}
    }

    private fun testAccount(cookies: String) = VulcanAccount(
        pupilId = 10,
        studentKey = "student-key",
        symbol = "bydgoszcz",
        domain = "eduvulcan.pl",
        pupilName = "Jan Kowalski",
        schoolName = "ZSE",
        restUrl = "https://uczen.eduvulcan.pl/bydgoszcz",
        isEduVulcan = true,
        cookiesHeader = cookies
    )

    @Test
    fun syncRefreshesExpiredEduVulcanSessionAndPersistsRotatedCookies() = runTest {
        val initialAcc = testAccount("EfebSso=expired")
        val refreshedAcc = testAccount("EfebSso=fresh_session")

        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val cookie = req.header("Cookie").orEmpty()
                val path = req.url.encodedPath
                val jsonType = "application/json; charset=utf-8".toMediaType()

                if (cookie.contains("EfebSso=expired")) {
                    return@Interceptor Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(401).message("Unauthorized")
                        .body("".toResponseBody(jsonType))
                        .build()
                }
                when {
                    path.endsWith("/api/Context") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .addHeader("Set-Cookie", "EfebSso=rotated_after_att; Path=/")
                        .body("""{"uczniowie":[{"key":"student-key","idDziennik":10}]}""".toResponseBody(jsonType))
                        .build()
                    path.endsWith("/api/Przedmioty") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body("""[{"id":1,"nazwa":"Matematyka"}]""".toResponseBody(jsonType))
                        .build()
                    path.endsWith("/api/FrekwencjaStatystyki") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body("""{"statystyki":[{"kategoriaFrekwencji":1,"razem":20},{"kategoriaFrekwencji":2,"razem":2}]}""".toResponseBody(jsonType))
                        .build()
                    else -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(404).message("Not Found")
                        .body("".toResponseBody(jsonType))
                        .build()
                }
            })
            .build()

        val dao = FakeAttendanceDao()
        val calendarRepo = FakeCalendarRepo(initialAcc, Result.success(refreshedAcc))
        val repo = AttendanceRepositoryImpl(
            dao = dao,
            calendarRepository = calendarRepo,
            vulcanApiClient = VulcanApiClient(client),
            settingsRepository = FakeSettings()
        )

        val result = repo.sync()

        assertTrue(result.isSuccess)
        assertEquals(1, result.getOrThrow())
        assertEquals(1, calendarRepo.refreshCalls)
        assertTrue(calendarRepo.updatedCookies?.contains("EfebSso=rotated_after_att") == true)
        val saved = dao.getAll().first()
        assertEquals(1, saved.size)
        assertEquals("Matematyka", saved.first().subject)
        assertEquals(20, saved.first().presentHours)
        assertEquals(2, saved.first().absentHours)
    }

    @Test
    fun syncDoesNotInsertDemoDataWhenConnectedEduVulcanSessionFailsToRefresh() = runTest {
        val initialAcc = testAccount("EfebSso=expired")
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(401).message("Unauthorized")
                    .body("".toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()

        val dao = FakeAttendanceDao()
        val calendarRepo = FakeCalendarRepo(
            initialAcc,
            Result.failure(EduVulcanSessionExpiredException("Wymagane ponowne logowanie"))
        )
        val repo = AttendanceRepositoryImpl(
            dao = dao,
            calendarRepository = calendarRepo,
            vulcanApiClient = VulcanApiClient(client),
            settingsRepository = FakeSettings()
        )

        val result = repo.sync()

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is EduVulcanSessionExpiredException)
        assertEquals(0, dao.getAll().first().size)
    }

    @Test
    fun syncWithoutEduVulcanAccountDoesNotSeedDemoData() = runTest {
        val dao = FakeAttendanceDao()
        val calendarRepo = FakeCalendarRepo(
            initialAccount = null,
            refreshResult = Result.failure(EduVulcanSessionExpiredException("Brak konta"))
        )
        val repo = AttendanceRepositoryImpl(
            dao = dao,
            calendarRepository = calendarRepo,
            vulcanApiClient = VulcanApiClient(OkHttpClient()),
            settingsRepository = FakeSettings()
        )

        val result = repo.sync()

        assertTrue(result.isSuccess)
        assertEquals(0, result.getOrThrow())
        assertEquals(0, dao.getAll().first().size)
    }

    @Test
    fun partialDownloadUpdatesFetchedSubjectsAndKeepsTheRest() = runTest {
        val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            val req = chain.request()
            val path = req.url.encodedPath
            val (code, body) = when {
                path.endsWith("/api/Context") -> 200 to """{"uczniowie":[{"key":"student-key","idDziennik":10}]}"""
                path.endsWith("/api/Przedmioty") -> 200 to """[{"id":1,"nazwa":"Matematyka"},{"id":2,"nazwa":"Fizyka"}]"""
                path.endsWith("/api/FrekwencjaStatystyki") && req.url.queryParameter("idPrzedmiot") == "1" ->
                    200 to """{"statystyki":[{"kategoriaFrekwencji":1,"razem":20}]}"""
                path.endsWith("/api/FrekwencjaStatystyki") -> 429 to ""
                else -> 404 to ""
            }
            Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(code).message("x")
                .body(body.toResponseBody("application/json; charset=utf-8".toMediaType())).build()
        }).build()
        val account = testAccount("EfebSso=fresh")
        val dao = FakeAttendanceDao().apply {
            upsertAll(listOf(
                AttendanceEntity("Matematyka", 5, 0, 0, 0, 0, 1L),
                AttendanceEntity("Fizyka", 7, 1, 0, 0, 0, 1L)
            ))
        }
        val repo = AttendanceRepositoryImpl(
            dao = dao,
            calendarRepository = FakeCalendarRepo(account, Result.success(account)),
            vulcanApiClient = VulcanApiClient(client),
            settingsRepository = FakeSettings()
        )

        assertTrue(repo.sync().isFailure)
        assertEquals(mapOf("Matematyka" to 20, "Fizyka" to 7), dao.getAll().first().associate { it.subject to it.presentHours })
    }
}
