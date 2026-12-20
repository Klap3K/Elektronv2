package pl.zse.bydgoszcz.elektron.presentation.timetable

import android.app.Application
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.domain.model.DayOfWeek
import pl.zse.bydgoszcz.elektron.domain.model.Lesson
import pl.zse.bydgoszcz.elektron.domain.model.LessonGroup
import pl.zse.bydgoszcz.elektron.presentation.common.MainNavigation
import pl.zse.bydgoszcz.elektron.presentation.common.theme.ElektronTheme
import pl.zse.bydgoszcz.elektron.presentation.navigation.ElektronRoutes
import java.time.LocalDate
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w320dp-h640dp")
class WeekAgendaTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun opensSelectedLessonAndAllowsReturningToAnEmptyDay() {
        val monday = LocalDate.of(2026, 10, 12)
        val tuesday = monday.plusDays(1)
        val lesson = Lesson(
            "mat", "3A", "3A", tuesday, DayOfWeek.WTOREK, 1, LocalTime.of(8, 0), LocalTime.of(8, 45),
            listOf(LessonGroup("Matematyka", null, null, null, "105", null, null, null)), null, null
        )
        val week = listOf(TimetableViewModel.DayColumn(tuesday, tuesday.dayOfWeek, listOf(lesson)))
        var selected: Lesson? = null
        compose.setContent {
            ElektronTheme(darkTheme = true) {
                WeekAgenda(week, Modifier, emptyMap(), emptyList(), {}, { selected = it }, monday, null)
            }
        }
        compose.onNodeWithText("Brak zajęć").assertIsDisplayed()
        compose.onNodeWithText("Wt").performClick()
        compose.onNodeWithText("s. 105").assertIsDisplayed()
        compose.onNodeWithText("08:00", useUnmergedTree = true).performTouchInput { click() }
        assertEquals(lesson, selected)
        selected = null
        compose.onNodeWithText("Matematyka").performClick()
        assertEquals(lesson, selected)
        compose.onNodeWithText("Pon").performClick()
        compose.onNodeWithText("Brak zajęć").assertIsDisplayed()
    }

    @Test
    fun shortViewportScrollsPastDatesAndPreservesSelection() {
        val monday = LocalDate.of(2026, 10, 12)
        val week = listOf(TimetableViewModel.DayColumn(monday, monday.dayOfWeek, emptyList()))
        var selected = monday
        compose.setContent {
            ElektronTheme {
                WeekAgenda(week, Modifier.height(105.dp), emptyMap(), emptyList(), {}, {}, monday, null) {
                    selected = it
                }
            }
        }
        compose.onNodeWithText("Pt").performClick()
        assertEquals(monday.plusDays(4), selected)
        val list = compose.onNode(hasScrollToIndexAction())
        list.performScrollToIndex(1)
        compose.onNodeWithText("Brak zajęć").assertIsDisplayed()
        list.performScrollToIndex(0)
        compose.onNodeWithText("Pt").assertIsSelected()
    }

    @Test
    fun menuRemainsAvailableWithHiddenTabs() {
        compose.setContent {
            ElektronTheme {
                MainNavigation(ElektronRoutes.DASHBOARD, false, false, {}, {}, rail = false,
                    hidden = setOf(ElektronRoutes.TIMETABLE, "menu"))
            }
        }
        compose.onNodeWithText("Plan").assertDoesNotExist()
        compose.onNodeWithText("Więcej").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w900dp-h600dp")
    fun railExposesCurrentTabAndMenu() {
        var route = ElektronRoutes.TIMETABLE
        var opened = false
        compose.setContent {
            ElektronTheme {
                MainNavigation(route, false, false, { route = it }, { opened = true }, rail = true)
            }
        }
        compose.onNodeWithText("Plan").assertIsSelected()
        compose.onNodeWithText("Dziennik").performClick()
        assertEquals(ElektronRoutes.JOURNAL, route)
        compose.onNodeWithText("Więcej").performClick()
        assertEquals(true, opened)
    }
}
