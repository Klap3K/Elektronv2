package pl.zse.bydgoszcz.elektron.presentation.timetable

import pl.zse.bydgoszcz.elektron.presentation.common.theme.glassSelection
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import pl.zse.bydgoszcz.elektron.domain.model.*
import pl.zse.bydgoszcz.elektron.presentation.common.rememberNow
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalSwissColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun WeekAgenda(
    week: List<TimetableViewModel.DayColumn>,
    modifier: Modifier,
    notes: Map<String, LessonNote>,
    events: List<SchoolEvent>,
    onNote: (Lesson) -> Unit,
    onLessonClick: (Lesson) -> Unit,
    focusedDay: LocalDate,
    openingId: Int?,
    onSelectDate: (LocalDate) -> Unit = {}
) {
    val monday = week.first().date.with(java.time.DayOfWeek.MONDAY)
    val dates = remember(monday) { List(5) { monday.plusDays(it.toLong()) } }
    val now by rememberNow()
    val initial = WeekOpening.selectedDay(dates, focusedDay, now.toLocalDate()) ?: monday
    var index by rememberSaveable(monday, openingId, initial) { mutableIntStateOf(dates.indexOf(initial)) }
    val selected = dates[index]
    val colors = LocalSwissColors.current
    val labels = listOf("Pon", "Wt", "Śr", "Czw", "Pt")
    val dateFormat = remember { DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.forLanguageTag("pl")) }
    val daily = week.associate { it.date to it.lessons }
    val lessons = daily[selected].orEmpty()
    val held = lessons.filter(SubstitutionDisplay::takesPlace)
    val scroll = rememberScrollState()
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    LaunchedEffect(index, scroll.maxValue) {
        if (scroll.maxValue in 1 until Int.MAX_VALUE) scroll.scrollTo(scroll.maxValue * index / 4)
    }
    val dateStrip: @Composable () -> Unit = {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            val width = maxOf(52.dp * fontScale, maxWidth / 5)
            Row(Modifier.horizontalScroll(scroll).selectableGroup()) {
                dates.forEachIndexed { i, date ->
                    val active = i == index
                    val count = daily[date].orEmpty().count(SubstitutionDisplay::takesPlace)
                    val ink = if (active) colors.accent else colors.inkPrimary
                    Column(
                        Modifier.width(width).padding(horizontal = 2.dp)
                            .then(if (active) Modifier.glassSelection(colors, MaterialTheme.shapes.medium) else Modifier)
                            .selectable(active, role = Role.Tab) {
                                index = i
                                onSelectDate(date)
                            }
                            .semantics(mergeDescendants = true) {
                                contentDescription = "${date.format(dateFormat)}, liczba zajęć: $count"
                            }.padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(labels[i], color = ink, style = MaterialTheme.typography.labelMedium)
                        Text(date.dayOfMonth.toString(), color = ink, style = MaterialTheme.typography.headlineSmall)
                        Text("$count lek.", color = if (active) ink else colors.inkSecondary,
                            style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        HorizontalDivider(color = colors.borderSubtle)
    }
    BoxWithConstraints(modifier) {
        val scrollDates = maxHeight < 280.dp * fontScale
        Column {
            if (!scrollDates) dateStrip()
            key(selected, openingId) {
                val start = if (selected == now.toLocalDate()) {
                    lessons.indexOfFirst { SubstitutionDisplay.takesPlace(it) && it.timeTo > now.toLocalTime() }.coerceAtLeast(0)
                } else 0
                // Zostaw poprzednią lekcję nad bieżącą. Pierwszą pozycją listy jest nagłówek.
                val state = rememberLazyListState(initialFirstVisibleItemIndex = if (scrollDates) 0 else start)
                LazyColumn(state = state, modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 12.dp)) {
                    if (scrollDates) item { dateStrip() }
                    item {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            val heading = selected.format(dateFormat).replaceFirstChar { it.titlecase() }
                            Text(heading, style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                            val range = if (held.isEmpty()) "Brak zajęć" else
                                "${held.minOf { it.timeFrom }}–${held.maxOf { it.timeTo }}"
                            Text(range, style = MaterialTheme.typography.bodyMedium, color = colors.inkSecondary)
                        }
                    }
                    items(lessons, key = { it.id }) { lesson ->
                        val note = notes[LessonNote.key(lesson)]
                        LessonRow(
                            lesson = lesson, badge = null, userNote = note, modifier = Modifier.padding(horizontal = 16.dp),
                            schoolEvents = events.filter { it.date == selected && it.matchesLesson(lesson) },
                            onLongClick = if (note != null || LessonNote.canEdit(lesson, now)) ({ onNote(lesson) }) else null,
                            onClick = { onLessonClick(lesson) }
                        )
                    }
                }
            }
        }
    }
}
