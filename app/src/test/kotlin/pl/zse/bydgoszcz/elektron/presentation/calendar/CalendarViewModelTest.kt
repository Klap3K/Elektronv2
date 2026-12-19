package pl.zse.bydgoszcz.elektron.presentation.calendar

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.EduVulcanSessionExpiredException
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun confirmedExpiryReplacesToastWithPersistentStateUntilLogout() = runTest(dispatcher) {
        val repo = FakeCalendarRepository()
        repo.onSync = {
            repo.eduVulcanReauthRequired.value = true
            Result.failure(EduVulcanSessionExpiredException("HTTP 401"))
        }
        val model = CalendarViewModel(repo)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            model.eduVulcanReauthRequired.collect {}
        }

        model.sync()
        advanceUntilIdle()

        assertTrue(model.eduVulcanReauthRequired.value)
        assertNull(model.userMessage.value)

        model.clearVulcanAccount()
        advanceUntilIdle()

        assertFalse(model.eduVulcanReauthRequired.value)
    }

    @Test
    fun successfulIcalFallbackDoesNotReportFullSuccessWhileReauthenticationIsRequired() = runTest(dispatcher) {
        val repo = FakeCalendarRepository().apply {
            eduVulcanReauthRequired.value = true
            onSync = { Result.success(3) }
        }
        val model = CalendarViewModel(repo)

        model.sync()
        advanceUntilIdle()

        assertNull(model.userMessage.value)
    }

    @Test
    fun temporaryFailureShowsGenericFeedback() = runTest(dispatcher) {
        val repo = FakeCalendarRepository().apply {
            onSync = { Result.failure(IOException("Brak dostępu do serwera sesji.")) }
        }
        val model = CalendarViewModel(repo)

        model.sync()
        advanceUntilIdle()

        assertEquals("Synchronizacja nieudana. Spróbuj ponownie.", model.userMessage.value)
    }
}
