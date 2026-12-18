package pl.zse.bydgoszcz.elektron.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zse.bydgoszcz.elektron.data.local.GradeDao
import pl.zse.bydgoszcz.elektron.data.local.GradeEntity
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.EduVulcanSessionExpiredException
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.VulcanApiClient
import pl.zse.bydgoszcz.elektron.domain.model.EduVulcanSession
import pl.zse.bydgoszcz.elektron.domain.model.SchoolEvent
import pl.zse.bydgoszcz.elektron.domain.model.StudentGrade
import pl.zse.bydgoszcz.elektron.domain.model.VulcanAccount
import pl.zse.bydgoszcz.elektron.domain.model.VulcanRegistrationInput
import pl.zse.bydgoszcz.elektron.domain.repository.CalendarRepository
import java.time.LocalDate
import javax.inject.Provider

class GradeRepositoryImplTest {

    private class FakeGradeDao : GradeDao {
        private val list = mutableListOf<GradeEntity>()
        private val flow = MutableStateFlow<List<GradeEntity>>(emptyList())

        override fun observeAll(): Flow<List<GradeEntity>> = flow

        override suspend fun getAll(): List<GradeEntity> = list.toList()

        override suspend fun upsertAll(grades: List<GradeEntity>) {
            list.removeAll { existing -> grades.any { it.id == existing.id } }
            list.addAll(grades)
            flow.value = list.toList()
        }

        override suspend fun upsert(grade: GradeEntity) {
            list.removeAll { it.id == grade.id }
            list.add(grade)
            flow.value = list.toList()
        }

        override suspend fun deleteById(id: String) {
            list.removeAll { it.id == id }
            flow.value = list.toList()
        }

        override suspend fun clear() {
            list.clear()
            flow.value = emptyList()
        }

        override suspend fun replaceAll(grades: List<GradeEntity>) {
            list.clear()
            list.addAll(grades)
            flow.value = list.toList()
        }
    }

    private class FakeCalendarRepository(
        var refreshResult: Result<VulcanAccount> = Result.failure(EduVulcanSessionExpiredException("Brak sesji")),
        initialAccount: VulcanAccount? = createTestAccount()
    ) : CalendarRepository {
        var refreshCalls = 0
        val accountFlow = MutableStateFlow(initialAccount)

        override val calendarUrl: Flow<String?> = flowOf(null)
        override suspend fun setCalendarUrl(url: String?) {}
        override val lastSyncEpochSeconds: Flow<Long?> = flowOf(null)
        override val lastSyncError: Flow<String?> = flowOf(null)
        override fun observeEventsForDate(date: LocalDate): Flow<List<SchoolEvent>> = flowOf(emptyList())
        override fun observeEventsForRange(from: LocalDate, to: LocalDate): Flow<List<SchoolEvent>> = flowOf(emptyList())
        override fun observeUpcomingEvents(limit: Int): Flow<List<SchoolEvent>> = flowOf(emptyList())
        override val vulcanAccount: Flow<VulcanAccount?> = accountFlow
        override suspend fun connectEduVulcan(session: EduVulcanSession): Result<VulcanAccount> = Result.success(createTestAccount())
        override suspend fun loginEduVulcanWithPassword(username: String, password: String): Result<VulcanAccount> = Result.success(createTestAccount())

        override suspend fun refreshEduVulcanSession(): Result<VulcanAccount> {
            refreshCalls++
            return refreshResult
        }

        override suspend fun registerVulcan(input: VulcanRegistrationInput): Result<VulcanAccount> = Result.success(createTestAccount())
        override suspend fun clearVulcanAccount() {}
        override suspend fun sync(): Result<Int> = Result.success(0)
        override suspend fun clear() {}
    }

    companion object {
        fun createTestAccount(token: String = "token_old"): VulcanAccount = VulcanAccount(
            pupilId = 100,
            token = token,
            studentKey = "student_key",
            symbol = "bydgoszcz",
            domain = "eduvulcan.pl",
            pupilName = "Jan Kowalski",
            schoolName = "ZSE Bydgoszcz",
            restUrl = "https://uczen.eduvulcan.pl/bydgoszcz",
            cookiesHeader = "cookie=val",
            loginUsername = "user@test.pl"
        )
    }

    @Test
    fun switchingPupilDuringImportDoesNotWritePreviousPupilsGrades() = runTest {
        val dao = FakeGradeDao()
        val calendar = FakeCalendarRepository()
        val api = object : VulcanApiClient(OkHttpClient()) {
            override fun fetchEduVulcanGrades(account: VulcanAccount): Result<List<StudentGrade>> {
                calendar.accountFlow.value = account.copy(studentKey = "another-pupil")
                return Result.success(listOf(StudentGrade("id", "Matematyka", "5")))
            }
        }
        val repository = GradeRepositoryImpl(dao, api, Provider { calendar })
        assertTrue(repository.syncFromEduVulcan(createTestAccount()).isFailure)
        assertTrue(dao.getAll().isEmpty())
    }

    @Test
    fun syncFromEduVulcanRefreshesSessionOnExpiredSessionAndRetries() = runTest {
        val dao = FakeGradeDao()
        val accountInitial = createTestAccount("old_token")
        val accountRefreshed = createTestAccount("refreshed_token")

        val calendarRepo = FakeCalendarRepository(Result.success(accountRefreshed))

        var callCount = 0
        val fakeApiClient = object : VulcanApiClient(OkHttpClient()) {
            override fun fetchEduVulcanGrades(account: VulcanAccount): Result<List<StudentGrade>> {
                callCount++
                return if (callCount == 1) {
                    assertEquals("old_token", account.token)
                    Result.failure(EduVulcanSessionExpiredException("Sesja wygasła"))
                } else {
                    assertEquals("refreshed_token", account.token)
                    Result.success(
                        listOf(
                            StudentGrade(
                                id = "grade_1",
                                subject = "Matematyka",
                                value = "5",
                                weight = 2.0,
                                category = "Sprawdzian",
                                description = "Funkcje",
                                teacher = "Kowalski",
                                dateText = "19.10.2026",
                                periodNumber = 1,
                                isActivePeriod = true,
                                isSuperseded = false,
                                apiSubjectAverage = 5.0,
                                proposedGrade = null,
                                finalGrade = null,
                                updatedAtEpochSeconds = 1700000000L
                            )
                        )
                    )
                }
            }
        }

        val repository = GradeRepositoryImpl(
            dao = dao,
            vulcanApiClient = fakeApiClient,
            calendarRepositoryProvider = Provider { calendarRepo }
        )

        val result = repository.syncFromEduVulcan(accountInitial)

        assertTrue(result.isSuccess)
        assertEquals(1, result.getOrThrow())
        assertEquals(1, calendarRepo.refreshCalls)
        assertEquals(2, callCount)
        assertEquals(1, dao.getAll().size)
        assertEquals("grade_1", dao.getAll().first().id)
    }

    @Test
    fun syncFromEduVulcanFailsWhenRefreshFails() = runTest {
        val dao = FakeGradeDao()
        val accountInitial = createTestAccount("old_token")
        val calendarRepo = FakeCalendarRepository(
            Result.failure(EduVulcanSessionExpiredException("Wymagane ponowne logowanie"))
        )

        var callCount = 0
        val fakeApiClient = object : VulcanApiClient(OkHttpClient()) {
            override fun fetchEduVulcanGrades(account: VulcanAccount): Result<List<StudentGrade>> {
                callCount++
                return Result.failure(EduVulcanSessionExpiredException("Sesja wygasła"))
            }
        }

        val repository = GradeRepositoryImpl(
            dao = dao,
            vulcanApiClient = fakeApiClient,
            calendarRepositoryProvider = Provider { calendarRepo }
        )

        val result = repository.syncFromEduVulcan(accountInitial)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is EduVulcanSessionExpiredException)
        assertEquals(1, calendarRepo.refreshCalls)
        assertEquals(1, callCount)
    }
}
