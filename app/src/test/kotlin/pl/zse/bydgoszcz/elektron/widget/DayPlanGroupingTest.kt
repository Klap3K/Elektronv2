package pl.zse.bydgoszcz.elektron.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zse.bydgoszcz.elektron.domain.model.DayOfWeek
import pl.zse.bydgoszcz.elektron.domain.model.Lesson
import pl.zse.bydgoszcz.elektron.domain.model.LessonGroup
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import pl.zse.bydgoszcz.elektron.domain.model.WidgetLook
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class DayPlanGroupingTest {

    private val day = LocalDate.of(2026, 10, 8)

    private fun lesson(
        n: Int,
        from: String,
        to: String,
        subject: String,
        room: String? = "105",
        sub: Substitution? = null
    ) = Lesson(
        id = "$day-$n",
        classId = "o3",
        className = "1D",
        date = day,
        dayOfWeek = DayOfWeek.CZWARTEK,
        number = n,
        timeFrom = LocalTime.parse(from),
        timeTo = LocalTime.parse(to),
        groups = listOf(LessonGroup(subject, "N", null, null, room, null, null, null)),
        note = null,
        substitution = sub
    )

    private fun freedSub(n: Int, text: String) = Substitution(
        "sub-$n",
        day,
        n,
        "1D",
        null,
        text,
        null,
        null,
        "N"
    )

    @Test
    fun consecutiveSameSubjectLessonsMergeIntoSingleBlockWithBothTimes() {
        val lessons = listOf(
            lesson(1, "08:00", "08:45", "Polski", "101"),
            lesson(2, "08:55", "09:40", "Matematyka", "105"),
            lesson(3, "09:50", "10:35", "Matematyka", "105"),
            lesson(4, "10:45", "11:30", "Fizyka", "202")
        )
        val state = WidgetDataLoader.buildState(lessons, LocalDateTime.of(day, LocalTime.of(7, 30))) as WidgetState.Ready
        val entries = DayPlanGrouper.group(state, state.lessons, LocalTime.of(7, 30))

        assertEquals(3, entries.size)
        assertEquals("1", entries[0].numberLabel)
        assertEquals("2.3", entries[1].numberLabel)
        assertEquals("Matematyka", entries[1].title)
        assertEquals("08:55–09:40, 09:50–10:35", entries[1].timeLabel)
        assertEquals(2, entries[1].lessonCount)
        assertFalse(entries[1].isFreed)
        assertEquals("4", entries[2].numberLabel)
    }

    @Test
    fun differentRoomsOrGapPreventMerging() {
        val lessons = listOf(
            lesson(2, "08:55", "09:40", "Matematyka", "105"),
            lesson(3, "09:50", "10:35", "Matematyka", "211"),
            lesson(5, "11:40", "12:25", "Matematyka", "211")
        )
        val state = WidgetDataLoader.buildState(lessons, LocalDateTime.of(day, LocalTime.of(7, 30))) as WidgetState.Ready
        val entries = DayPlanGrouper.group(state, state.lessons, LocalTime.of(7, 30))

        assertEquals(listOf("2", "3", "5"), entries.map { it.numberLabel })
    }

    @Test
    fun consecutiveDismissalLessonsCollapseIntoThinBarWithLastHeldLessonEndTime() {
        val lessons = listOf(
            lesson(4, "10:45", "11:30", "ele. i elekt", "211"),
            lesson(5, "11:40", "12:25", "e_zdrowotna", "311"),
            lesson(6, "12:45", "13:30", "Matematyka", "105", freedSub(6, "Uczniowie zwolnieni do domu")),
            lesson(7, "13:40", "14:25", "Fizyka", "202", freedSub(7, "Uczniowie zwolnieni do domu")),
            lesson(8, "14:45", "15:30", "Polski", "101", freedSub(8, "Uczniowie zwolnieni do domu"))
        )
        val state = WidgetDataLoader.buildState(lessons, LocalDateTime.of(day.minusDays(1), LocalTime.of(20, 0))) as WidgetState.Ready
        val entries = DayPlanGrouper.group(state, state.lessons, LocalTime.of(20, 0))

        assertEquals(3, entries.size)
        assertEquals("4", entries[0].numberLabel)
        assertEquals("5", entries[1].numberLabel)

        val freedBar = entries[2]
        assertEquals("6.7.8", freedBar.numberLabel)
        assertTrue(freedBar.isFreed)
        assertEquals(3, freedBar.lessonCount)
        assertEquals("Uczniowie zwolnieni do domu", freedBar.title)
        assertEquals("Koniec lekcji o 12:25", freedBar.timeLabel)
    }

    @Test
    fun morningArrivalDelayShowsStartTimeOfFirstHeldLesson() {
        val lessons = listOf(
            lesson(1, "08:00", "08:45", "WF", "S1", freedSub(1, "Uczniowie przychodzą później")),
            lesson(2, "08:55", "09:40", "WF", "S1", freedSub(2, "Uczniowie przychodzą później")),
            lesson(3, "09:50", "10:35", "Matematyka", "105")
        )
        val state = WidgetDataLoader.buildState(lessons, LocalDateTime.of(day, LocalTime.of(7, 0))) as WidgetState.Ready
        val entries = DayPlanGrouper.group(state, state.lessons, LocalTime.of(7, 0))

        assertEquals(2, entries.size)
        assertEquals("1.2", entries[0].numberLabel)
        assertTrue(entries[0].isFreed)
        assertEquals("Początek lekcji o 09:50", entries[0].timeLabel)
    }

    @Test
    fun disablingMergeConsecutiveLessonsKeepsAllRowsSeparate() {
        val lessons = listOf(
            lesson(2, "08:55", "09:40", "Matematyka", "105"),
            lesson(3, "09:50", "10:35", "Matematyka", "105")
        )
        val look = WidgetLook(mergeConsecutiveLessons = false)
        val state = WidgetDataLoader.buildState(lessons, LocalDateTime.of(day, LocalTime.of(7, 30)), look = look) as WidgetState.Ready
        val entries = DayPlanGrouper.group(state, state.lessons, LocalTime.of(7, 30))

        assertEquals(listOf("2", "3"), entries.map { it.numberLabel })
    }
}
