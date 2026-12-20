package pl.zse.bydgoszcz.elektron.presentation.dashboard

import pl.zse.bydgoszcz.elektron.presentation.common.theme.glassEdge
import pl.zse.bydgoszcz.elektron.presentation.common.theme.glassFill
import pl.zse.bydgoszcz.elektron.presentation.common.theme.slateBackground
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import pl.zse.bydgoszcz.elektron.presentation.common.LocalPersonalization
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import pl.zse.bydgoszcz.elektron.domain.model.DashboardCardId
import pl.zse.bydgoszcz.elektron.presentation.common.SafeUrls
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.zse.bydgoszcz.elektron.domain.model.Announcement
import pl.zse.bydgoszcz.elektron.domain.model.Lesson
import pl.zse.bydgoszcz.elektron.domain.model.Substitution
import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionDisplay
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import pl.zse.bydgoszcz.elektron.presentation.common.LocalScreenVisible
import pl.zse.bydgoszcz.elektron.presentation.common.NumberFormatting
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalSwissColors
import pl.zse.bydgoszcz.elektron.presentation.common.theme.SwissType
import pl.zse.bydgoszcz.elektron.presentation.calendar.CalendarViewModel
import pl.zse.bydgoszcz.elektron.presentation.calendar.EDU_VULCAN_SIGN_IN_AGAIN
import pl.zse.bydgoszcz.elektron.presentation.grades.GradesViewModel
import pl.zse.bydgoszcz.elektron.presentation.journal.JournalTab
import pl.zse.bydgoszcz.elektron.presentation.transit.TransitViewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    onOpenTimetable: (LocalDate?) -> Unit = {},
    onOpenSubstitutions: () -> Unit = {},
    onOpenTransit: () -> Unit = {},
    onOpenAnnouncement: (String) -> Unit = {},
    onOpenJournal: (JournalTab) -> Unit = {},
    viewModel: DashboardViewModel = hiltViewModel(),
    gradesViewModel: GradesViewModel = hiltViewModel(),
    calendarViewModel: CalendarViewModel = hiltViewModel(),
    transitViewModel: TransitViewModel? = null
) {
    val visible = LocalScreenVisible.current
    DisposableEffect(viewModel, visible) {
        viewModel.setVisible(visible)
        onDispose { viewModel.setVisible(false) }
    }

    val state by viewModel.state.collectAsStateWithLifecycle()
    val overallAvg by gradesViewModel.overallAverage.collectAsStateWithLifecycle()
    val subjectSummaries by gradesViewModel.subjectSummaries.collectAsStateWithLifecycle()
    val needsReauth by calendarViewModel.eduVulcanReauthRequired.collectAsStateWithLifecycle()
    val diaryAccount by calendarViewModel.vulcanAccount.collectAsStateWithLifecycle()
    val upcomingEvents by calendarViewModel.upcomingEvents.collectAsStateWithLifecycle()
    val swiss = LocalSwissColors.current
    val context = LocalContext.current

    var showDutyConfigDialog by rememberSaveable { mutableStateOf(false) }
    var showCountdownDialog by rememberSaveable { mutableStateOf(false) }

    if (showDutyConfigDialog) {
        DutyConfigDialog(
            initialNumber = state.duty?.studentNumber,
            initialSize = state.duty?.classSize ?: 30,
            onDismiss = { showDutyConfigDialog = false },
            onSave = { number, size ->
                viewModel.setStudentNumber(number)
                viewModel.setClassSize(size)
                showDutyConfigDialog = false
            }
        )
    }

    if (showCountdownDialog) {
        CountdownConfigDialog(
            initialSettings = state.countdown,
            onDismiss = { showCountdownDialog = false },
            onSave = { newSettings ->
                viewModel.setCountdownSettings(newSettings)
                showCountdownDialog = false
            }
        )
    }

    // Bez remember: po północy nagłówek i cel kliknięcia w kafel klasy muszą wskazywać nowy
    // dzień tak samo jak stan ViewModelu (currentDateFlow). Wcześniej zostawała wczorajsza data.
    val today = AppClock.today()
    val dateLabel = remember(today) {
        val fmt = DateTimeFormatter.ofPattern("EEEE · dd MMMM", Locale("pl", "PL"))
        today.format(fmt).replaceFirstChar { it.titlecase() }
    }
    val visibleCards = remember(state.cardOrder) {
        state.cardOrder.filter { it.isVisible }.map { it.id }
    }

    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = { viewModel.refresh() },
        modifier = Modifier
            .fillMaxSize()
            .slateBackground()
            .statusBarsPadding()
    ) {
        LazyColumn(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 700.dp)
                .fillMaxSize()
                .alpha(if (state.ready) 1f else 0f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                DayHeading(dateLabel, state.className, state.isSyncing) { onOpenTimetable(today) }
            }
            if (state.lastSyncError != null || state.staleSince != null) {
                item {
                    Text(state.lastSyncError ?: "Wyświetlasz zapisane dane. Przeciągnij, aby odświeżyć.",
                        color = swiss.signal, style = MaterialTheme.typography.bodyMedium)
                }
            }

            state.availableUpdate?.let { update ->
                item {
                    Surface(
                        onClick = { SafeUrls.open(context, update.pageUrl) },
                        shape = RoundedCornerShape(16.dp),
                        color = swiss.signalTint,
                        border = BorderStroke(1.dp, swiss.signalBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Aktualizacja ${update.versionName}", style = SwissType.monoBadge, color = swiss.signal)
                                Text(
                                    "Dostępna nowa wersja aplikacji",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = swiss.inkPrimary
                                )
                            }
                            Text("Pobierz", style = MaterialTheme.typography.labelLarge, color = swiss.signal)
                        }
                    }
                }
            }

            if (state.showNextLesson) {
                item(key = "lesson") {
                    CurrentLesson(state) { onOpenTimetable(state.nextLesson?.date ?: today) }
                }
                val focus = state.nextLesson
                if (focus != null) {
                    val following = state.lessons
                        .filter { it.date == focus.date && it.timeFrom >= focus.timeTo && SubstitutionDisplay.takesPlace(it) }
                        .sortedBy { it.timeFrom }
                        .take(2)

                    if (following.isNotEmpty()) {
                        item(key = "following") {
                            Column {
                                Text("Następne zajęcia", style = MaterialTheme.typography.titleMedium,
                                    color = swiss.inkPrimary, modifier = Modifier.padding(vertical = 6.dp))
                                following.forEach { lesson ->
                                    UpcomingLesson(lesson) { onOpenTimetable(lesson.date) }
                                }
                            }
                        }
                    }
                }
            }

            visibleCards.forEach { cardId ->
                when (cardId) {
                    DashboardCardId.GRADES -> item(key = cardId.name) {
                        DashboardMetric(
                            label = "Średnia ocen",
                            stat = overallAvg?.let { NumberFormatting.format("%.2f", it) } ?: "—",
                            statColor = swiss.inkPrimary,
                            subtitle = when {
                                needsReauth -> EDU_VULCAN_SIGN_IN_AGAIN
                                subjectSummaries.isNotEmpty() -> "${subjectSummaries.size} przedmiotów"
                                diaryAccount != null -> "Brak ocen"
                                else -> "Połącz eduVULCAN"
                            },
                            onClick = { onOpenJournal(JournalTab.GRADES) }
                        )
                    }
                    DashboardCardId.ATTENDANCE -> item(key = cardId.name) {
                        val att = state.overallAttendance
                        val balance = att?.balance(state.attendanceTargetPercent)
                        val attStat = att?.takeIf { it.totalHours > 0 }?.let {
                            "${NumberFormatting.format("%.0f", it.percentage)}%"
                        } ?: "—"
                        val attSubtitle = when {
                            att == null || att.totalHours == 0 -> "Brak danych"
                            balance != null && balance.maxMissableToTarget > 0 -> "+${balance.maxMissableToTarget}h zapasu"
                            balance != null && balance.isBelowTarget -> "-${balance.recoveryNeededToTarget}h do ${state.attendanceTargetPercent}%"
                            balance != null -> "na progu ${state.attendanceTargetPercent}%"
                            else -> ""
                        }
                        DashboardMetric(
                            label = "Frekwencja",
                            stat = attStat,
                            statColor = when {
                                att != null && att.totalHours > 0 && att.percentage < 50f -> swiss.signal
                                att != null && att.totalHours > 0 -> swiss.safe
                                else -> swiss.inkPrimary
                            },
                            subtitle = attSubtitle,
                            progress = att?.takeIf { it.totalHours > 0 }?.let { (it.percentage / 100f).coerceIn(0f, 1f) },
                            progressColor = swiss.accent,
                            onClick = { onOpenJournal(JournalTab.ATTENDANCE) }
                        )
                    }
                    DashboardCardId.DUTY -> item(key = cardId.name) {
                        val duty = state.duty
                        val dutyStat = duty?.let {
                            "${it.currentDutyNumber1.toString().padStart(2, '0')} / ${it.currentDutyNumber2.toString().padStart(2, '0')}"
                        } ?: "Ustaw"
                        val dutySub = when {
                            duty == null -> "Numer w dzienniku"
                            duty.isDutyToday -> "Twój dyżur dziś!"
                            else -> "Nr w klasie: ${duty.studentNumber ?: "—"}"
                        }
                        DashboardMetric(
                            label = "Dyżurni",
                            stat = dutyStat,
                            statColor = if (duty?.isDutyToday == true) swiss.signal else swiss.inkPrimary,
                            subtitle = dutySub,
                            highlight = duty?.isDutyToday == true,
                            onClick = { showDutyConfigDialog = true }
                        )
                    }
                    DashboardCardId.COUNTDOWN -> item(key = cardId.name) {
                        val cd = state.countdown
                        val daysLeft = cd.daysRemaining
                        val cdStat = when {
                            !cd.enabled -> "Wył."
                            daysLeft > 0 -> "$daysLeft dni"
                            else -> "Dziś!"
                        }
                        DashboardMetric(
                            label = "Odliczanie",
                            stat = cdStat,
                            statColor = if (cd.enabled && daysLeft <= 7) swiss.signal else swiss.inkPrimary,
                            subtitle = if (cd.enabled) cd.title else "Wybierz wydarzenie",
                            onClick = { showCountdownDialog = true }
                        )
                    }
                    DashboardCardId.SUBS -> if (state.showSubstitutions) {
                        item(key = "card_subs") {
                            UpcomingChanges(
                                loading = state.loadingSubs,
                                substitutions = state.upcomingSubstitutions,
                                onOpenAll = onOpenSubstitutions
                            )
                        }
                    }
                    DashboardCardId.ACTIVITIES -> if (state.todayActivities.isNotEmpty()) {
                        item(key = "card_activities") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                border = swiss.glassEdge,
                                color = swiss.glassFill
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text("Zadania na dziś", style = MaterialTheme.typography.titleMedium, color = swiss.inkPrimary)
                                    Spacer(Modifier.height(8.dp))
                                    state.todayActivities.forEachIndexed { idx, act ->
                                        if (idx > 0) HorizontalDivider(color = swiss.borderSubtle, modifier = Modifier.padding(vertical = 4.dp))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { viewModel.toggleActivity(act.id, !act.isCompleted) }
                                                .padding(vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (act.isCompleted) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                                contentDescription = null,
                                                tint = if (act.isCompleted) swiss.safe else swiss.inkMuted,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = act.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = if (act.isCompleted) swiss.inkMuted else swiss.inkPrimary,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    DashboardCardId.DEPARTURE -> if (transitViewModel != null) {
                        item(key = "card_departure") {
                            DashboardDeparture(
                                viewModel = transitViewModel,
                                eligible = state.showDeparture,
                                onOpen = onOpenTransit
                            )
                        }
                    }
                    DashboardCardId.EVENTS -> {
                        val upcoming = upcomingEvents.filter { !it.date.isBefore(today) }.take(3)
                        if (upcoming.isNotEmpty()) {
                            item(key = "card_events") {
                                Surface(
                                    onClick = { onOpenJournal(JournalTab.EXAMS) },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(20.dp),
                                    border = swiss.glassEdge,
                                    color = swiss.glassFill
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Terminarz", style = MaterialTheme.typography.titleMedium, color = swiss.inkPrimary)
                                            Text("Wszystkie", style = MaterialTheme.typography.labelLarge, color = swiss.accent)
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        upcoming.forEachIndexed { idx, ev ->
                                            if (idx > 0) HorizontalDivider(color = swiss.borderSubtle, modifier = Modifier.padding(vertical = 6.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = ev.subject?.takeIf { it.isNotBlank() }?.let {
                                                        "${LocalPersonalization.current.journalSubjectName(it)} · ${ev.title}"
                                                    } ?: ev.title,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = swiss.inkPrimary,
                                                    modifier = Modifier.weight(1f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    text = ev.date.format(DateTimeFormatter.ofPattern("dd.MM")),
                                                    style = SwissType.monoBadge,
                                                    color = if (ev.type.isAssessment) swiss.signal else swiss.inkMuted
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    DashboardCardId.ANNOUNCEMENTS -> if (state.showAnnouncements && state.latestAnnouncements.isNotEmpty()) {
                        item(key = "card_announcements") {
                            SchoolNews(
                                announcements = state.latestAnnouncements,
                                onOpenAnnouncement = onOpenAnnouncement
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayHeading(date: String, schoolClass: String?, syncing: Boolean, onPlan: () -> Unit) {
    val colors = LocalSwissColors.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(date.substringBefore(" · "), style = MaterialTheme.typography.headlineMedium, color = colors.inkPrimary)
            Text(date.substringAfter(" · "), style = MaterialTheme.typography.bodyMedium, color = colors.inkSecondary)
        }
        if (syncing) CircularProgressIndicator(Modifier.padding(8.dp).size(18.dp), strokeWidth = 2.dp)
        if (!schoolClass.isNullOrBlank()) {
            Surface(onClick = onPlan, shape = MaterialTheme.shapes.medium, color = colors.accentTint, border = colors.glassEdge) {
                Text(schoolClass, Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    color = colors.accent, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun lessonSummary(lesson: Lesson): Pair<String, String> {
    val personal = LocalPersonalization.current
    val groups = lesson.groups
    val names = groups.mapNotNull { personal.subjectName(it.subject) }.distinct().joinToString(" / ")
    val substitution = lesson.substitution
    val detail = if (substitution != null) {
        listOfNotNull("Zastępstwo", SubstitutionDisplay.headline(substitution),
            SubstitutionDisplay.place(substitution), SubstitutionDisplay.notes(substitution)).joinToString(" · ")
    } else {
        groups.map { group ->
            listOfNotNull(
                group.room?.takeIf { personal.look.showRoom && it.isNotBlank() }?.let { "Sala $it" },
                (group.teacherFullName ?: group.teacherCode)?.takeIf { personal.look.showTeacher && it.isNotBlank() }
            ).joinToString(" · ")
        }.filter { it.isNotEmpty() }.distinct().joinToString(" / ")
    }
    return names.ifBlank { lesson.note ?: "Lekcja" } to detail
}

@Composable
private fun CurrentLesson(state: DashboardViewModel.State, onPlan: () -> Unit) {
    val colors = LocalSwissColors.current
    val lesson = state.nextLesson
    Surface(onClick = onPlan, shape = RoundedCornerShape(20.dp), color = colors.accentTint, border = colors.glassEdge,
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            if (lesson == null) {
                val title = when {
                    state.loadingTimetable -> "Pobieram plan…"
                    state.lastSyncError != null -> "Brak aktualnego planu"
                    else -> "Brak nadchodzących lekcji"
                }
                Text(title, style = MaterialTheme.typography.titleLarge, color = colors.inkPrimary)
                Text("Otwórz plan", style = MaterialTheme.typography.labelLarge, color = colors.accent)
                return@Column
            }
            val (subject, detail) = lessonSummary(lesson)
            val status = when (state.nextLessonStatus) {
                DashboardViewModel.LessonStatus.Now -> "Teraz · ${lesson.number}. lekcja"
                DashboardViewModel.LessonStatus.Break -> "Przerwa · następna lekcja"
                else -> state.nextLessonDayLabel ?: "Następna lekcja"
            }
            Text(status, style = MaterialTheme.typography.labelLarge, color = colors.accent)
            Spacer(Modifier.height(12.dp))
            Text(subject, style = MaterialTheme.typography.headlineLarge, color = colors.inkPrimary)
            if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodyLarge,
                color = if (lesson.substitution != null) colors.signal else colors.inkSecondary)
            Spacer(Modifier.height(16.dp))
            state.lessonProgress?.let { progress ->
                LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                    color = colors.accent, trackColor = colors.borderActive)
                Spacer(Modifier.height(8.dp))
            }
            val time = state.minutesLeft?.let { "Jeszcze $it min" }
                ?: state.countdownMinutes?.let { "Za $it min" }
            Text(listOfNotNull("${lesson.timeFrom}–${lesson.timeTo}", time).joinToString("  ·  "),
                style = MaterialTheme.typography.titleSmall, color = colors.inkPrimary)
        }
    }
}

@Composable
private fun UpcomingLesson(lesson: Lesson, onPlan: () -> Unit) {
    val colors = LocalSwissColors.current
    val (name, detail) = lessonSummary(lesson)
    Surface(onClick = onPlan, color = Color.Transparent) {
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(lesson.timeFrom.toString(), style = SwissType.monoTime, color = colors.inkSecondary)
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodyMedium,
                    color = if (lesson.substitution == null) colors.inkSecondary else colors.signal)
            }
        }
    }
    HorizontalDivider(color = colors.borderSubtle)
}

@Composable
private fun DashboardMetric(
    label: String,
    stat: String,
    statColor: Color,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    progress: Float? = null,
    progressColor: Color = Color.Unspecified,
    highlight: Boolean = false
) {
    val swiss = LocalSwissColors.current
    Surface(
        onClick = onClick, modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = if (highlight) swiss.signalTint else Color.Transparent
    ) {
        Column(Modifier.padding(horizontal = 0.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(label,
                        style = MaterialTheme.typography.titleMedium, color = swiss.inkPrimary)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = swiss.inkSecondary)
                }
                Text(stat, style = MaterialTheme.typography.headlineSmall, color = statColor)
            }
            if (progress != null) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(),
                    color = progressColor, trackColor = swiss.bgSurfaceElevated)
            }
        }
    }
}

@Composable
private fun UpcomingChanges(
    substitutions: List<Substitution>,
    loading: Boolean,
    onOpenAll: () -> Unit
) {
    val colors = LocalSwissColors.current
    Surface(onClick = onOpenAll, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
        color = colors.glassFill, border = colors.glassEdge) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Zastępstwa", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                Text("Wszystkie", style = MaterialTheme.typography.labelLarge, color = colors.accent)
            }
            if (substitutions.isEmpty()) {
                Text(if (loading) "Sprawdzam zmiany…" else "Brak nadchodzących zmian",
                    style = MaterialTheme.typography.bodyMedium, color = colors.inkSecondary)
            }
            substitutions.take(3).forEach { sub ->
                HorizontalDivider(color = colors.borderSubtle)
                val title = if (SubstitutionDisplay.freesLesson(sub)) "Zwolnienie" else SubstitutionDisplay.headline(sub)
                Text("${sub.lessonNumber}. lekcja · $title", style = MaterialTheme.typography.titleSmall, color = colors.signal)
                val detail = listOfNotNull(
                    sub.originalSubject, sub.originalTeacher.takeIf { it.isNotBlank() },
                    if (SubstitutionDisplay.freesLesson(sub)) SubstitutionDisplay.info(sub) else SubstitutionDisplay.place(sub),
                    SubstitutionDisplay.notes(sub)
                ).joinToString(" · ")
                if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodyMedium, color = colors.inkSecondary)
            }
        }
    }
}

@Composable
private fun SchoolNews(
    announcements: List<Announcement>,
    onOpenAnnouncement: (String) -> Unit
) {
    val swiss = LocalSwissColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        border = swiss.glassEdge,
        color = swiss.glassFill
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Ogłoszenia", style = MaterialTheme.typography.titleMedium, color = swiss.inkPrimary)
            Spacer(Modifier.height(8.dp))
            announcements.take(3).forEachIndexed { idx, ann ->
                if (idx > 0) {
                    HorizontalDivider(color = swiss.borderSubtle, modifier = Modifier.padding(vertical = 8.dp))
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenAnnouncement(ann.id) }
                ) {
                    Text(
                        text = ann.title,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = swiss.inkPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val excerpt = ann.excerpt.orEmpty()
                    if (excerpt.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = excerpt,
                            style = MaterialTheme.typography.bodySmall,
                            color = swiss.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun DutyConfigDialog(
    initialNumber: Int?,
    initialSize: Int,
    onDismiss: () -> Unit,
    onSave: (Int?, Int) -> Unit
) {
    var numberStr by remember { mutableStateOf(initialNumber?.toString().orEmpty()) }
    var sizeStr by remember { mutableStateOf(initialSize.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ustawienia dyżurnego klasowego") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = numberStr,
                    onValueChange = { numberStr = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Twój numer w dzienniku") },
                    placeholder = { Text("np. 14") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = sizeStr,
                    onValueChange = { sizeStr = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Liczba uczniów w klasie") },
                    placeholder = { Text("30") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val num = numberStr.toIntOrNull()
                val size = sizeStr.toIntOrNull() ?: 30
                onSave(num, size)
            }) {
                Text("Zapisz")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Anuluj")
            }
        }
    )
}
