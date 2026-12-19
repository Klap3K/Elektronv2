package pl.zse.bydgoszcz.elektron.presentation.grades

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pl.zse.bydgoszcz.elektron.domain.model.StudentGrade
import pl.zse.bydgoszcz.elektron.presentation.calendar.FakeCalendarRepository

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp")
class GradesDialogTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun selectingSubjectOpensItsSimulator() {
        val grades = GradesViewModelTest.FakeGradeRepository()
        grades.gradesFlow.value = listOf(
            StudentGrade("a", "Biologia", "3"),
            StudentGrade("b", "Matematyka", "4")
        )
        val model = GradesViewModel(grades, FakeCalendarRepository())
        compose.setContent { MaterialTheme { GradesDialog({}, model) } }
        compose.onNodeWithText("Symulator • Wybierz przedmiot").performClick()
        compose.onNode(hasText("Matematyka") and hasAnyAncestor(isPopup())).performClick()
        compose.onNodeWithText("Symulator • Matematyka").assertExists()
        compose.onNodeWithText("+6").performScrollTo().performClick()
        assertEquals("Matematyka", model.virtualGrades.value.single().subject)
    }
}
