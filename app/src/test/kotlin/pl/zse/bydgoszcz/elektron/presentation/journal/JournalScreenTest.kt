package pl.zse.bydgoszcz.elektron.presentation.journal

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.data.remote.vulcan.EduVulcanSessionExpiredException
import pl.zse.bydgoszcz.elektron.domain.model.OverallAttendance
import pl.zse.bydgoszcz.elektron.domain.model.StudentGrade
import pl.zse.bydgoszcz.elektron.domain.model.SubjectAttendance
import pl.zse.bydgoszcz.elektron.domain.repository.AttendanceRepository
import pl.zse.bydgoszcz.elektron.presentation.attendance.AttendanceViewModel
import pl.zse.bydgoszcz.elektron.presentation.calendar.CalendarViewModel
import pl.zse.bydgoszcz.elektron.presentation.calendar.EDU_VULCAN_SESSION_EXPIRED
import pl.zse.bydgoszcz.elektron.presentation.calendar.EDU_VULCAN_SIGN_IN_AGAIN
import pl.zse.bydgoszcz.elektron.presentation.calendar.FakeCalendarRepository
import pl.zse.bydgoszcz.elektron.presentation.grades.GradesViewModel
import pl.zse.bydgoszcz.elektron.presentation.grades.GradesViewModelTest.FakeGradeRepository
import pl.zse.bydgoszcz.elektron.testutil.FakeSettings

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
class JournalScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    @Config(qualifiers = "w320dp-h640dp")
    fun narrowJournalKeepsEveryTabVisibleWithoutSwiping() {
        val active = mutableStateOf(JournalTab.GRADES)
        compose.setContent {
            MaterialTheme { JournalTabs(active.value) { active.value = it } }
        }
        val bounds = JournalTab.entries.map { tab ->
            val node = compose.onNodeWithText(tab.label).assertIsDisplayed()
            node.performClick().assertIsSelected()
            node.getUnclippedBoundsInRoot()
        }
        assertTrue(bounds.all { it.left >= 0.dp && it.right <= 320.dp && it.bottom - it.top >= 48.dp })
        assertTrue(bounds[0].right < bounds[1].left && bounds[2].right < bounds[3].left)
        assertTrue(bounds[0].bottom < bounds[2].top)
    }

    @Test
    fun attendanceSyncReportsExpiredSessionAcrossTabsAndKeepsCachedGradesVisible() {
        val calendar = FakeCalendarRepository().apply {
            onSync = {
                eduVulcanReauthRequired.value = true
                Result.failure(EduVulcanSessionExpiredException("HTTP 401"))
            }
        }
        val grades = FakeGradeRepository().apply {
            gradesFlow.value = listOf(StudentGrade("a", "Matematyka", "4"))
        }
        var fallbackCalls = 0
        val attendance = object : AttendanceRepository {
            override fun observeAll() = flowOf(emptyList<SubjectAttendance>())
            override fun observeOverall() = flowOf(OverallAttendance(emptyList(), 0, 0, 0, 0, 0))
            override suspend fun sync(): Result<Int> {
                fallbackCalls++
                return Result.success(0)
            }
            override suspend fun saveStats(stats: List<SubjectAttendance>) {}
            override suspend fun clear() {}
        }
        val calendarModel = CalendarViewModel(calendar)
        val gradesModel = GradesViewModel(grades, calendar)
        val attendanceModel = AttendanceViewModel(attendance, calendar, FakeSettings())

        compose.setContent {
            MaterialTheme {
                JournalScreen(
                    initialTab = JournalTab.ATTENDANCE,
                    gradesViewModel = gradesModel,
                    attendanceViewModel = attendanceModel,
                    calendarViewModel = calendarModel
                )
            }
        }

        compose.onNodeWithText("Synchronizuj").performClick()
        compose.onNodeWithText(EDU_VULCAN_SESSION_EXPIRED, substring = true).assertExists()
        compose.onNodeWithText(EDU_VULCAN_SIGN_IN_AGAIN).assertExists()
        compose.onNodeWithText("Odnów sesję eduVULCAN").assertDoesNotExist()
        assertEquals(0, fallbackCalls)

        compose.onNodeWithText("Oceny").performClick()
        compose.onNodeWithText("Matematyka").assertExists()
        compose.onNodeWithText(EDU_VULCAN_SIGN_IN_AGAIN).assertExists()

        compose.onNodeWithText("Sprawdziany").performClick()
        compose.onNodeWithText(EDU_VULCAN_SIGN_IN_AGAIN).assertExists()

        compose.onNodeWithText("Wiadomości").performClick()
        compose.onNodeWithText(EDU_VULCAN_SIGN_IN_AGAIN).assertExists()
        compose.onNodeWithText("Konto eduVULCAN jest aktywne").assertDoesNotExist()

        compose.runOnIdle { calendar.eduVulcanReauthRequired.value = false }
        compose.onNodeWithText(EDU_VULCAN_SIGN_IN_AGAIN).assertDoesNotExist()
        compose.onNodeWithText("Synchronizuj").assertExists()
    }
}
