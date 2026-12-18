package pl.zse.bydgoszcz.elektron.presentation.grades

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.EduVulcanSessionExpiredException
import pl.zse.bydgoszcz.elektron.domain.model.EduVulcanSession
import pl.zse.bydgoszcz.elektron.domain.model.SchoolEvent
import pl.zse.bydgoszcz.elektron.domain.model.StudentGrade
import pl.zse.bydgoszcz.elektron.domain.model.VulcanAccount
import pl.zse.bydgoszcz.elektron.domain.model.VulcanRegistrationInput
import pl.zse.bydgoszcz.elektron.domain.repository.CalendarRepository
import pl.zse.bydgoszcz.elektron.domain.repository.GradeRepository
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class GradesViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    internal class FakeGradeRepository : GradeRepository {
        val gradesFlow = MutableStateFlow<List<StudentGrade>>(emptyList())
        var syncResult: Result<Int> = Result.success(0)

        override val grades: Flow<List<StudentGrade>> = gradesFlow

        override suspend fun syncFromEduVulcan(account: VulcanAccount): Result<Int> = syncResult
        override suspend fun upsertGrade(grade: StudentGrade) {}
        override suspend fun deleteGrade(id: String) {}
        override suspend fun clearGrades() {}
    }

    internal class FakeCalendarRepo : CalendarRepository {
        val accountFlow = MutableStateFlow<VulcanAccount?>(null)
        var syncResult: Result<Int> = Result.failure(EduVulcanSessionExpiredException("Brak sesji"))
        var connectResult: Result<VulcanAccount> = Result.success(createTestAccount())

        override val calendarUrl: Flow<String?> = flowOf(null)
        override suspend fun setCalendarUrl(url: String?) {}
        override val lastSyncEpochSeconds: Flow<Long?> = flowOf(null)
        val lastSyncErrorFlow = MutableStateFlow<String?>(null)
        override val lastSyncError: Flow<String?> = lastSyncErrorFlow
        override fun observeEventsForDate(date: LocalDate): Flow<List<SchoolEvent>> = flowOf(emptyList())
        override fun observeEventsForRange(from: LocalDate, to: LocalDate): Flow<List<SchoolEvent>> = flowOf(emptyList())
        override fun observeUpcomingEvents(limit: Int): Flow<List<SchoolEvent>> = flowOf(emptyList())
        override val vulcanAccount: Flow<VulcanAccount?> = accountFlow
        override suspend fun connectEduVulcan(session: EduVulcanSession): Result<VulcanAccount> = connectResult
        override suspend fun loginEduVulcanWithPassword(username: String, password: String): Result<VulcanAccount> = Result.success(createTestAccount())
        override suspend fun refreshEduVulcanSession(): Result<VulcanAccount> = Result.success(createTestAccount())
        override suspend fun registerVulcan(input: VulcanRegistrationInput): Result<VulcanAccount> = Result.success(createTestAccount())
        override suspend fun clearVulcanAccount() {}
        override suspend fun sync(): Result<Int> = syncResult
        override suspend fun clear() {}
    }

    companion object {
        fun createTestAccount(): VulcanAccount = VulcanAccount(
            pupilId = 100,
            token = "token",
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

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun needsEduVulcanReauthSetToTrueWhenSyncFailsWithSessionExpired() = runTest(testDispatcher) {
        val gradeRepo = FakeGradeRepository()
        val calendarRepo = FakeCalendarRepo()
        calendarRepo.accountFlow.value = createTestAccount()
        calendarRepo.syncResult = Result.failure(EduVulcanSessionExpiredException("Sesja wygasła"))
        gradeRepo.syncResult = Result.failure(EduVulcanSessionExpiredException("Sesja wygasła"))

        val viewModel = GradesViewModel(gradeRepo, calendarRepo)

        assertFalse(viewModel.needsEduVulcanReauth.value)

        viewModel.importFromEduVulcan()
        advanceUntilIdle()

        assertTrue(viewModel.needsEduVulcanReauth.value)

        // Gdy użytkownik połączy sesję ponownie, needsEduVulcanReauth powinno wrócić do false
        val session = EduVulcanSession(
            domain = "eduvulcan.pl",
            symbol = "bydgoszcz",
            studentKey = "student_key",
            idDziennik = 100,
            pupilName = "Jan Kowalski",
            schoolName = "ZSE Bydgoszcz",
            className = "4TP",
            cookiesHeader = "cookie=val",
            loginUsername = "user@test.pl",
            loginPassword = "secret_password"
        )
        viewModel.connectAndImportEduVulcan(session)
        advanceUntilIdle()

        assertFalse(viewModel.needsEduVulcanReauth.value)
    }

    @Test
    fun needsEduVulcanReauthSetWhenCalendarSyncSucceedsViaIcalButEduVulcanSessionExpired() = runTest(testDispatcher) {
        val gradeRepo = FakeGradeRepository()
        val calendarRepo = FakeCalendarRepo()
        calendarRepo.accountFlow.value = createTestAccount()
        calendarRepo.syncResult = Result.success(5)
        calendarRepo.lastSyncErrorFlow.value = "Sesja eduVULCAN wygasła – zaloguj się ponownie."

        val viewModel = GradesViewModel(gradeRepo, calendarRepo)
        viewModel.importFromEduVulcan()
        advanceUntilIdle()

        assertTrue(viewModel.needsEduVulcanReauth.value)
    }

    @Test
    fun partialSyncShowsWarningWithoutRequestingLogin() = runTest(testDispatcher) {
        val calendar = FakeCalendarRepo()
        calendar.accountFlow.value = createTestAccount()
        calendar.syncResult = Result.success(1)
        calendar.lastSyncErrorFlow.value = "Częściowa synchronizacja z eduVULCAN."
        val viewModel = GradesViewModel(FakeGradeRepository(), calendar)
        viewModel.importFromEduVulcan()
        advanceUntilIdle()
        assertFalse(viewModel.needsEduVulcanReauth.value)
        assertTrue(viewModel.statusMessage.value == calendar.lastSyncErrorFlow.value)
    }

    @Test
    fun connectAndImportSetsReauthOnFailureResult() = runTest(testDispatcher) {
        val gradeRepo = FakeGradeRepository()
        val calendarRepo = FakeCalendarRepo()
        calendarRepo.connectResult = Result.failure(EduVulcanSessionExpiredException("Sesja wygasła"))

        val viewModel = GradesViewModel(gradeRepo, calendarRepo)
        val session = EduVulcanSession(
            domain = "eduvulcan.pl",
            symbol = "bydgoszcz",
            studentKey = "student_key",
            idDziennik = 100,
            pupilName = "Jan Kowalski",
            schoolName = "ZSE Bydgoszcz",
            className = "4TP",
            cookiesHeader = "cookie=val"
        )
        viewModel.connectAndImportEduVulcan(session)
        advanceUntilIdle()

        assertTrue(viewModel.needsEduVulcanReauth.value)
    }
}
