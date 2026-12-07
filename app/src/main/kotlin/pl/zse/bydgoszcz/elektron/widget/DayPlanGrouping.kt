package pl.zse.bydgoszcz.elektron.widget

import pl.zse.bydgoszcz.elektron.domain.model.LessonClock
import pl.zse.bydgoszcz.elektron.domain.model.LessonTarget
import java.time.LocalTime

internal data class DayPlanEntry(
    val primaryNumber: Int,
    val numberLabel: String,
    val title: String,
    val timeLabel: String,
    val room: String?,
    val isSubstitution: Boolean,
    val isFreed: Boolean,
    val lessonCount: Int,
    val note: String?,
    val examSummary: String?,
    val userNote: String?,
    val color: Long?,
    val highlighted: Boolean,
    val past: Boolean,
    val remaining: String?,
    val target: LessonTarget?
)

internal object DayPlanGrouper {

    fun group(
        state: WidgetState.Ready,
        visible: List<WidgetLesson>,
        now: LocalTime,
        mergeBlocks: Boolean = state.mergeBlocks
    ): List<DayPlanEntry> {
        if (visible.isEmpty()) return emptyList()

        val runs = mutableListOf<MutableList<WidgetLesson>>()
        for (lesson in visible) {
            val prevRun = runs.lastOrNull()
            val prev = prevRun?.lastOrNull()
            if (mergeBlocks && prev != null && canMerge(state, prev, lesson, now)) {
                prevRun.add(lesson)
            } else {
                runs.add(mutableListOf(lesson))
            }
        }

        return runs.map { run -> toEntry(state, run, now, mergeBlocks) }
    }

    private fun canMerge(
        state: WidgetState.Ready,
        prev: WidgetLesson,
        curr: WidgetLesson,
        now: LocalTime
    ): Boolean {
        if (curr.number != prev.number + 1) return false
        val prevPast = state.isToday && prev.timeTo <= now
        val currPast = state.isToday && curr.timeTo <= now
        if (prevPast != currPast) return false

        if (prev.isFreed && curr.isFreed) {
            return prev.title.trim().equals(curr.title.trim(), ignoreCase = true)
        }
        if (prev.isFreed != curr.isFreed) return false

        return prev.title.trim() == curr.title.trim() &&
            prev.isSubstitution == curr.isSubstitution &&
            prev.room == curr.room &&
            prev.detail == curr.detail &&
            prev.note == curr.note
    }

    private fun toEntry(
        state: WidgetState.Ready,
        run: List<WidgetLesson>,
        now: LocalTime,
        mergeBlocks: Boolean
    ): DayPlanEntry {
        val first = run.first()
        val last = run.last()
        val past = state.isToday && last.timeTo <= now
        val highlighted = run.any { it.number == state.focus.number }
        val activeLesson = run.firstOrNull { it.number == state.focus.number } ?: first
        val remaining = if (state.isToday && state.focusIsNow && highlighted) {
            "zostało ${LessonClock.minutesCeil(now, activeLesson.timeTo)} min"
        } else null

        val numberLabel = run.joinToString(".") { it.number.toString() }
        val timeLabel = when {
            first.isFreed && mergeBlocks -> freedTimeLabel(state, first, last, run.size)
            run.size > 1 -> run.joinToString(", ") { it.timeRange }
            else -> first.timeRange
        }

        return DayPlanEntry(
            primaryNumber = activeLesson.number,
            numberLabel = numberLabel,
            title = first.title,
            timeLabel = timeLabel,
            room = first.room,
            isSubstitution = first.isSubstitution,
            isFreed = first.isFreed,
            lessonCount = run.size,
            note = run.mapNotNull { it.note }.distinct().joinToString(" · ").ifBlank { null },
            examSummary = run.mapNotNull { it.examSummary }.distinct().joinToString(" · ").ifBlank { null },
            userNote = run.mapNotNull { it.userNote }.distinct().joinToString("\n").ifBlank { null },
            color = first.color,
            highlighted = highlighted,
            past = past,
            remaining = remaining,
            target = LessonTarget(state.date, activeLesson.number)
        )
    }

    private fun freedTimeLabel(
        state: WidgetState.Ready,
        first: WidgetLesson,
        last: WidgetLesson,
        count: Int
    ): String {
        val lastHeldBefore = state.lessons.lastOrNull { !it.isFreed && it.number < first.number }
        val firstHeldAfter = state.lessons.firstOrNull { !it.isFreed && it.number > last.number }
        return when {
            firstHeldAfter == null && lastHeldBefore != null -> "Koniec lekcji o ${lastHeldBefore.timeTo}"
            lastHeldBefore == null && firstHeldAfter != null -> "Początek lekcji o ${firstHeldAfter.timeFrom}"
            count > 1 -> "${first.timeFrom}–${last.timeTo}"
            else -> first.timeRange
        }
    }
}
