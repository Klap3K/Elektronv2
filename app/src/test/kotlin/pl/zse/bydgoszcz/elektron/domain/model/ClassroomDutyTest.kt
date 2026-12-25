package pl.zse.bydgoszcz.elektron.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ClassroomDutyTest {

    @Test
    fun dutyCalculation_weekendIsNotDutyToday() {
        // Sobota: 2026-10-17
        val saturday = LocalDate.of(2026, 10, 17)
        val duty = ClassroomDuty.calculate(saturday, studentNumber = 1, classSize = 30)

        assertFalse("W sobotę uczeń nie powinien mieć dyżuru dzisiaj", duty.isDutyToday)
    }

    @Test
    fun dutyCalculation_matchingStudentNumber() {
        // Środa: 2026-10-14
        val wednesday = LocalDate.of(2026, 10, 14)
        val duty1 = ClassroomDuty.calculate(wednesday, studentNumber = null, classSize = 30)
        assertNotNull(duty1.currentDutyNumber1)
        assertNotNull(duty1.currentDutyNumber2)

        // Teraz sprawdzamy ucznia, który ma ten numer:
        val dutyForCurrentStudent = ClassroomDuty.calculate(
            wednesday,
            studentNumber = duty1.currentDutyNumber1,
            classSize = 30
        )
        assertTrue("Uczeń z numerem aktualnego dyżurnego ma dyżur dzisiaj", dutyForCurrentStudent.isDutyToday)
        assertTrue("Uczeń z numerem aktualnego dyżurnego ma dyżur w tym tygodniu", dutyForCurrentStudent.isDutyThisWeek)
        assertEquals(0, dutyForCurrentStudent.daysUntilDuty)
    }

    @Test
    fun dutyCalculation_withoutStudentNumber() {
        val date = LocalDate.of(2026, 10, 14)
        val duty = ClassroomDuty.calculate(date, studentNumber = null, classSize = 30)

        assertFalse(duty.isDutyToday)
        assertFalse(duty.isDutyThisWeek)
        assertEquals(null, duty.daysUntilDuty)
    }

    @Test
    fun mondayReturnsSevenDaysWhenDutyIsNextWeek() {
        val monday = LocalDate.of(2026, 9, 7) // Poniedziałek w roku szkolnym 2026/27
        val base = ClassroomDuty.calculate(monday, studentNumber = null, classSize = 30)
        val current = ClassroomDuty.calculate(monday, studentNumber = base.currentDutyNumber1, classSize = 30)
        assertTrue(current.isDutyToday)
        assertEquals(0, current.daysUntilDuty)

        val nextWeekStudent = base.currentDutyNumber2 % 30 + 1
        val next = ClassroomDuty.calculate(monday, studentNumber = nextWeekStudent, classSize = 30)
        assertFalse(next.isDutyThisWeek)
        assertEquals(7, next.daysUntilDuty)
    }

    @Test
    fun oddClassSizeFindsExactDaysAcrossWrapAround() {
        val start = LocalDate.of(2026, 8, 31)
        val wrapMonday = start.plusWeeks(14)
        val atWrap = ClassroomDuty.calculate(wrapMonday, studentNumber = 2, classSize = 29)
        assertEquals(29, atWrap.currentDutyNumber1)
        assertEquals(1, atWrap.currentDutyNumber2)
        assertFalse(atWrap.isDutyThisWeek)
        assertEquals(7, atWrap.daysUntilDuty)
    }

    @Test
    fun outOfRangeStudentNumberReturnsNullDays() {
        val monday = LocalDate.of(2026, 9, 7)
        val res = ClassroomDuty.calculate(monday, studentNumber = 35, classSize = 30)
        assertNull(res.daysUntilDuty)
    }

    @Test
    fun weekendAfterOwnDutyWeekDoesNotAnnounceDutyOnMonday() {
        val friday = LocalDate.of(2026, 10, 16)
        val student = ClassroomDuty.calculate(friday, studentNumber = null, classSize = 30).currentDutyNumber1
        val saturday = ClassroomDuty.calculate(friday.plusDays(1), student, classSize = 30)
        val sunday = ClassroomDuty.calculate(friday.plusDays(2), student, classSize = 30)
        // 30 osób po dwie na tydzień: następny dyżur za 15 tygodni.
        assertEquals(14 * 7 + 2, saturday.daysUntilDuty)
        assertEquals(14 * 7 + 1, sunday.daysUntilDuty)
    }

    @Test
    fun weekendBeforeOwnDutyWeekCountsToMonday() {
        val saturday = LocalDate.of(2026, 10, 17)
        val next = ClassroomDuty.calculate(saturday.plusDays(2), studentNumber = null, classSize = 30).currentDutyNumber1
        assertEquals(2, ClassroomDuty.calculate(saturday, next, classSize = 30).daysUntilDuty)
        assertEquals(1, ClassroomDuty.calculate(saturday.plusDays(1), next, classSize = 30).daysUntilDuty)
    }
}
