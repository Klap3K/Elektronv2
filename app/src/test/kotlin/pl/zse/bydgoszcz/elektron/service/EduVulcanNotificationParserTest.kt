package pl.zse.bydgoszcz.elektron.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class EduVulcanNotificationParserTest {

    private val posted = LocalDate.of(2026, 3, 11)

    private fun gradeValue(body: String) =
        EduVulcanNotificationParser.grade("Nowa ocena", body, posted, period = 2)?.value

    @Test
    fun percentAndTwoDigitNumbersAreNotReadAsGradeOne() {
        assertEquals("100%", gradeValue("ocena: 100%"))
        assertEquals("85%", gradeValue("ocena 85%"))
        assertNull(gradeValue("ocena: 10"))
        assertNull(gradeValue("ocena 5.03.2026"))
    }

    @Test
    fun ordinaryGradesKeepTheirSign() {
        assertEquals("4+", gradeValue("Ocena: 4+ z matematyki"))
        assertEquals("5", gradeValue("Otrzymano ocenę 5."))
    }

    @Test
    fun gradeBelongsToCurrentPeriodAndKeepsItsIdOnTheNextDay() {
        val first = EduVulcanNotificationParser.grade("Nowa ocena", "ocena: 4", posted, period = 2)!!
        val again = EduVulcanNotificationParser.grade("Nowa ocena", "ocena: 4", posted, period = 2)!!
        assertEquals(2, first.periodNumber)
        assertEquals("11.03.2026", first.dateText)
        assertEquals(first.id, again.id)
        assertTrue(first.isLocalEntry)
    }

    @Test
    fun datesWithoutLeadingZerosAndRelativeToThePost() {
        assertEquals(LocalDate.of(2026, 3, 5), EduVulcanNotificationParser.date("Sprawdzian 5.3.2026", posted))
        assertEquals(LocalDate.of(2026, 3, 12), EduVulcanNotificationParser.date("Sprawdzian 12.03.2026", posted))
        assertEquals(LocalDate.of(2026, 3, 13), EduVulcanNotificationParser.date("Kartkówka 2026-03-13", posted))
        assertEquals(posted.plusDays(1), EduVulcanNotificationParser.date("Kartkówka jutro", posted))
        assertEquals(posted.plusDays(2), EduVulcanNotificationParser.date("Kartkówka pojutrze", posted))
        assertNull(EduVulcanNotificationParser.date("Kartkówka", posted))
    }

    @Test
    fun testMustStartAWord() {
        assertTrue(EduVulcanNotificationParser.isExamOrHomework("Test z fizyki"))
        assertTrue(EduVulcanNotificationParser.isExamOrHomework("Kartkówka"))
        assertFalse(EduVulcanNotificationParser.isExamOrHomework("Protest nauczycieli"))
    }
}
