package pl.zse.bydgoszcz.elektron.presentation.journal

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.zse.bydgoszcz.elektron.domain.model.ClassificationAverages
import pl.zse.bydgoszcz.elektron.domain.model.GradeCalculator
import pl.zse.bydgoszcz.elektron.domain.model.OverallAttendance
import pl.zse.bydgoszcz.elektron.domain.model.SchoolEvent
import pl.zse.bydgoszcz.elektron.domain.model.SchoolEventType
import pl.zse.bydgoszcz.elektron.domain.model.StudentGrade
import pl.zse.bydgoszcz.elektron.domain.model.SubjectAttendance
import pl.zse.bydgoszcz.elektron.domain.model.SubjectClassificationSummary
import pl.zse.bydgoszcz.elektron.domain.model.SubjectGradesSummary
import pl.zse.bydgoszcz.elektron.domain.model.VirtualGrade
import pl.zse.bydgoszcz.elektron.domain.model.VulcanAccount
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import pl.zse.bydgoszcz.elektron.presentation.attendance.AttendanceViewModel
import pl.zse.bydgoszcz.elektron.presentation.calendar.CalendarViewModel
import pl.zse.bydgoszcz.elektron.presentation.calendar.EDU_VULCAN_CACHED_DATA_AVAILABLE
import pl.zse.bydgoszcz.elektron.presentation.calendar.EDU_VULCAN_SESSION_EXPIRED
import pl.zse.bydgoszcz.elektron.presentation.calendar.EDU_VULCAN_SIGN_IN_AGAIN
import pl.zse.bydgoszcz.elektron.presentation.calendar.EDU_VULCAN_SYNC_WARNING
import pl.zse.bydgoszcz.elektron.presentation.calendar.EduVulcanLoginDialog
import pl.zse.bydgoszcz.elektron.presentation.common.NumberFormatting
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalSwissColors
import pl.zse.bydgoszcz.elektron.presentation.common.theme.SwissType
import pl.zse.bydgoszcz.elektron.presentation.grades.GradeSubjectField
import pl.zse.bydgoszcz.elektron.presentation.grades.GradesViewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class JournalTab(val label: String) {
    GRADES("Oceny"),
    ATTENDANCE("Frekwencja"),
    EXAMS("Sprawdziany"),
    MESSAGES("Wiadomości")
}

private enum class GradesViewMode(val label: String) {
    PARTIAL("Cząstkowe"),
    CLASSIFICATION("Roczne i semestralne")
}

@Composable
fun JournalScreen(
    initialTab: JournalTab = JournalTab.GRADES,
    tabRequestKey: Int = 0,
    onOpenEventDate: (LocalDate) -> Unit = {},
    onOpenAnnouncements: () -> Unit = {},
    gradesViewModel: GradesViewModel = hiltViewModel(),
    attendanceViewModel: AttendanceViewModel = hiltViewModel(),
    calendarViewModel: CalendarViewModel = hiltViewModel()
) {
    val swiss = LocalSwissColors.current
    var activeTab by rememberSaveable { mutableStateOf(initialTab) }

    LaunchedEffect(initialTab, tabRequestKey) {
        activeTab = initialTab
    }

    val vulcanAccount by gradesViewModel.vulcanAccount.collectAsStateWithLifecycle()
    val gradesSyncing by gradesViewModel.isSyncing.collectAsStateWithLifecycle()
    val attendanceSyncing by attendanceViewModel.isSyncing.collectAsStateWithLifecycle()
    val calendarSyncing by calendarViewModel.isSyncing.collectAsStateWithLifecycle()
    val eduVulcanReauthRequired by calendarViewModel.eduVulcanReauthRequired.collectAsStateWithLifecycle()
    val lastSyncError by calendarViewModel.lastSyncError.collectAsStateWithLifecycle()
    val isAnySyncing = gradesSyncing || attendanceSyncing || calendarSyncing
    val reauthAccount = vulcanAccount?.takeIf { it.isEduVulcan && eduVulcanReauthRequired }
    val needsReauth = reauthAccount != null
    val requiresLogin = vulcanAccount == null || needsReauth

    var showEduVulcanLogin by remember { mutableStateOf(false) }
    val openLogin = { showEduVulcanLogin = true }

    if (showEduVulcanLogin) {
        EduVulcanLoginDialog(
            onDismiss = { showEduVulcanLogin = false },
            onSessionConnected = { session ->
                showEduVulcanLogin = false
                gradesViewModel.connectAndImportEduVulcan(session)
            },
            initialUsername = vulcanAccount?.loginUsername.orEmpty(),
            reauthenticateAccount = reauthAccount
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(swiss.bgBase)
            .statusBarsPadding()
    ) {
        // Editorial header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "DZIENNIK · EDUVULCAN",
                    style = SwissType.kicker,
                    color = swiss.inkMuted
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = vulcanAccount?.pupilName?.takeIf { it.isNotBlank() } ?: "Tryb lokalny",
                    style = MaterialTheme.typography.titleLarge,
                    color = swiss.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                onClick = {
                    if (requiresLogin) {
                        openLogin()
                    } else {
                        when (activeTab) {
                            JournalTab.GRADES -> gradesViewModel.importFromEduVulcan()
                            JournalTab.ATTENDANCE -> attendanceViewModel.refresh()
                            JournalTab.EXAMS, JournalTab.MESSAGES -> calendarViewModel.sync()
                        }
                    }
                },
                enabled = !isAnySyncing,
                shape = RoundedCornerShape(999.dp),
                color = swiss.bgSurfaceElevated,
                border = BorderStroke(1.dp, if (requiresLogin) swiss.signalBorder else swiss.borderSubtle)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isAnySyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = swiss.inkPrimary
                        )
                    } else if (!requiresLogin) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = null,
                            tint = swiss.inkPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Text(
                        text = when {
                            isAnySyncing && requiresLogin -> "Łączenie…"
                            needsReauth -> EDU_VULCAN_SIGN_IN_AGAIN
                            vulcanAccount == null -> "Połącz"
                            else -> "Synchronizuj"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (requiresLogin) swiss.signal else swiss.inkPrimary
                    )
                }
            }
        }

        if (needsReauth || (activeTab != JournalTab.GRADES && lastSyncError != null && !isAnySyncing)) {
            Text(
                text = if (needsReauth) {
                    "$EDU_VULCAN_SESSION_EXPIRED $EDU_VULCAN_CACHED_DATA_AVAILABLE"
                } else {
                    EDU_VULCAN_SYNC_WARNING
                },
                style = MaterialTheme.typography.bodyMedium,
                color = swiss.signal,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
            )
        }

        // 4-segment Swiss control
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(swiss.bgSurface)
                .border(1.dp, swiss.borderSubtle, RoundedCornerShape(14.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            JournalTab.entries.forEach { tab ->
                val selected = tab == activeTab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) swiss.heroBg else Color.Transparent)
                        .clickable { activeTab = tab }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) swiss.inkOnLight else swiss.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        when (activeTab) {
            JournalTab.GRADES -> GradesTabContent(
                viewModel = gradesViewModel,
                onRequestLogin = openLogin.takeUnless { needsReauth }
            )
            JournalTab.ATTENDANCE -> AttendanceTabContent(
                viewModel = attendanceViewModel,
                onRequestLogin = openLogin.takeUnless { needsReauth }
            )
            JournalTab.EXAMS -> ExamsTabContent(
                viewModel = calendarViewModel,
                onOpenEventDate = onOpenEventDate,
                onRequestLogin = openLogin.takeUnless { needsReauth }
            )
            JournalTab.MESSAGES -> MessagesTabContent(
                vulcanAccount = vulcanAccount,
                needsReauth = needsReauth,
                isSyncing = calendarSyncing,
                onSync = { calendarViewModel.sync() },
                onRequestLogin = openLogin,
                onOpenAnnouncements = onOpenAnnouncements
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GradesTabContent(
    viewModel: GradesViewModel,
    onRequestLogin: (() -> Unit)?
) {
    val swiss = LocalSwissColors.current
    val summaries by viewModel.subjectSummaries.collectAsStateWithLifecycle()
    val overallAvg by viewModel.overallAverage.collectAsStateWithLifecycle()
    val virtualGrades by viewModel.virtualGrades.collectAsStateWithLifecycle()
    val overallSimAvg by viewModel.overallSimulatedAverage.collectAsStateWithLifecycle()
    val availablePeriods by viewModel.availablePeriods.collectAsStateWithLifecycle()
    val selectedPeriod by viewModel.selectedPeriod.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val classificationSummaries by viewModel.classificationSummaries.collectAsStateWithLifecycle()
    val classificationAverages by viewModel.classificationAverages.collectAsStateWithLifecycle()

    var viewMode by rememberSaveable { mutableStateOf(GradesViewMode.PARTIAL) }
    var expandedSubject by remember { mutableStateOf<String?>(null) }
    var addDialogMode by remember { mutableStateOf<AddGradeMode?>(null) }
    var prefillSubject by remember { mutableStateOf("") }

    val activePeriod = selectedPeriod ?: summaries.firstOrNull()?.periodNumber ?: availablePeriods.lastOrNull() ?: 1

    addDialogMode?.let { mode ->
        SwissAddGradeDialog(
            mode = mode,
            initialSubject = prefillSubject,
            existingSubjects = summaries.map { it.subject },
            onDismiss = { addDialogMode = null },
            onConfirm = { subj, valStr, weight, desc ->
                if (mode == AddGradeMode.VIRTUAL) {
                    viewModel.addVirtualGrade(subj, valStr, weight, desc)
                } else {
                    viewModel.addManualGrade(subj, valStr, weight, "Własny wpis", desc)
                }
                addDialogMode = null
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(swiss.bgSurface)
                    .border(1.dp, swiss.borderSubtle, RoundedCornerShape(12.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                GradesViewMode.entries.forEach { mode ->
                    val selected = mode == viewMode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (selected) swiss.bgSurfaceElevated else Color.Transparent)
                            .clickable { viewMode = mode }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (selected) swiss.inkPrimary else swiss.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (viewMode == GradesViewMode.CLASSIFICATION) {
            item {
                SwissClassificationHeroCard(averages = classificationAverages)
            }
            if (classificationSummaries.isEmpty()) {
                item {
                    SwissEmptyJournalState(
                        title = "Brak ocen klasyfikacyjnych",
                        subtitle = if (onRequestLogin == null) "Zsynchronizuj dziennik, aby pobrać oceny semestralne, roczne i proponowane."
                        else "Połącz konto eduVULCAN, aby pobrać oceny semestralne, roczne i proponowane.",
                        ctaLabel = "Połącz eduVULCAN",
                        onCtaClick = onRequestLogin
                    )
                }
            } else {
                items(classificationSummaries, key = { "cls_${it.subject}" }) { item ->
                    SwissClassificationSubjectCard(summary = item)
                }
            }
        } else {
            // Summary Hero Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = swiss.bgSurface,
                border = BorderStroke(1.dp, swiss.borderSubtle)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column {
                            Text("ŚREDNIA WAŻONA", style = SwissType.kicker, color = swiss.inkMuted)
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = overallAvg?.let { NumberFormatting.format("%.2f", it) } ?: "—",
                                    style = SwissType.bentoStat,
                                    color = swiss.inkPrimary
                                )
                                if (overallSimAvg != null) {
                                    Text(
                                        text = "→ ${NumberFormatting.format("%.2f", overallSimAvg)}",
                                        style = SwissType.monoNumber.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                                        color = swiss.safe,
                                        modifier = Modifier.padding(bottom = 3.dp)
                                    )
                                }
                            }
                        }

                        // Period pills
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            availablePeriods.forEach { period ->
                                val active = period == activePeriod
                                Surface(
                                    onClick = { viewModel.selectPeriod(period) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (active) swiss.heroBg else swiss.bgSurfaceElevated,
                                    border = BorderStroke(1.dp, if (active) swiss.heroBg else swiss.borderSubtle)
                                ) {
                                    Text(
                                        text = "OKR $period",
                                        style = SwissType.monoBadge,
                                        color = if (active) swiss.inkOnLight else swiss.inkSecondary,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                prefillSubject = ""
                                addDialogMode = AddGradeMode.VIRTUAL
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, swiss.borderSubtle),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = swiss.inkPrimary)
                            Spacer(Modifier.width(4.dp))
                            Text("Symuluj ocenę", color = swiss.inkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = {
                                prefillSubject = ""
                                addDialogMode = AddGradeMode.MANUAL
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, swiss.borderSubtle),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = swiss.inkSecondary)
                            Spacer(Modifier.width(4.dp))
                            Text("Wpis własny", color = swiss.inkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    if (virtualGrades.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        TextButton(
                            onClick = { viewModel.clearVirtualGrades() },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Text(
                                "Wyczyść symulacje (${virtualGrades.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = swiss.signal
                            )
                        }
                    }
                }
            }
        }

        if (!statusMessage.isNullOrBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = swiss.bgSurfaceElevated,
                    border = BorderStroke(1.dp, swiss.borderSubtle)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = statusMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = swiss.inkPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { viewModel.consumeStatusMessage() }) {
                            Icon(Icons.Filled.Close, contentDescription = "Zamknij", tint = swiss.inkMuted, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        if (summaries.isEmpty()) {
            item {
                SwissEmptyJournalState(
                    title = "Brak ocen w wybranym okresie",
                    subtitle = if (onRequestLogin == null) "Możesz dodać własną ocenę lub wybrać inny okres."
                    else "Połącz konto eduVULCAN albo dodaj własną ocenę, aby obliczyć średnią ważoną.",
                    ctaLabel = "Połącz eduVULCAN",
                    onCtaClick = onRequestLogin
                )
            }
        } else {
            items(summaries, key = { it.subject }) { summary ->
                val subjectVirtuals = virtualGrades.filter { it.subject.equals(summary.subject, ignoreCase = true) }
                val simAvg = if (subjectVirtuals.isNotEmpty()) {
                    GradeCalculator.calculateWeightedAverageWithVirtual(summary.grades, subjectVirtuals)
                } else null
                val expanded = expandedSubject == summary.subject

                SwissSubjectGradesCard(
                    summary = summary,
                    virtuals = subjectVirtuals,
                    simulatedAvg = simAvg,
                    expanded = expanded,
                    onToggleExpand = {
                        expandedSubject = if (expanded) null else summary.subject
                    },
                    onAddVirtual = {
                        prefillSubject = summary.subject
                        addDialogMode = AddGradeMode.VIRTUAL
                    },
                    onRemoveVirtual = { viewModel.removeVirtualGrade(it) },
                    onDeleteManualGrade = { viewModel.deleteGrade(it) }
                )
            }
        }
        }
    }
}

@Composable
private fun SwissClassificationHeroCard(averages: ClassificationAverages) {
    val swiss = LocalSwissColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = swiss.bgSurface,
        border = BorderStroke(1.dp, swiss.borderSubtle)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("ŚREDNIA ROCZNA", style = SwissType.kicker, color = swiss.inkMuted)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = averages.annualFinalAverage?.let { NumberFormatting.format("%.2f", it) } ?: "—",
                        style = SwissType.bentoStat,
                        color = swiss.inkPrimary
                    )
                    val annualCountNote = if (averages.annualFinalCount > 0) {
                        "z ${averages.annualFinalCount}/${averages.totalCountableSubjects} ocen rocznych"
                    } else {
                        "brak ocen rocznych"
                    }
                    Text(annualCountNote, style = MaterialTheme.typography.bodySmall, color = swiss.inkSecondary)
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text("PROPONOWANA ROCZNA", style = SwissType.kicker, color = swiss.inkMuted)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = averages.annualProposedAverage?.let { NumberFormatting.format("%.2f", it) } ?: "—",
                        style = SwissType.monoNumber.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
                        color = swiss.inkPrimary
                    )
                    if (averages.annualProposedCount > 0) {
                        Text(
                            text = "z ${averages.annualProposedCount}/${averages.totalCountableSubjects} przedm.",
                            style = MaterialTheme.typography.bodySmall,
                            color = swiss.inkSecondary
                        )
                    }
                }
            }

            if (averages.periodAverages.isNotEmpty()) {
                HorizontalDivider(color = swiss.borderSubtle)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("ŚREDNIE SEMESTRALNE", style = SwissType.kicker, color = swiss.inkMuted)
                    averages.periodAverages.forEach { pAvg ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Semestr ${pAvg.periodNumber}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = swiss.inkPrimary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Prop: ${pAvg.proposedAverage?.let { NumberFormatting.format("%.2f", it) } ?: "—"}",
                                    style = SwissType.monoBadge,
                                    color = swiss.inkSecondary
                                )
                                Text(
                                    text = "Sem: ${pAvg.finalAverage?.let { NumberFormatting.format("%.2f", it) } ?: "—"}",
                                    style = SwissType.monoBadge.copy(fontWeight = FontWeight.Bold),
                                    color = swiss.inkPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SwissClassificationSubjectCard(summary: SubjectClassificationSummary) {
    val swiss = LocalSwissColors.current
    val isConduct = summary.subject.equals("Zachowanie", ignoreCase = true)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = swiss.bgSurface,
        border = BorderStroke(1.dp, swiss.borderSubtle)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = summary.subject,
                    style = MaterialTheme.typography.titleMedium,
                    color = swiss.inkPrimary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isConduct) {
                    Text(
                        text = "poza średnią",
                        style = SwissType.monoBadge,
                        color = swiss.inkMuted
                    )
                }
            }

            summary.periodGrades.forEach { pg ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Semestr ${pg.periodNumber}",
                        style = MaterialTheme.typography.bodySmall,
                        color = swiss.inkSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        ClassificationGradePill(label = "Prop.", value = pg.proposedGrade)
                        ClassificationGradePill(label = "Sem.", value = pg.finalGrade, emphasized = true)
                    }
                }
            }

            HorizontalDivider(color = swiss.borderSubtle.copy(alpha = 0.6f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Roczna",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = swiss.inkPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    ClassificationGradePill(label = "Prop.", value = summary.annualProposedGrade)
                    ClassificationGradePill(label = "Roczna", value = summary.annualFinalGrade, emphasized = true)
                }
            }
        }
    }
}

@Composable
private fun ClassificationGradePill(
    label: String,
    value: String?,
    emphasized: Boolean = false
) {
    val swiss = LocalSwissColors.current
    val clean = value?.takeIf { it.isNotBlank() }
    val num = GradeCalculator.parseNumericGrade(clean)
    val bg = when {
        clean == null -> swiss.bgSurfaceElevated
        num != null && num >= 4.75 -> swiss.safe.copy(alpha = 0.14f)
        num != null && num < 2.0 -> swiss.signalTint
        else -> swiss.bgSurfaceElevated
    }
    val border = when {
        clean == null -> swiss.borderSubtle
        num != null && num >= 4.75 -> swiss.safe.copy(alpha = 0.40f)
        num != null && num < 2.0 -> swiss.signalBorder
        else -> swiss.borderSubtle
    }
    val textColor = when {
        clean == null -> swiss.inkMuted
        num != null && num >= 4.75 -> swiss.safe
        num != null && num < 2.0 -> swiss.signal
        else -> swiss.inkPrimary
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = SwissType.monoBadge,
                color = swiss.inkMuted
            )
            Text(
                text = clean ?: "—",
                style = SwissType.monoBadge.copy(
                    fontWeight = if (emphasized || clean != null) FontWeight.Bold else FontWeight.Normal
                ),
                color = textColor
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SwissSubjectGradesCard(
    summary: SubjectGradesSummary,
    virtuals: List<VirtualGrade>,
    simulatedAvg: Double?,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onAddVirtual: () -> Unit,
    onRemoveVirtual: (String) -> Unit,
    onDeleteManualGrade: (String) -> Unit
) {
    val swiss = LocalSwissColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = swiss.bgSurface,
        border = BorderStroke(1.dp, if (expanded) swiss.borderActive else swiss.borderSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpand)
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = summary.subject,
                        style = MaterialTheme.typography.titleMedium,
                        color = swiss.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = buildString {
                        append("${summary.grades.size} ocen")
                        summary.proposedGrade?.takeIf { it.isNotBlank() }?.let { append(" · prop. $it") }
                        summary.finalGrade?.takeIf { it.isNotBlank() }?.let { append(" · sem. $it") }
                        summary.annualProposedGrade?.takeIf { it.isNotBlank() }?.let { append(" · prop. roczna $it") }
                        summary.annualFinalGrade?.takeIf { it.isNotBlank() }?.let { append(" · roczna $it") }
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = swiss.inkSecondary
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(horizontalAlignment = Alignment.End) {
                        val displayAvg = simulatedAvg ?: summary.average
                        Text(
                            text = displayAvg?.let { NumberFormatting.format("%.2f", it) } ?: "—",
                            style = SwissType.monoNumber.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                            color = if (simulatedAvg != null) swiss.safe else swiss.inkPrimary
                        )
                        if (simulatedAvg != null && summary.average != null) {
                            Text(
                                text = "było ${NumberFormatting.format("%.2f", summary.average)}",
                                style = SwissType.monoBadge,
                                color = swiss.inkMuted
                            )
                        }
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = swiss.inkMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (summary.grades.isNotEmpty() || virtuals.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    summary.grades.forEach { g ->
                        SwissGradeChip(grade = g)
                    }
                    virtuals.forEach { v ->
                        Surface(
                            onClick = { onRemoveVirtual(v.id) },
                            shape = RoundedCornerShape(8.dp),
                            color = swiss.signalTint,
                            border = BorderStroke(1.dp, swiss.signalBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = v.value,
                                    style = SwissType.monoNumber.copy(fontWeight = FontWeight.Bold),
                                    color = swiss.signal
                                )
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = "Usuń symulację",
                                    tint = swiss.signal,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    HorizontalDivider(color = swiss.borderSubtle)
                    Spacer(Modifier.height(10.dp))
                    summary.grades.forEach { g ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = g.description?.takeIf { it.isNotBlank() } ?: g.category ?: "Ocena",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = swiss.inkPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${g.dateText ?: ""} · waga ${NumberFormatting.format("%.1f", g.weight)}",
                                    style = SwissType.monoBadge,
                                    color = swiss.inkMuted
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = g.value,
                                    style = SwissType.monoNumber.copy(fontWeight = FontWeight.Bold),
                                    color = swiss.inkPrimary
                                )
                                if (g.id.startsWith("manual_")) {
                                    IconButton(
                                        onClick = { onDeleteManualGrade(g.id) }
                                    ) {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = "Usuń",
                                            tint = swiss.signal,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onAddVirtual,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, swiss.borderSubtle),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(15.dp), tint = swiss.inkPrimary)
                        Spacer(Modifier.width(4.dp))
                        Text("Symuluj kolejną ocenę", color = swiss.inkPrimary, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun SwissGradeChip(grade: StudentGrade) {
    val swiss = LocalSwissColors.current
    val trimmed = grade.value.trim()
    val numeric = GradeCalculator.parseNumericGrade(trimmed)
    val isFailing = numeric != null && numeric < 2.0
    val isHigh = numeric != null && numeric >= 5.0

    val bg = when {
        isFailing -> swiss.signalTint
        isHigh -> swiss.safe.copy(alpha = 0.14f)
        else -> swiss.bgSurfaceElevated
    }
    val border = when {
        isFailing -> swiss.signalBorder
        isHigh -> swiss.safe.copy(alpha = 0.40f)
        else -> swiss.borderSubtle
    }
    val fg = when {
        isFailing -> swiss.signal
        isHigh -> swiss.safe
        else -> swiss.inkPrimary
    }

    val weightLabel = remember(grade.weight) {
        if (grade.weight % 1.0 == 0.0) {
            "×${grade.weight.toInt()}"
        } else {
            "×${NumberFormatting.format("%.1f", grade.weight)}"
        }
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = trimmed.ifBlank { "?" },
                style = SwissType.monoNumber.copy(fontWeight = FontWeight.Bold, fontSize = 13.sp),
                color = fg
            )
            Text(
                text = weightLabel,
                style = SwissType.monoBadge.copy(fontSize = 9.sp, fontWeight = FontWeight.Medium),
                color = fg.copy(alpha = 0.65f),
                modifier = Modifier.padding(bottom = 1.dp)
            )
        }
    }
}

@Composable
private fun AttendanceTabContent(
    viewModel: AttendanceViewModel,
    onRequestLogin: (() -> Unit)?
) {
    val swiss = LocalSwissColors.current
    val overall by viewModel.overallAttendance.collectAsStateWithLifecycle()
    val simulation by viewModel.simulationState.collectAsStateWithLifecycle()
    val targetThreshold by viewModel.targetThresholdPercent.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (overall == null || overall?.totalHours == 0) {
            item {
                SwissEmptyJournalState(
                    title = "Brak danych o frekwencji",
                    subtitle = onRequestLogin?.let {
                        "Połącz konto eduVULCAN, aby zobaczyć procent obecności i bezpieczny zapas godzin."
                    },
                    ctaLabel = "Połącz eduVULCAN",
                    onCtaClick = onRequestLogin
                )
            }
        } else {
            val data = overall!!
            val balance = data.balance(targetThreshold)
            val simPct = simulation.simulatedOverallPercentage ?: data.percentage

            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = swiss.bgSurface,
                    border = BorderStroke(1.dp, swiss.borderSubtle)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column {
                                Text("FREKWENCJA OGÓLNA", style = SwissType.kicker, color = swiss.inkMuted)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "${NumberFormatting.format("%.1f", simPct)}%",
                                    style = SwissType.bentoStat,
                                    color = if (simPct < 50f) swiss.signal else swiss.inkPrimary
                                )
                                Text(
                                    text = "${data.presentCount} / ${data.totalHours} godzin obecnych",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = swiss.inkSecondary
                                )
                            }

                            // Trzy stany, nie dwa: dokładnie na progu zapas wynosi 0 godzin i nie
                            // wolno wtedy pokazywać "-0H DO PROGU" ani czerwieni (błąd z 2.2.8).
                            val atTarget = !balance.isBelowTarget && balance.maxMissableToTarget == 0
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = when {
                                    balance.maxMissableToTarget > 0 -> swiss.safe.copy(alpha = 0.14f)
                                    atTarget -> swiss.bgSurfaceElevated
                                    else -> swiss.signalTint
                                },
                                border = BorderStroke(
                                    1.dp,
                                    when {
                                        balance.maxMissableToTarget > 0 -> swiss.safe.copy(alpha = 0.40f)
                                        atTarget -> swiss.borderSubtle
                                        else -> swiss.signalBorder
                                    }
                                )
                            ) {
                                Text(
                                    text = when {
                                        balance.maxMissableToTarget > 0 -> "+${balance.maxMissableToTarget}H ZAPASU"
                                        atTarget -> "NA PROGU"
                                        else -> "-${balance.recoveryNeededToTarget}H DO PROGU"
                                    },
                                    style = SwissType.monoBadge,
                                    color = when {
                                        balance.maxMissableToTarget > 0 -> swiss.safe
                                        atTarget -> swiss.inkSecondary
                                        else -> swiss.signal
                                    },
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { (simPct / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = if (simPct < 50f) swiss.signal else swiss.safe,
                            trackColor = swiss.bgSurfaceElevated
                        )

                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SwissAttendanceStatPill("Obecności", "${data.presentHours}h", swiss.inkPrimary, Modifier.weight(1f))
                            SwissAttendanceStatPill("Spóźnienia", "${data.lateHours}h", swiss.inkSecondary, Modifier.weight(1f))
                            SwissAttendanceStatPill("Uspraw.", "${data.excusedHours}h", swiss.safe, Modifier.weight(1f))
                            SwissAttendanceStatPill("Nieuspraw.", "${data.absentHours}h", if (data.absentHours > 0) swiss.signal else swiss.inkMuted, Modifier.weight(1f))
                        }

                        Spacer(Modifier.height(14.dp))
                        Text("PRÓG DOCELOWY", style = SwissType.kicker, color = swiss.inkMuted)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(50, 65, 75, 85).forEach { pct ->
                                val selected = pct == targetThreshold
                                Surface(
                                    onClick = { viewModel.setTargetThresholdPercent(pct) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (selected) swiss.heroBg else swiss.bgSurfaceElevated,
                                    border = BorderStroke(1.dp, if (selected) swiss.heroBg else swiss.borderSubtle)
                                ) {
                                    Text(
                                        text = "$pct%",
                                        style = SwissType.monoBadge,
                                        color = if (selected) swiss.inkOnLight else swiss.inkSecondary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Symuluj opuszczone godziny: +${simulation.simulatedMissedHours}h",
                                style = MaterialTheme.typography.bodySmall,
                                color = swiss.inkSecondary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(
                                    onClick = { viewModel.setSimulatedMissed((simulation.simulatedMissedHours - 1).coerceAtLeast(0)) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = swiss.bgSurfaceElevated,
                                    border = BorderStroke(1.dp, swiss.borderSubtle)
                                ) {
                                    Text("−", style = SwissType.monoNumber, color = swiss.inkPrimary, modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp))
                                }
                                Surface(
                                    onClick = { viewModel.setSimulatedMissed(simulation.simulatedMissedHours + 1) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = swiss.bgSurfaceElevated,
                                    border = BorderStroke(1.dp, swiss.borderSubtle)
                                ) {
                                    Text("+", style = SwissType.monoNumber, color = swiss.inkPrimary, modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp))
                                }
                            }
                        }
                    }
                }
            }

            items(data.subjects.sortedBy { it.percentage }, key = { it.subject }) { subj ->
                SwissSubjectAttendanceRow(subj = subj, targetThreshold = targetThreshold)
            }
        }
    }
}

@Composable
private fun SwissAttendanceStatPill(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    val swiss = LocalSwissColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(swiss.bgSurfaceElevated)
            .border(1.dp, swiss.borderSubtle, RoundedCornerShape(10.dp))
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = SwissType.monoNumber.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
            color = valueColor,
            maxLines = 1
        )
        Text(
            text = label,
            style = SwissType.kicker.copy(fontSize = 9.sp, letterSpacing = 0.2.sp),
            color = swiss.inkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SwissSubjectAttendanceRow(
    subj: SubjectAttendance,
    targetThreshold: Int
) {
    val swiss = LocalSwissColors.current
    val balance = subj.balance(targetThreshold)
    val accent = when {
        subj.isCritical -> swiss.signal
        subj.isWarning -> swiss.inkPrimary
        else -> swiss.safe
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = swiss.bgSurface,
        border = BorderStroke(1.dp, if (subj.isCritical) swiss.signalBorder else swiss.borderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = subj.subject,
                    style = MaterialTheme.typography.titleMedium,
                    color = swiss.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${subj.presentCount}/${subj.totalHours}h · " + when {
                        balance.maxMissableToTarget > 0 -> "+${balance.maxMissableToTarget}h zapasu"
                        balance.isBelowTarget -> "-${balance.recoveryNeededToTarget}h do $targetThreshold%"
                        else -> "na progu $targetThreshold%"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = swiss.inkSecondary
                )
            }
            Text(
                text = "${NumberFormatting.format("%.0f", subj.percentage)}%",
                style = SwissType.monoNumber.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
                color = accent
            )
        }
    }
}

@Composable
private fun ExamsTabContent(
    viewModel: CalendarViewModel,
    onOpenEventDate: (LocalDate) -> Unit,
    onRequestLogin: (() -> Unit)?
) {
    val swiss = LocalSwissColors.current
    val upcomingEvents by viewModel.upcomingEvents.collectAsStateWithLifecycle()
    // Zegar szkolny (AppClock), nie zegar systemowy: tryb dewelopera i przejście przez
    // północ nie zostawiają listy wydarzeń z wczorajszą datą.
    val today = AppClock.today()
    val events = remember(upcomingEvents, today) {
        upcomingEvents.filter { !it.date.isBefore(today) }.sortedBy { it.date }
    }
    val dateFormatter = remember { DateTimeFormatter.ofPattern("dd.MM") }
    val dayFormatter = remember { DateTimeFormatter.ofPattern("EEE", Locale("pl", "PL")) }
    var selectedEvent by remember { mutableStateOf<SchoolEvent?>(null) }

    selectedEvent?.let { event ->
        ExamDetailsSheet(
            event = event,
            onDismiss = { selectedEvent = null },
            onOpenDay = {
                selectedEvent = null
                onOpenEventDate(it)
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (events.isEmpty()) {
            item {
                SwissEmptyJournalState(
                    title = "Brak nadchodzących sprawdzianów",
                    subtitle = onRequestLogin?.let {
                        "Synchronizuj kalendarz eduVULCAN lub iCal, aby zobaczyć zapowiedziane prace klasowe i kartkówki."
                    },
                    ctaLabel = "Połącz eduVULCAN",
                    onCtaClick = onRequestLogin
                )
            }
        } else {
            items(events, key = { it.id }) { event ->
                val isExam = event.type == SchoolEventType.EXAM
                val isQuiz = event.type == SchoolEventType.QUIZ

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedEvent = event },
                    shape = RoundedCornerShape(18.dp),
                    color = if (isExam) swiss.signalTint else swiss.bgSurface,
                    border = BorderStroke(1.dp, if (isExam) swiss.signalBorder else swiss.borderSubtle)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.width(50.dp),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Text(
                                text = event.date.format(dateFormatter),
                                style = SwissType.monoNumber.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp),
                                color = if (isExam) swiss.signal else swiss.inkPrimary
                            )
                            Text(
                                text = event.date.format(dayFormatter).uppercase(Locale("pl", "PL")),
                                style = SwissType.kicker,
                                color = swiss.inkMuted
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = event.subject?.takeIf { it.isNotBlank() } ?: event.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = swiss.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (event.title.isNotBlank() && event.subject != null) {
                                Text(
                                    text = event.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = swiss.inkSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = when {
                                isExam -> swiss.signal
                                isQuiz -> swiss.bgSurfaceElevated
                                else -> swiss.bgSurfaceElevated
                            },
                            border = BorderStroke(
                                1.dp,
                                when {
                                    isExam -> swiss.signal
                                    isQuiz -> swiss.borderActive
                                    else -> swiss.borderSubtle
                                }
                            )
                        ) {
                            Text(
                                text = event.badgeLabel().uppercase(Locale("pl", "PL")),
                                style = SwissType.monoBadge,
                                color = if (isExam) swiss.inkOnLight else swiss.inkPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExamDetailsSheet(
    event: SchoolEvent,
    onDismiss: () -> Unit,
    onOpenDay: (LocalDate) -> Unit
) {
    val swiss = LocalSwissColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val fullDate = remember(event.date) {
        event.date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale("pl", "PL")))
    }
    val timeRange = when {
        event.timeFrom != null && event.timeTo != null ->
            "${event.timeFrom.format(timeFormatter)}–${event.timeTo.format(timeFormatter)}"
        event.timeFrom != null -> "od ${event.timeFrom.format(timeFormatter)}"
        else -> null
    }
    val daysLeft = java.time.temporal.ChronoUnit.DAYS.between(AppClock.today(), event.date)
    val countdown = when {
        daysLeft == 0L -> "dziś"
        daysLeft == 1L -> "jutro"
        daysLeft > 1L -> "za $daysLeft dni"
        else -> null
    }
    val details = buildList {
        add("Data" to fullDate)
        timeRange?.let { add("Godzina" to it) }
        event.location?.takeIf { it.isNotBlank() }?.let { add("Sala / miejsce" to it) }
        add("Rodzaj" to event.badgeLabel())
        event.description?.takeIf { it.isNotBlank() }?.let { add("Opis" to it.trim()) }
        event.rawSummary
            .takeIf { it.isNotBlank() && it.trim() != event.title.trim() && it.trim() != event.description?.trim() }
            ?.let { add("Szczegóły" to it.trim()) }
    }
    val isExam = event.type == SchoolEventType.EXAM

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = swiss.bgSurface,
        contentColor = swiss.inkPrimary,
        dragHandle = { androidx.compose.material3.BottomSheetDefaults.DragHandle(color = swiss.borderActive) }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (isExam) swiss.signal else swiss.bgSurfaceElevated,
                    border = BorderStroke(1.dp, if (isExam) swiss.signal else swiss.borderActive)
                ) {
                    Text(
                        event.badgeLabel().uppercase(Locale("pl", "PL")),
                        style = SwissType.monoBadge,
                        color = if (isExam) swiss.inkOnLight else swiss.inkPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                countdown?.let {
                    Text(it.uppercase(Locale("pl", "PL")), style = SwissType.kicker, color = swiss.inkMuted)
                }
            }

            Text(
                event.subject?.takeIf { it.isNotBlank() } ?: event.title,
                style = MaterialTheme.typography.headlineSmall,
                color = swiss.inkPrimary
            )

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                details.forEach { (label, value) ->
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(label.uppercase(Locale("pl", "PL")), style = SwissType.kicker, color = swiss.inkMuted)
                        Text(value, style = MaterialTheme.typography.bodyLarge, color = swiss.inkPrimary)
                    }
                }
            }

            Button(
                onClick = { onOpenDay(event.date) },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = swiss.heroBg,
                    contentColor = swiss.inkOnLight
                )
            ) {
                Text("Pokaż w planie dnia", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun MessagesTabContent(
    vulcanAccount: VulcanAccount?,
    needsReauth: Boolean,
    isSyncing: Boolean,
    onSync: () -> Unit,
    onRequestLogin: () -> Unit,
    onOpenAnnouncements: () -> Unit
) {
    val swiss = LocalSwissColors.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = swiss.bgSurface,
                border = BorderStroke(1.dp, swiss.borderSubtle)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    if (!needsReauth) Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (vulcanAccount != null) swiss.safe else swiss.signal)
                        )
                        Text(
                            text = if (vulcanAccount != null) "KONTO EDUVULCAN AKTYWNE" else "BRAK POŁĄCZENIA Z EDUVULCAN",
                            style = SwissType.kicker,
                            color = swiss.inkMuted
                        )
                    }
                    if (!needsReauth) Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Skrzynka wiadomości eduVULCAN",
                        style = MaterialTheme.typography.titleMedium,
                        color = swiss.inkPrimary
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Synchronizacja prywatnych wiadomości z dziennika eduVULCAN nie jest jeszcze obsługiwana w tej wersji aplikacji. Bieżące komunikaty szkoły znajdziesz w Ogłoszeniach ZSE.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = swiss.inkSecondary
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onOpenAnnouncements,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = swiss.heroBg,
                                contentColor = swiss.inkOnLight
                            )
                        ) {
                            Text("Ogłoszenia ZSE", fontWeight = FontWeight.SemiBold)
                        }
                        if (!needsReauth) OutlinedButton(
                            onClick = { if (vulcanAccount == null) onRequestLogin() else onSync() },
                            enabled = !isSyncing,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, swiss.borderSubtle)
                        ) {
                            Text(
                                text = if (vulcanAccount == null) "Połącz konto" else "Odśwież sesję",
                                color = swiss.inkPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SwissEmptyJournalState(
    title: String,
    subtitle: String?,
    ctaLabel: String,
    onCtaClick: (() -> Unit)?
) {
    val swiss = LocalSwissColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = swiss.bgSurface,
        border = BorderStroke(1.dp, swiss.borderSubtle)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = swiss.inkPrimary)
            if (subtitle != null) {
                Spacer(Modifier.height(6.dp))
                Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = swiss.inkSecondary)
            }
            if (onCtaClick != null) {
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = onCtaClick,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = swiss.heroBg,
                        contentColor = swiss.inkOnLight
                    )
                ) {
                    Text(ctaLabel, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private enum class AddGradeMode { VIRTUAL, MANUAL }

@Composable
private fun SwissAddGradeDialog(
    mode: AddGradeMode,
    initialSubject: String,
    existingSubjects: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (subject: String, value: String, weight: Double, description: String) -> Unit
) {
    val swiss = LocalSwissColors.current
    var subject by remember { mutableStateOf(initialSubject) }
    var value by remember { mutableStateOf("5") }
    var weightText by remember { mutableStateOf("2.0") }
    var description by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = swiss.bgSurface,
        title = {
            Text(
                text = if (mode == AddGradeMode.VIRTUAL) "Symuluj ocenę" else "Dodaj własną ocenę",
                color = swiss.inkPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GradeSubjectField(subject, existingSubjects) { subject = it }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        label = { Text("Ocena (np. 5, 4+)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = weightText,
                        onValueChange = { weightText = it },
                        label = { Text("Waga") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Opis (opcjonalnie)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val w = weightText.replace(",", ".").toDoubleOrNull() ?: 1.0
                    onConfirm(subject, value, w, description)
                },
                enabled = subject.isNotBlank() && value.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = swiss.heroBg, contentColor = swiss.inkOnLight)
            ) {
                Text("Dodaj")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Anuluj", color = swiss.inkSecondary)
            }
        }
    )
}
