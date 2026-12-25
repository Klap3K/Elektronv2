package pl.zse.bydgoszcz.elektron.presentation.grades

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.EduVulcanSessionExpiredException
import pl.zse.bydgoszcz.elektron.domain.model.StudentGrade
import pl.zse.bydgoszcz.elektron.domain.model.VulcanAccount
import pl.zse.bydgoszcz.elektron.domain.repository.GradeRepository
import pl.zse.bydgoszcz.elektron.presentation.calendar.EDU_VULCAN_SYNC_WARNING
import pl.zse.bydgoszcz.elektron.presentation.calendar.FakeCalendarRepository
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class GradesViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    internal class FakeGradeRepository : GradeRepository {
        val gradesFlow = MutableStateFlow<List<StudentGrade>>(emptyList())
        var syncResult: Result<Int> = Result.success(0)
        var syncCalls = 0

        override val grades: Flow<List<StudentGrade>> = gradesFlow

        override suspend fun syncFromEduVulcan(account: VulcanAccount): Result<Int> {
            syncCalls++
            return syncResult
        }
        val upserted = mutableListOf<StudentGrade>()
        override suspend fun upsertGrade(grade: StudentGrade) { upserted += grade }
        override suspend fun deleteGrade(id: String) {}
        override suspend fun clearGrades() {}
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
    fun confirmedExpirySkipsGradeFallbackAndClearsAfterReconnection() = runTest(testDispatcher) {
        val gradeRepo = FakeGradeRepository()
        val calendar = FakeCalendarRepository()
        calendar.onSync = {
            calendar.eduVulcanReauthRequired.value = true
            Result.failure(EduVulcanSessionExpiredException("HTTP 401"))
        }
        val viewModel = GradesViewModel(gradeRepo, calendar)
        observeReauth(viewModel)

        viewModel.importFromEduVulcan()
        advanceUntilIdle()

        assertTrue(viewModel.needsEduVulcanReauth.value)
        assertEquals(0, gradeRepo.syncCalls)
        assertNull(viewModel.statusMessage.value)

        viewModel.connectAndImportEduVulcan(FakeCalendarRepository.session)
        advanceUntilIdle()

        assertFalse(viewModel.needsEduVulcanReauth.value)
        assertEquals(FakeCalendarRepository.session, calendar.connectedSession)
    }

    @Test
    fun confirmedExpiryOutlivesASuccessfulIcalSyncAndIsVisibleBeforeManualImport() = runTest(testDispatcher) {
        val calendar = FakeCalendarRepository()
        calendar.eduVulcanReauthRequired.value = true
        calendar.onSync = { Result.success(5) }
        val viewModel = GradesViewModel(FakeGradeRepository(), calendar)
        observeReauth(viewModel)
        advanceUntilIdle()

        assertTrue(viewModel.needsEduVulcanReauth.value)

        viewModel.importFromEduVulcan()
        advanceUntilIdle()

        assertTrue(viewModel.needsEduVulcanReauth.value)
        assertNull(viewModel.statusMessage.value)
    }

    @Test
    fun partialSyncIgnoresSessionWordingWhenReauthenticationIsUnconfirmed() = runTest(testDispatcher) {
        val calendar = FakeCalendarRepository()
        calendar.lastSyncError.value = "Nie udało się odświeżyć sesji przez błąd sieci."
        val viewModel = GradesViewModel(FakeGradeRepository(), calendar)
        observeReauth(viewModel)

        viewModel.importFromEduVulcan()
        advanceUntilIdle()

        assertFalse(viewModel.needsEduVulcanReauth.value)
        assertEquals(EDU_VULCAN_SYNC_WARNING, viewModel.statusMessage.value)
    }

    @Test
    fun networkErrorInGradeFallbackDoesNotRequestReauthentication() = runTest(testDispatcher) {
        val calendar = FakeCalendarRepository()
        calendar.onSync = { Result.failure(IOException("Awaria połączenia podczas odnowienia sesji.")) }
        val grades = FakeGradeRepository().apply {
            syncResult = Result.failure(IOException("Serwer sesji jest niedostępny."))
        }
        val viewModel = GradesViewModel(grades, calendar)
        observeReauth(viewModel)

        viewModel.importFromEduVulcan()
        advanceUntilIdle()

        assertFalse(viewModel.needsEduVulcanReauth.value)
        assertEquals(1, grades.syncCalls)
        assertEquals("Nie udało się odświeżyć ocen. Spróbuj ponownie.", viewModel.statusMessage.value)
    }

    @Test
    fun failedReconnectionKeepsConfirmedExpiry() = runTest(testDispatcher) {
        val calendar = FakeCalendarRepository()
        calendar.eduVulcanReauthRequired.value = true
        calendar.connectResult = Result.failure(IOException("Brak sieci"))
        val viewModel = GradesViewModel(FakeGradeRepository(), calendar)
        observeReauth(viewModel)

        viewModel.connectAndImportEduVulcan(FakeCalendarRepository.session)
        advanceUntilIdle()

        assertTrue(viewModel.needsEduVulcanReauth.value)
        assertEquals("Nie udało się połączyć z eduVULCAN.", viewModel.statusMessage.value)
    }

    private fun TestScope.observeReauth(viewModel: GradesViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.needsEduVulcanReauth.collect {}
        }
    }

    private fun grade(id: String, period: Int, active: Boolean, value: String = "4") =
        StudentGrade(id = id, subject = "Matematyka", value = value, periodNumber = period, isActivePeriod = active)

    @Test
    fun simulatedGradeStaysInItsPeriod() = runTest(testDispatcher) {
        val repo = FakeGradeRepository().apply { gradesFlow.value = listOf(grade("a", 1, false), grade("b", 2, true)) }
        val viewModel = GradesViewModel(repo, FakeCalendarRepository())
        listOf(viewModel.virtualGrades, viewModel.subjectSummaries, viewModel.overallSimulatedAverage).forEach { flow ->
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { flow.collect {} }
        }
        advanceUntilIdle()

        viewModel.addVirtualGrade("Matematyka", "6")
        advanceUntilIdle()
        assertEquals(1, viewModel.virtualGrades.value.size)
        assertEquals(5.0, viewModel.overallSimulatedAverage.value!!, 0.001)

        viewModel.selectPeriod(1)
        advanceUntilIdle()
        assertTrue(viewModel.virtualGrades.value.isEmpty())
        assertNull(viewModel.overallSimulatedAverage.value)

        viewModel.clearVirtualGrades()
        viewModel.selectPeriod(2)
        advanceUntilIdle()
        assertEquals("czyszczenie pierwszego semestru nie rusza drugiego", 1, viewModel.virtualGrades.value.size)
    }

    @Test
    fun simulationOfSubjectWithoutGradesIsVisibleAndCounted() = runTest(testDispatcher) {
        val repo = FakeGradeRepository().apply { gradesFlow.value = listOf(grade("a", 1, true)) }
        val viewModel = GradesViewModel(repo, FakeCalendarRepository())
        listOf(viewModel.subjectSummaries, viewModel.overallSimulatedAverage).forEach { flow ->
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { flow.collect {} }
        }
        advanceUntilIdle()

        viewModel.addVirtualGrade("Fizyka", "6")
        advanceUntilIdle()

        assertEquals(listOf("Matematyka", "Fizyka"), viewModel.subjectSummaries.value.map { it.subject })
        assertEquals(5.0, viewModel.overallSimulatedAverage.value!!, 0.001)
    }

    @Test
    fun manualGradeInPastPeriodIsNotMarkedActive() = runTest(testDispatcher) {
        val repo = FakeGradeRepository().apply { gradesFlow.value = listOf(grade("a", 1, false), grade("b", 2, true)) }
        val viewModel = GradesViewModel(repo, FakeCalendarRepository())
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.allGrades.collect {} }
        advanceUntilIdle()

        viewModel.selectPeriod(1)
        viewModel.addManualGrade("Matematyka", "5", 1.0, null, null)
        viewModel.selectPeriod(2)
        viewModel.addManualGrade("Matematyka", "5", 1.0, null, null)
        advanceUntilIdle()

        assertEquals(listOf(1 to false, 2 to true), repo.upserted.map { it.periodNumber to it.isActivePeriod })
    }
}
