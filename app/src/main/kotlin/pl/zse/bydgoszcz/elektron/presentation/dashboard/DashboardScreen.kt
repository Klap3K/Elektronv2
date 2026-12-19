package pl.zse.bydgoszcz.elektron.presentation.dashboard

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import pl.zse.bydgoszcz.elektron.domain.model.DashboardCardId
import pl.zse.bydgoszcz.elektron.presentation.common.SafeUrls
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.zse.bydgoszcz.elektron.R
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
        today.format(fmt).uppercase(Locale("pl", "PL"))
    }
    val visibleCards = remember(state.cardOrder) {
        state.cardOrder.filter { it.isVisible }.map { it.id }
    }

    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = { viewModel.refresh() },
        modifier = Modifier
            .fillMaxSize()
            .background(swiss.bgBase)
            .statusBarsPadding()
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .alpha(if (state.ready) 1f else 0f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Editorial Header
            item {
                SwissDashboardHeader(
                    dateLabel = dateLabel,
                    status = state.nextLessonStatus,
                    nextLesson = state.nextLesson,
                    minutesLeft = state.minutesLeft,
                    countdownMinutes = state.countdownMinutes,
                    className = state.className,
                    isSyncing = state.isSyncing,
                    onClickClass = { onOpenTimetable(today) }
                )
            }

            // Update or offline banner (only if active)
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
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("AKTUALIZACJA ${update.versionName}", style = SwissType.monoBadge, color = swiss.signal)
                                Text(
                                    "Dostępna nowa wersja aplikacji",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = swiss.inkPrimary
                                )
                            }
                            Text("Pobierz ›", style = MaterialTheme.typography.labelLarge, color = swiss.signal)
                        }
                    }
                }
            }

            // 2. Inverted Hero Card
            if (state.showNextLesson) {
                item {
                    SwissHeroLessonCard(
                        lesson = state.nextLesson,
                        dayLabel = state.nextLessonDayLabel,
                        status = state.nextLessonStatus,
                        progress = state.lessonProgress,
                        minutesLeft = state.minutesLeft,
                        countdownMinutes = state.countdownMinutes,
                        onOpenTimetable = { onOpenTimetable(state.nextLesson?.date ?: today) }
                    )
                }
            }

            // 3. Bento Grid (respektuje widoczność i kolejność z Ustawień)
            val bentoSet = setOf(
                DashboardCardId.GRADES,
                DashboardCardId.ATTENDANCE,
                DashboardCardId.DUTY,
                DashboardCardId.COUNTDOWN
            )
            val bentoIds = visibleCards.filter { it in bentoSet }
            if (bentoIds.isNotEmpty()) {
                item(key = "bento_grid") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        bentoIds.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pair.forEach { bentoId ->
                                    when (bentoId) {
                                        DashboardCardId.GRADES -> {
                                            SwissBentoTile(
                                                modifier = Modifier.weight(1f),
                                                kicker = "ŚREDNIA OCEN",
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
                                        DashboardCardId.ATTENDANCE -> {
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
                                            SwissBentoTile(
                                                modifier = Modifier.weight(1f),
                                                kicker = "FREKWENCJA",
                                                stat = attStat,
                                                statColor = when {
                                                    att != null && att.totalHours > 0 && att.percentage < 50f -> swiss.signal
                                                    att != null && att.totalHours > 0 -> swiss.safe
                                                    else -> swiss.inkPrimary
                                                },
                                                subtitle = attSubtitle,
                                                progress = att?.takeIf { it.totalHours > 0 }?.let { (it.percentage / 100f).coerceIn(0f, 1f) },
                                                progressColor = if (att != null && att.percentage < 50f) swiss.signal else swiss.safe,
                                                onClick = { onOpenJournal(JournalTab.ATTENDANCE) }
                                            )
                                        }
                                        DashboardCardId.DUTY -> {
                                            val duty = state.duty
                                            val dutyStat = duty?.let {
                                                "${it.currentDutyNumber1.toString().padStart(2, '0')} / ${it.currentDutyNumber2.toString().padStart(2, '0')}"
                                            } ?: "Ustaw"
                                            val dutySub = when {
                                                duty == null -> "Kliknij, aby ustawić"
                                                duty.isDutyToday -> "Twój dyżur dziś!"
                                                else -> "Nr w klasie: ${duty.studentNumber ?: "—"}"
                                            }
                                            SwissBentoTile(
                                                modifier = Modifier.weight(1f),
                                                kicker = "DYŻURNY",
                                                stat = dutyStat,
                                                statColor = if (duty?.isDutyToday == true) swiss.signal else swiss.inkPrimary,
                                                subtitle = dutySub,
                                                highlightBorder = duty?.isDutyToday == true,
                                                onClick = { showDutyConfigDialog = true }
                                            )
                                        }
                                        DashboardCardId.COUNTDOWN -> {
                                            val cd = state.countdown
                                            val daysLeft = cd.daysRemaining
                                            val cdStat = when {
                                                !cd.enabled -> "Wył."
                                                daysLeft > 0 -> "${daysLeft}d"
                                                else -> "Dziś!"
                                            }
                                            SwissBentoTile(
                                                modifier = Modifier.weight(1f),
                                                kicker = "ODLICZANIE",
                                                stat = cdStat,
                                                statColor = if (cd.enabled && daysLeft <= 7) swiss.signal else swiss.inkPrimary,
                                                subtitle = if (cd.enabled) cd.title else "Dotknij, aby włączyć",
                                                onClick = { showCountdownDialog = true }
                                            )
                                        }
                                        else -> Unit
                                    }
                                }
                                if (pair.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // 4-7. Sekcje w kolejności i widoczności wybranej w Ustawieniach -> Układ pulpitu
            visibleCards.forEach { cardId ->
                when (cardId) {
                    DashboardCardId.SUBS -> if (state.showSubstitutions) {
                        item(key = "card_subs") {
                            SwissSubstitutionsSection(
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
                                color = swiss.bgSurface,
                                border = BorderStroke(1.dp, swiss.borderSubtle)
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text("ZADANIA NA DZIŚ", style = SwissType.kicker, color = swiss.inkMuted)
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
                                    color = swiss.bgSurface,
                                    border = BorderStroke(1.dp, swiss.borderSubtle)
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("SPRAWDZIANY I WYDARZENIA", style = SwissType.kicker, color = swiss.inkMuted)
                                            Text("Wszystkie", style = MaterialTheme.typography.labelMedium, color = swiss.signal)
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
                                                    text = ev.subject?.takeIf { it.isNotBlank() }?.let { "$it · ${ev.title}" } ?: ev.title,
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
                            SwissAnnouncementsSection(
                                announcements = state.latestAnnouncements,
                                onOpenAnnouncement = onOpenAnnouncement
                            )
                        }
                    }
                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun SwissDashboardHeader(
    dateLabel: String,
    status: DashboardViewModel.LessonStatus,
    nextLesson: Lesson?,
    minutesLeft: Long?,
    countdownMinutes: Long?,
    className: String?,
    isSyncing: Boolean,
    onClickClass: () -> Unit
) {
    val swiss = LocalSwissColors.current
    val pulseTransition = rememberInfiniteTransition(label = "liveDot")
    val dotAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "dotAlpha"
    )

    val statusText = when (status) {
        DashboardViewModel.LessonStatus.Now -> {
            val num = nextLesson?.number?.let { "LEKCJA $it" } ?: "TRWA LEKCJA"
            val mins = minutesLeft?.let { " · $it MIN" } ?: ""
            "$num$mins"
        }
        DashboardViewModel.LessonStatus.Break -> {
            val mins = countdownMinutes?.let { "ZA $it MIN" } ?: "PRZERWA"
            "PRZERWA · $mins"
        }
        DashboardViewModel.LessonStatus.Next -> {
            val mins = countdownMinutes?.let { "ZA $it MIN" } ?: "NASTĘPNA"
            "KOLEJNA · $mins"
        }
        DashboardViewModel.LessonStatus.None -> if (isSyncing) "SYNCHRONIZACJA..." else "BRAK AKTYWNYCH ZAJĘĆ"
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_logo),
                contentDescription = "Elektron",
                colorFilter = ColorFilter.tint(swiss.inkPrimary),
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = dateLabel,
                    style = SwissType.kicker,
                    color = swiss.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (status == DashboardViewModel.LessonStatus.Now) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .alpha(dotAlpha)
                                .clip(CircleShape)
                                .background(swiss.accent)
                        )
                    }
                    Text(
                        text = statusText,
                        style = SwissType.monoBadge.copy(fontSize = 11.sp),
                        color = if (status == DashboardViewModel.LessonStatus.Now) swiss.accent else swiss.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (!className.isNullOrBlank()) {
            Surface(
                onClick = onClickClass,
                shape = RoundedCornerShape(999.dp),
                color = swiss.bgSurfaceElevated,
                border = BorderStroke(1.dp, swiss.borderSubtle)
            ) {
                Text(
                    text = className,
                    style = SwissType.monoNumber.copy(fontWeight = FontWeight.Bold),
                    color = swiss.inkPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun SwissHeroLessonCard(
    lesson: Lesson?,
    dayLabel: String?,
    status: DashboardViewModel.LessonStatus,
    progress: Float?,
    minutesLeft: Long?,
    countdownMinutes: Long?,
    onOpenTimetable: () -> Unit
) {
    val swiss = LocalSwissColors.current
    val inverted = lesson != null
    val cardBg = if (inverted) swiss.heroBg else swiss.bgSurface
    val cardInk = if (inverted) swiss.inkOnLight else swiss.inkPrimary
    val cardSubInk = if (inverted) swiss.inkOnLight.copy(alpha = 0.65f) else swiss.inkSecondary

    Surface(
        onClick = onOpenTimetable,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = cardBg,
        border = if (inverted) null else BorderStroke(1.dp, swiss.borderSubtle)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            if (lesson == null) {
                Text("PLAN LEKCJI", style = SwissType.kicker, color = swiss.inkMuted)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Brak nadchodzących lekcji",
                    style = MaterialTheme.typography.titleLarge,
                    color = swiss.inkPrimary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Dotknij, aby otworzyć pełny plan tygodniowy.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = swiss.inkSecondary
                )
            } else {
                val mainGroup = lesson.groups.firstOrNull()
                val subject = mainGroup?.subject?.takeIf { it.isNotBlank() } ?: lesson.note ?: "Lekcja"
                val room = mainGroup?.room?.takeIf { it.isNotBlank() }
                val teacher = (mainGroup?.teacherFullName ?: mainGroup?.teacherCode)?.takeIf { it.isNotBlank() }

                val statusBadge = when (status) {
                    DashboardViewModel.LessonStatus.Now -> "TRWA TERAZ"
                    DashboardViewModel.LessonStatus.Break -> "PRZERWA · NASTĘPNA"
                    DashboardViewModel.LessonStatus.Next -> dayLabel?.uppercase(Locale("pl", "PL")) ?: "NASTĘPNA"
                    DashboardViewModel.LessonStatus.None -> "PLAN"
                } + (room?.let { " · SALA $it" } ?: "")

                val isCustomHero = swiss.heroBg != pl.zse.bydgoszcz.elektron.presentation.common.theme.OledSwissColors.heroBg &&
                    swiss.heroBg != pl.zse.bydgoszcz.elektron.presentation.common.theme.LightSwissColors.heroBg
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = statusBadge,
                        style = SwissType.monoBadge.copy(fontWeight = FontWeight.Bold),
                        color = when {
                            isCustomHero -> cardInk
                            status == DashboardViewModel.LessonStatus.Now || lesson.substitution != null -> swiss.signal
                            else -> cardSubInk
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .border(1.dp, cardInk.copy(alpha = 0.28f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = lesson.number.toString().padStart(2, '0'),
                            style = SwissType.monoNumber.copy(fontWeight = FontWeight.Bold),
                            color = cardInk
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                Text(
                    text = subject,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 28.sp
                    ),
                    color = cardInk,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(Modifier.height(4.dp))

                val meta = buildString {
                    append("${lesson.timeFrom} – ${lesson.timeTo}")
                    teacher?.let { append(" · $it") }
                }
                Text(
                    text = meta,
                    style = SwissType.monoTime,
                    color = cardSubInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (status == DashboardViewModel.LessonStatus.Now && progress != null) {
                    Spacer(Modifier.height(14.dp))
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = if (isCustomHero) cardInk else swiss.signal,
                        trackColor = cardInk.copy(alpha = 0.14f)
                    )
                }

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = cardInk.copy(alpha = 0.12f))
                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val leftFooter = when (status) {
                        DashboardViewModel.LessonStatus.Now -> minutesLeft?.let { "Zostało $it min" } ?: "W trakcie"
                        DashboardViewModel.LessonStatus.Break, DashboardViewModel.LessonStatus.Next ->
                            countdownMinutes?.let { "Start za $it min" } ?: (dayLabel ?: "Nadchodząca")
                        DashboardViewModel.LessonStatus.None -> dayLabel ?: ""
                    }
                    Text(
                        text = leftFooter,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = cardInk
                    )
                    Text(
                        text = "Pełny plan ›",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = cardSubInk
                    )
                }
            }
        }
    }
}

@Composable
private fun SwissBentoTile(
    kicker: String,
    stat: String,
    statColor: Color,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    progress: Float? = null,
    progressColor: Color = Color.Unspecified,
    highlightBorder: Boolean = false
) {
    val swiss = LocalSwissColors.current
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = swiss.bgSurface,
        border = BorderStroke(1.dp, if (highlightBorder) swiss.signalBorder else swiss.borderSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Text(
                text = kicker,
                style = SwissType.kicker,
                color = swiss.inkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stat,
                style = SwissType.bentoStat,
                color = statColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (progress != null) {
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = progressColor,
                    trackColor = swiss.bgSurfaceElevated
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = swiss.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SwissSubstitutionsSection(
    substitutions: List<Substitution>,
    onOpenAll: () -> Unit
) {
    val swiss = LocalSwissColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = swiss.bgSurface,
        border = BorderStroke(1.dp, swiss.borderSubtle)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenAll),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ZASTĘPSTWA · NADCHODZĄCE (${substitutions.size})",
                    style = SwissType.kicker,
                    color = if (substitutions.isNotEmpty()) swiss.signal else swiss.inkMuted
                )
                Text(
                    text = "Wszystkie ›",
                    style = MaterialTheme.typography.labelMedium,
                    color = swiss.inkSecondary
                )
            }

            Spacer(Modifier.height(10.dp))

            if (substitutions.isEmpty()) {
                Text(
                    text = "Brak aktywnych zastępstw dla Twojej klasy.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = swiss.inkSecondary
                )
            } else {
                substitutions.take(4).forEachIndexed { idx, sub ->
                    if (idx > 0) {
                        HorizontalDivider(color = swiss.borderSubtle, modifier = Modifier.padding(vertical = 8.dp))
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenAll),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = sub.lessonNumber.toString().padStart(2, '0'),
                            style = SwissType.monoNumber.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp),
                            color = swiss.signal,
                            modifier = Modifier.width(26.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            val cancelled = sub.roomOrInfo.contains("odwoł", ignoreCase = true) ||
                                sub.roomOrInfo.contains("zwoln", ignoreCase = true)
                            Text(
                                text = SubstitutionDisplay.headline(sub),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = swiss.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val detail = buildString {
                                if (!sub.originalSubject.isNullOrBlank()) append("Za: ${sub.originalSubject} · ")
                                append(sub.originalTeacher)
                                SubstitutionDisplay.place(sub)?.let { append(" · $it") }
                            }
                            if (detail.isNotBlank()) {
                                Text(
                                    text = detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = swiss.inkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        val isCancelled = sub.roomOrInfo.contains("odwoł", ignoreCase = true) ||
                            sub.roomOrInfo.contains("zwoln", ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isCancelled) swiss.bgSurfaceElevated else swiss.signalTint,
                            border = BorderStroke(1.dp, swiss.signalBorder)
                        ) {
                            Text(
                                text = if (isCancelled) "ODWOŁANA" else "ZMIANA",
                                style = SwissType.monoBadge,
                                color = swiss.signal,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SwissAnnouncementsSection(
    announcements: List<Announcement>,
    onOpenAnnouncement: (String) -> Unit
) {
    val swiss = LocalSwissColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = swiss.bgSurface,
        border = BorderStroke(1.dp, swiss.borderSubtle)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("OGŁOSZENIA ZSE", style = SwissType.kicker, color = swiss.inkMuted)
            Spacer(Modifier.height(10.dp))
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
