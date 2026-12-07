package pl.zse.bydgoszcz.elektron.presentation.timetable

import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalSwissColors
import pl.zse.bydgoszcz.elektron.presentation.common.theme.SwissType
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.unit.sp

import android.content.Intent
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Close
import pl.zse.bydgoszcz.elektron.domain.model.TimetableShare
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.combinedClickable
import pl.zse.bydgoszcz.elektron.domain.model.LessonNote
import androidx.compose.foundation.clickable
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import java.time.LocalDateTime
import pl.zse.bydgoszcz.elektron.presentation.common.rememberNow
import pl.zse.bydgoszcz.elektron.domain.model.LessonClock
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.BorderStroke
import pl.zse.bydgoszcz.elektron.presentation.common.DelayedLoading
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import pl.zse.bydgoszcz.elektron.domain.model.JointGroups
import pl.zse.bydgoszcz.elektron.presentation.common.findActivity
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Lifecycle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.DisposableEffect
import pl.zse.bydgoszcz.elektron.presentation.common.LocalPersonalization
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshotFlow
import pl.zse.bydgoszcz.elektron.presentation.common.pressable
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextOverflow
import pl.zse.bydgoszcz.elektron.presentation.common.currentDateFlow
import androidx.compose.material3.Surface
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.height
import pl.zse.bydgoszcz.elektron.domain.model.LessonGroups
import androidx.compose.foundation.layout.widthIn
import pl.zse.bydgoszcz.elektron.domain.model.SubstitutionDisplay
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.zse.bydgoszcz.elektron.domain.model.Lesson
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.flow.onStart

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimetableScreen(
    /** Plan jest aktualnie wybraną zakładką (zmiana -> dzień startowy, patrz niżej). */
    isShown: Boolean = true,
    viewModel: TimetableViewModel = hiltViewModel(),
    notesViewModel: LessonNotesViewModel = hiltViewModel(),
    calendarViewModel: pl.zse.bydgoszcz.elektron.presentation.calendar.CalendarViewModel = hiltViewModel(),
    activityViewModel: pl.zse.bydgoszcz.elektron.presentation.activity.UserActivityViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Zapamiętany tryb (Dzień/Tydzień) znany od pierwszej klatki - bez mignięcia widoku dnia.
    val savedWeekView = LocalPersonalization.current.look.weekView
    val modeFlow = remember(viewModel, savedWeekView) {
        viewModel.viewMode.onStart { viewModel.initSavedMode(savedWeekView) }
    }
    val mode by modeFlow.collectAsStateWithLifecycle(initialValue = viewModel.modeForOpening(savedWeekView))
    val plLocale = Locale("pl", "PL")
    val dateFmt = DateTimeFormatter.ofPattern("dd.MM", plLocale)
    val scope = rememberCoroutineScope()
    // Szczegóły lekcji po dotknięciu (widok tygodnia i dnia).
    // Wskazanie lekcji (klasa, dzień, id) zamiast obiektu - okno przetrwa obrót ekranu,
    // a treść i tak czytamy z aktualnego planu.
    var detailsRef by rememberSaveable { mutableStateOf<String?>(null) }
    var activityDialogDate by rememberSaveable { mutableStateOf<Long?>(null) }
    val detailsTarget = remember(detailsRef) {
        detailsRef?.split('\n', limit = 3)?.takeIf { it.size == 3 }?.let { (classId, day, id) ->
            day.toLongOrNull()?.let { Triple(classId, LocalDate.ofEpochDay(it), id) }
        }
    }
    val showDetails: (Lesson?) -> Unit = { lesson -> detailsRef = lesson?.let { "${it.classId}\n${it.date.toEpochDay()}\n${it.id}" } }
    var visiblePlan by remember { mutableStateOf<VisiblePlan?>(null) }
    val shareContext = LocalContext.current
    val shareStyles = LocalPersonalization.current.styles
    val notesState by notesViewModel.state.collectAsStateWithLifecycle()
    var showNotes by rememberSaveable { mutableStateOf(false) }
    if (showNotes) LessonNotesLibrary(notesState.notes.filter { it.classId == state.selectedClassId }, notesViewModel) { showNotes = false }
    val noteIndex = remember(notesState.notes) { notesState.notes.associateBy { it.key } }
    val editingLesson by notesViewModel.editorLesson.collectAsStateWithLifecycle()
    LaunchedEffect(state.selectedClassId) {
        if (detailsTarget?.first != state.selectedClassId) showDetails(null)
    }
    val editNote: (Lesson) -> Unit = { lesson ->
        if (notesState.ready && !notesState.error && (LessonNote.canEdit(lesson, AppClock.now()) || noteIndex.containsKey(LessonNote.key(lesson)))) {
            showDetails(null); notesViewModel.openEditor(lesson)
        }
    }
    val orphanedDraft by notesViewModel.orphanedDraft.collectAsStateWithLifecycle()
    if (orphanedDraft) RestoredNoteDraft(notesViewModel)
    editingLesson?.let { lesson ->
        LessonNoteEditor(lesson, notesState, notesViewModel) { notesViewModel.closeEditor() }
    }
    activityDialogDate?.let { epochDay ->
        pl.zse.bydgoszcz.elektron.presentation.activity.AddActivityDialog(
            initialDate = LocalDate.ofEpochDay(epochDay),
            onDismiss = { activityDialogDate = null },
            onSave = {
                activityViewModel.addActivity(it)
                activityDialogDate = null
            }
        )
    }
    detailsTarget?.let { (targetClass, targetDate, targetId) ->
        val detailWeek by remember(targetClass, targetDate) { viewModel.week(targetDate.with(java.time.DayOfWeek.MONDAY)) }
            .collectAsStateWithLifecycle(initialValue = null)
        val lesson = detailWeek?.flatMap { it.lessons }?.firstOrNull { it.id == targetId }
        val dayEvents by remember(targetDate) { calendarViewModel.eventsForDate(targetDate) }
            .collectAsStateWithLifecycle(initialValue = emptyList())
        if (lesson != null) LessonDetailsSheet(lesson,
            userNote = notesState.notes.firstOrNull { it.key == LessonNote.key(lesson) },
            schoolEvents = dayEvents.filter { it.matchesLesson(lesson) },
            onEditNote = if (notesState.ready && !notesState.error &&
                (LessonNote.canEdit(lesson, AppClock.now()) || noteIndex.containsKey(LessonNote.key(lesson)))) ({ editNote(lesson) }) else null
        ) { showDetails(null) }
        else if (detailWeek != null) androidx.compose.material3.AlertDialog(
            onDismissRequest = { showDetails(null) }, title = { Text("Lekcja nie jest już w Twoim planie") },
            text = { Text("Plan lub wybrane grupy się zmieniły. Zapisane notatki pozostają w bibliotece.") },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { showDetails(null) }) { Text("OK") } }
        )
    }
    // Lekcja otwarta z zastępstwa (zakładka Zastępstwa, widżet) - żądanie jednorazowe.
    val requestedLesson by viewModel.lessonDetails.collectAsStateWithLifecycle()
    LaunchedEffect(requestedLesson) {
        requestedLesson?.let {
            viewModel.consumeLessonDetails()
            showDetails(it)
        }
    }

    // Zegar dla plakietek "Trwa teraz" / "Za X min" - aktualny od razu po powrocie do aplikacji.
    val clock = rememberNow().value.toLocalTime()

    // Pager stron (dzień albo tydzień). Nowy stan pagera przy zmianie trybu — strona
    // startowa odpowiada bieżącej dacie, więc przełączenie Dzień/Tydzień nie gubi miejsca.
    val base = viewModel.baseDate
    val pagerState = key(mode) {
        val initial = when (mode) {
            TimetableViewModel.ViewMode.DAY -> TimetableViewModel.pageForDay(base, viewModel.currentAnchor)
            TimetableViewModel.ViewMode.WEEK -> TimetableViewModel.pageForWeek(base, viewModel.currentAnchor)
        }
        rememberPagerState(initialPage = initial) { TimetableViewModel.PAGE_COUNT }
    }
    LaunchedEffect(pagerState, mode) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            when (mode) {
                TimetableViewModel.ViewMode.DAY -> viewModel.onDaySettled(TimetableViewModel.dayForPage(base, page))
                TimetableViewModel.ViewMode.WEEK -> viewModel.onWeekSettled(TimetableViewModel.mondayForPage(base, page))
            }
        }
    }
    // Nagłówek podąża za stroną w trakcie przesuwania (targetPage), nie dopiero po zatrzymaniu.
    val shownPage = pagerState.targetPage
    val headerText = when (mode) {
        TimetableViewModel.ViewMode.DAY -> {
            val d = TimetableViewModel.dayForPage(base, shownPage)
            val dn = d.dayOfWeek.getDisplayName(TextStyle.FULL, plLocale).replaceFirstChar { it.titlecase(plLocale) }
            "$dn • ${d.format(dateFmt)}"
        }
        TimetableViewModel.ViewMode.WEEK -> {
            val monday = TimetableViewModel.mondayForPage(base, shownPage)
            "Tydzień ${monday.format(dateFmt)}–${monday.plusDays(4).format(dateFmt)}"
        }
    }
    // Bieżąca data (zmienia się po północy). Aplikacja potrafi wisieć w pamięci całymi dniami,
    // a pager pamięta ostatnio oglądaną stronę — po zmianie daty wracamy do dziś.
    val today by remember { currentDateFlow() }.collectAsStateWithLifecycle(initialValue = AppClock.today())
    val todayPage = when (mode) {
        TimetableViewModel.ViewMode.DAY -> TimetableViewModel.pageForDay(base, today)
        // Weekend: "dziś" w widoku tygodnia to nadchodzący tydzień (jak dzień startowy w widoku dnia).
        TimetableViewModel.ViewMode.WEEK -> TimetableViewModel.pageForWeek(base, TimetableViewModel.nextSchoolDay(today))
    }
    // Powrót do aplikacji po dłuższej nieobecności - dzień startowy od nowa (ViewModel).
    // Obrót ekranu to nie wyjście z aplikacji.
    val activity = LocalContext.current.findActivity()
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.onAppStart()
                Lifecycle.Event.ON_STOP -> if (activity?.isChangingConfigurations != true) viewModel.onLeftApp()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // Dzień startowy liczy ViewModel (patrz OpeningJump). Pager tworzony później startuje już
    // od właściwego dnia; istniejący pager przewija się - niewidocznie, gdy plan nie jest na
    // ekranie, a na ekranie przez krótkie przejście zamiast skoku.
    val jump by viewModel.openingJump.collectAsStateWithLifecycle()
    val fade = remember { Animatable(1f) }
    val shown by rememberUpdatedState(isShown)
    LaunchedEffect(jump?.id, pagerState) {
        val j = jump ?: return@LaunchedEffect
        if (j.id <= viewModel.handledJumpId) return@LaunchedEffect
        val target = when (mode) {
            TimetableViewModel.ViewMode.DAY -> TimetableViewModel.pageForDay(base, j.day)
            TimetableViewModel.ViewMode.WEEK -> TimetableViewModel.pageForWeek(base, j.day)
        }
        if (target != pagerState.currentPage) {
            if (shown) {
                // Kolejny skok (np. otwarcie lekcji z widżetu tuż po starcie) anuluje to przejście -
                // bez przywrócenia plan zostawał przezroczysty, gdy nowy cel był już na ekranie.
                try {
                    fade.snapTo(0f)
                    pagerState.scrollToPage(target)
                    fade.animateTo(1f, tween(180))
                } finally {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { fade.snapTo(1f) }
                }
            } else {
                pagerState.scrollToPage(target)
            }
        }
        viewModel.markJumpHandled(j.id)
    }
    var lastSeenDay by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    LaunchedEffect(today) {
        if (today.toEpochDay() != lastSeenDay) {
            lastSeenDay = today.toEpochDay()
            pagerState.scrollToPage(todayPage)
        }
    }

    // Komunikat po nieudanym odświeżeniu (brak internetu, strona szkoły nie odpowiada).
    val snackbar = remember { SnackbarHostState() }
    val refreshMessage by viewModel.refreshMessage.collectAsStateWithLifecycle()
    LaunchedEffect(refreshMessage) {
        refreshMessage?.let {
            viewModel.consumeRefreshMessage()
            snackbar.showSnackbar(it)
        }
    }

    val swiss = LocalSwissColors.current
    Scaffold(
        containerColor = swiss.bgBase,
        snackbarHost = { SnackbarHost(snackbar, modifier = Modifier.padding(bottom = 84.dp)) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = swiss.bgBase),
                title = {
                    val daySummary = visiblePlan?.takeIf {
                        !it.weekMode &&
                            it.page == shownPage &&
                            it.lessons.isNotEmpty()
                    }?.let { vp ->
                        val end = vp.lessons.maxOf { it.timeTo }
                        val count = vp.lessons.size
                        val noun = when {
                            count == 1 -> "lekcja"
                            count % 10 in 2..4 && count % 100 !in 12..14 -> "lekcje"
                            else -> "lekcji"
                        }
                        "$count $noun · koniec $end"
                    }
                    // Dotknięcie tytułu wraca do dziś.
                    Column(
                        modifier = Modifier.pressable { scope.launch { pagerState.animateScrollToPage(todayPage) } }
                    ) {
                        Text(
                            text = headerText,
                            style = MaterialTheme.typography.titleLarge,
                            color = swiss.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (daySummary != null) {
                            Text(
                                text = daySummary,
                                style = SwissType.monoTime,
                                color = swiss.inkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    val dayMode = mode == TimetableViewModel.ViewMode.DAY
                    IconButton(
                        onClick = { scope.launch { pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0)) } },
                        enabled = pagerState.currentPage > 0,
                        modifier = Modifier.size(40.dp)
                    ) { Icon(Icons.Filled.KeyboardArrowUp, contentDescription = if (dayMode) "Poprzedni dzień" else "Poprzedni tydzień") }
                    IconButton(
                        onClick = { scope.launch { pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost(pagerState.pageCount - 1)) } },
                        enabled = pagerState.currentPage < pagerState.pageCount - 1,
                        modifier = Modifier.size(40.dp)
                    ) { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = if (dayMode) "Następny dzień" else "Następny tydzień") }
                    // Odświeżanie przyciskiem (zawsze skrajnie po prawej): przeciągnięcie w dół
                    // na górze listy przewija do poprzedniego dnia, więc pull-to-refresh tu nie pasuje.
                    if (state.isRefreshing) {
                        CircularProgressIndicator(Modifier.padding(12.dp).size(22.dp), strokeWidth = 2.dp)
                    } else {
                        IconButton(onClick = viewModel::refresh) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Odśwież")
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (state.selectedClassId == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Wybierz klasę w Ustawieniach", style = MaterialTheme.typography.bodyLarge)
            }
            return@Scaffold
        }

        val edgePaging = rememberEdgePagingConnection(pagerState)
        val syncingWeek by viewModel.syncingWeek.collectAsStateWithLifecycle()
        Box(Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(swiss.bgSurface)
                            .border(1.dp, swiss.borderSubtle, RoundedCornerShape(12.dp))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        val daySelected = mode == TimetableViewModel.ViewMode.DAY
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (daySelected) swiss.heroBg else Color.Transparent)
                                .clickable { viewModel.setMode(TimetableViewModel.ViewMode.DAY) }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Dzień",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (daySelected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (daySelected) swiss.inkOnLight else swiss.inkSecondary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (!daySelected) swiss.heroBg else Color.Transparent)
                                .clickable { viewModel.setMode(TimetableViewModel.ViewMode.WEEK) }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "Tydzień",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (!daySelected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (!daySelected) swiss.inkOnLight else swiss.inkSecondary
                            )
                        }
                    }
                    IconButton(onClick = { showNotes = true }, enabled = notesState.ready && !notesState.error) {
                        Icon(Icons.Filled.EditNote, contentDescription = "Moje notatki")
                    }
                    val plan = visiblePlan?.takeIf {
                        it.page == pagerState.currentPage && it.page == pagerState.targetPage && it.weekMode == (mode == TimetableViewModel.ViewMode.WEEK) &&
                            it.lessons.isNotEmpty() && it.lessons.all { lesson -> lesson.classId == state.selectedClassId }
                    }
                    IconButton(enabled = plan != null, colors = IconButtonDefaults.iconButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant, disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant), onClick = {
                        plan?.let {
                            val text = if (it.weekMode) TimetableShare.weekText(it.date, it.lessons, shareStyles)
                                else TimetableShare.text(it.date, it.lessons, shareStyles)
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, text)
                            }
                            shareContext.startActivity(Intent.createChooser(intent,
                                if (it.weekMode) "Udostępnij plan tygodnia" else "Udostępnij plan dnia"))
                        }
                    }) {
                        Icon(Icons.Filled.Share, contentDescription =
                            if (mode == TimetableViewModel.ViewMode.WEEK) "Udostępnij tydzień" else "Udostępnij dzień")
                    }
                }

                // Dni/tygodnie jako strony pionowe: przewijasz listę lekcji, a po dojechaniu
                // do końca dalsze przeciąganie przynosi następny dzień (na początku - poprzedni).
                // Strony obok są wyrenderowane z wyprzedzeniem.
                VerticalPager(
                    state = pagerState,
                    beyondViewportPageCount = 1,
                    userScrollEnabled = false,
                    key = { it },
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }
                ) { page ->
                    val pageModifier = Modifier.fillMaxSize().nestedScroll(edgePaging)
                    when (mode) {
                        TimetableViewModel.ViewMode.DAY -> {
                            val date = TimetableViewModel.dayForPage(base, page)
                            val week by remember(date) { viewModel.week(date.with(java.time.DayOfWeek.MONDAY)) }
                                .collectAsStateWithLifecycle(initialValue = null)
                            val dayEvents by remember(date) { calendarViewModel.eventsForDate(date) }
                                .collectAsStateWithLifecycle(initialValue = emptyList())
                            val dayActivities by remember(date) { activityViewModel.activitiesForDate(date) }
                                .collectAsStateWithLifecycle(initialValue = emptyList())
                            val monday = date.with(java.time.DayOfWeek.MONDAY)
                            val loading = week == null || syncingWeek == monday || state.isRefreshing
                            val pastWeek = TimetableViewModel.isPastWeek(monday, today)
                            val current = page == pagerState.currentPage
                            val lessons = week?.firstOrNull { it.date == date }?.lessons.orEmpty()
                            SideEffect { if (current) visiblePlan = VisiblePlan(page, false, date, lessons) }
                            DayPage(
                                date = date,
                                week = week,
                                clock = clock,
                                loading = loading,
                                pastWeek = pastWeek,
                                modifier = pageModifier,
                                notes = noteIndex,
                                dayEvents = dayEvents,
                                dayActivities = dayActivities,
                                onAddActivity = { activityDialogDate = date.toEpochDay() },
                                onToggleActivity = { id, comp -> activityViewModel.toggleCompleted(id, comp) },
                                onDeleteActivity = { id -> activityViewModel.deleteActivity(id) },
                                onNote = editNote
                            ) { showDetails(it) }
                        }
                        TimetableViewModel.ViewMode.WEEK -> {
                            val monday = TimetableViewModel.mondayForPage(base, page)
                            val week by remember(monday) { viewModel.week(monday) }.collectAsStateWithLifecycle(initialValue = null)
                            val weekEvents by remember(monday) { calendarViewModel.eventsForRange(monday, monday.plusDays(4)) }
                                .collectAsStateWithLifecycle(initialValue = emptyList())
                            val loading = week == null || syncingWeek == monday || state.isRefreshing
                            val pastWeek = TimetableViewModel.isPastWeek(monday, today)
                            val current = page == pagerState.currentPage
                            val lessons = week.orEmpty().flatMap { it.lessons }
                            SideEffect { if (current) visiblePlan = VisiblePlan(page, true, monday, lessons) }
                            WeekPage(week, loading, pastWeek, pageModifier, noteIndex, weekEvents, editNote, state.anchorDate, jump?.id) { showDetails(it) }
                        }
                    }
                }
            }
        }
    }
}

private data class VisiblePlan(val page: Int, val weekMode: Boolean, val date: LocalDate, val lessons: List<Lesson>)

@Composable
private fun DayEventsCard(events: List<pl.zse.bydgoszcz.elektron.domain.model.SchoolEvent>) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
        shape = MaterialTheme.shapes.large
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(
                "Sprawdziany, prace klasowe i zadania (${events.size})",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            events.forEach { ev ->
                Spacer(Modifier.height(6.dp))
                Column {
                    val isExam = ev.type == pl.zse.bydgoszcz.elektron.domain.model.SchoolEventType.EXAM
                    val isQuiz = ev.type == pl.zse.bydgoszcz.elektron.domain.model.SchoolEventType.QUIZ
                    val labelColor = when {
                        isExam -> MaterialTheme.colorScheme.error
                        isQuiz -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.primary
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = labelColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                ev.badgeLabel(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = labelColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                        Text(
                            ev.title,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    ev.description?.lineSequence()?.firstOrNull { !it.startsWith("Nauczyciel:", ignoreCase = true) }
                        ?.takeIf { it.isNotBlank() }
                        ?.let { topic ->
                            Text(
                                topic,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                }
            }
        }
    }
}

@Composable
private fun DayActivitiesSection(
    activities: List<pl.zse.bydgoszcz.elektron.domain.model.UserActivity>,
    onAdd: () -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        shape = MaterialTheme.shapes.large
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Outlined.TaskAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        "Moje plany i zadania (${activities.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                androidx.compose.material3.TextButton(
                    onClick = onAdd,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("+ Dodaj plan", fontWeight = FontWeight.SemiBold)
                }
            }

            if (activities.isEmpty()) {
                Text(
                    "Brak własnych zadań na ten dzień.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            } else {
                activities.forEach { act ->
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        androidx.compose.material3.Checkbox(
                            checked = act.isCompleted,
                            onCheckedChange = { onToggle(act.id, it) },
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "${act.category.icon} ${act.title}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    textDecoration = if (act.isCompleted) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                                    color = if (act.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f) else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                act.timeRangeText?.let { time ->
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        time,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            act.description?.let { desc ->
                                Text(
                                    desc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(onClick = { onDelete(act.id) }, modifier = Modifier.size(32.dp)) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "Usuń zadanie",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayPage(
    date: LocalDate,
    week: List<TimetableViewModel.DayColumn>?,
    clock: LocalTime,
    loading: Boolean,
    pastWeek: Boolean,
    modifier: Modifier,
    notes: Map<String, LessonNote>,
    dayEvents: List<pl.zse.bydgoszcz.elektron.domain.model.SchoolEvent> = emptyList(),
    dayActivities: List<pl.zse.bydgoszcz.elektron.domain.model.UserActivity> = emptyList(),
    onAddActivity: () -> Unit = {},
    onToggleActivity: (String, Boolean) -> Unit = { _, _ -> },
    onDeleteActivity: (String) -> Unit = {},
    onNote: (Lesson) -> Unit,
    onLessonClick: (Lesson) -> Unit
) {
    val lessons = week?.firstOrNull { it.date == date }?.lessons.orEmpty()
    LazyColumn(
        modifier,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (dayEvents.isNotEmpty()) {
            item(key = "day_events_${date.toEpochDay()}") {
                DayEventsCard(dayEvents)
            }
        }
        item(key = "day_activities_${date.toEpochDay()}") {
            DayActivitiesSection(
                activities = dayActivities,
                onAdd = onAddActivity,
                onToggle = onToggleActivity,
                onDelete = onDeleteActivity
            )
        }
        if (lessons.isEmpty()) {
            // Plan tygodnia jest w bazie, a ten dzień po prostu nie ma lekcji — to nie ładowanie.
            val weekHasLessons = week?.any { it.lessons.isNotEmpty() } == true
            item { if (weekHasLessons) NoLessonsCard() else EmptyOrLoading(loading, pastWeek) }
        } else {
            val isToday = date == AppClock.today()
            // Ta sama reguła co strona główna i widżety (LessonClock): "Za X min" tylko przy
            // następnej lekcji w przerwie albo w ostatnich 30 min przed nią. Dawniej każda
            // następna lekcja po wcześniejszej dostawała odliczanie - w trakcie lekcji 3. przy
            // lekcji 4. widniało np. "Za 52 min".
            val status = if (isToday) LessonClock.status(lessons, LocalDateTime.of(date, clock)) else null
            items(lessons, key = { it.id }) { lesson ->
                val badge = when (status) {
                    is LessonClock.During -> if (status.lesson.id == lesson.id) "Trwa teraz" else null
                    is LessonClock.Break -> if (status.next.id == lesson.id) "Za ${status.minutesUntil} min" else null
                    is LessonClock.Before -> if (status.next.id == lesson.id) status.minutesUntil?.let { "Za $it min" } else null
                    else -> null
                }
                val lessonEvents = dayEvents.filter { it.matchesLesson(lesson) }
                LessonRow(lesson, badge, userNote = notes[LessonNote.key(lesson)],
                    schoolEvents = lessonEvents,
                    onLongClick = if (LessonNote.canEdit(lesson, AppClock.now()) || notes.containsKey(LessonNote.key(lesson))) ({ onNote(lesson) }) else null,
                    onClick = { onLessonClick(lesson) })
            }
        }
    }
}

@Composable
private fun WeekPage(
    week: List<TimetableViewModel.DayColumn>?,
    loading: Boolean,
    pastWeek: Boolean,
    modifier: Modifier,
    notes: Map<String, LessonNote>,
    events: List<pl.zse.bydgoszcz.elektron.domain.model.SchoolEvent> = emptyList(),
    onNote: (Lesson) -> Unit,
    focusedDay: LocalDate,
    openingId: Int?,
    onLessonClick: (Lesson) -> Unit
) {
    if (week == null || week.all { it.lessons.isEmpty() }) {
        // Przewijalne jak lista w widoku dnia: ruch na krawędzi przełącza tydzień (edgePaging).
        // Dawniej z pustego albo wczytywanego tygodnia nie dało się wyjść gestem.
        Box(modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(12.dp)) { EmptyOrLoading(loading, pastWeek) }
        return
    }
    // Siatka jak w eduVulcan: godziny po lewej, 5 dni, same nazwy przedmiotów.
    WeekGrid(week, modifier, notes, events, onNote, onLessonClick, focusedDay, openingId)
}


/** Mała plakietka grupy przy nazwie przedmiotu, np. "Grupa 2". */
@Composable
private fun GroupBadge(text: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.padding(start = 6.dp)
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
    }
}

@Composable
private fun NoLessonsCard() {
    Card(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Text("Brak lekcji w tym dniu",
            Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EmptyOrLoading(loading: Boolean, pastWeek: Boolean) {
    // Ładowanie: karta z kółkiem dopiero po chwili - plan z bazy przychodzi zwykle od razu,
    // a natychmiastowa karta "Ładuję plan…" tylko migała przed lekcjami.
    if (loading) {
        DelayedLoading { MessageCard(loading = true, text = "Ładuję plan…") }
    } else if (pastWeek) {
        // Miniony tydzień, którego nie ma w bazie: strona szkoły publikuje tylko aktualny plan,
        // więc odświeżanie nic tu nie da (dawniej wpisywało bieżący plan jako plan sprzed tygodni).
        MessageCard(loading = false, text = "Brak planu z tego tygodnia.",
            hint = "Strona szkoły publikuje tylko aktualny plan. eLektron pamięta minione tygodnie " +
                "(do 8 wstecz) tylko wtedy, gdy zdążył je wcześniej zapisać.")
    } else {
        MessageCard(loading = false, text = "Brak zapisanego planu na ten okres.",
            hint = "Odśwież przyciskiem u góry, gdy będzie internet.")
    }
}

@Composable
private fun MessageCard(loading: Boolean, text: String, hint: String? = null) {
    Card(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Column(
            Modifier.padding(16.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (loading) CircularProgressIndicator()
            Text(text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (hint != null) {
                Text(hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun LessonRow(
    lesson: Lesson,
    badge: String?,
    modifier: Modifier = Modifier,
    userNote: LessonNote? = null,
    schoolEvents: List<pl.zse.bydgoszcz.elektron.domain.model.SchoolEvent> = emptyList(),
    onLongClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    val swiss = LocalSwissColors.current
    val sub = lesson.substitution
    val isCancelled = sub?.let {
        it.roomOrInfo.contains("odwoł", ignoreCase = true) ||
            it.roomOrInfo.contains("zwoln", ignoreCase = true)
    } == true
    val bg = when {
        sub != null && !isCancelled -> swiss.signalTint
        else -> swiss.bgSurface
    }
    val fg = swiss.inkPrimary
    val originalSubject = lesson.groups.firstOrNull()?.subject
    val personal = LocalPersonalization.current
    val look = personal.look
    val subjectColor = if (sub == null) personal.subjectColor(originalSubject) else null

    val now = if (lesson.date == AppClock.today()) rememberNow().value.toLocalTime() else null
    val ongoing = now != null && now >= lesson.timeFrom && now < lesson.timeTo
    val isPast = now != null && now >= lesson.timeTo
    val emphasis = if (sub != null) swiss.signal else swiss.inkPrimary
    val shownBadge = badge?.takeUnless { ongoing }

    val cardBorder = when {
        ongoing -> BorderStroke(1.5.dp, swiss.borderActive)
        sub != null -> BorderStroke(1.dp, swiss.signalBorder)
        else -> BorderStroke(1.dp, swiss.borderSubtle)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .alpha(if (isPast && !ongoing) 0.45f else 1f),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        // Left timeline axis: start/end time (tabular nums) + vertical rail + node
        Row(
            modifier = Modifier
                .width(58.dp)
                .fillMaxHeight()
                .padding(top = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1f)) {
                Text(
                    text = lesson.timeFrom.toString(),
                    style = SwissType.monoTime.copy(fontWeight = FontWeight.Bold, fontSize = 12.sp),
                    color = if (ongoing) swiss.inkPrimary else swiss.inkSecondary,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = lesson.timeTo.toString(),
                    style = SwissType.monoTime.copy(fontSize = 11.sp),
                    color = swiss.inkMuted,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .width(12.dp)
                    .fillMaxHeight(),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(swiss.borderSubtle)
                )
                Box(
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .size(if (ongoing) 10.dp else 8.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                ongoing -> swiss.heroBg
                                sub != null -> swiss.signal
                                isPast -> swiss.inkMuted
                                else -> swiss.bgBase
                            }
                        )
                        .then(
                            if (!ongoing && sub == null && !isPast) {
                                Modifier.border(1.5.dp, swiss.borderActive, CircleShape)
                            } else Modifier
                        )
                )
            }
        }

        Card(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 1.dp)
                .then(
                    if (onClick != null) {
                        Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .combinedClickable(
                                onClick = onClick,
                                onLongClick = onLongClick,
                                onLongClickLabel = "Dodaj lub edytuj notatkę"
                            )
                    } else Modifier
                )
                .semantics(mergeDescendants = true) {},
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = bg),
            border = cardBorder
        ) {
            Column {
                Row(
                    Modifier
                        .drawBehind {
                            subjectColor?.let {
                                val barWidth = 3.dp.toPx()
                                val insetY = 10.dp.toPx().coerceAtMost(size.height * 0.25f)
                                drawRoundRect(
                                    color = it,
                                    topLeft = androidx.compose.ui.geometry.Offset(6.dp.toPx(), insetY),
                                    size = Size(barWidth, (size.height - insetY * 2f).coerceAtLeast(8f)),
                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2f, barWidth / 2f)
                                )
                            }
                        }
                        .padding(
                            start = if (subjectColor != null) 16.dp else 14.dp,
                            end = 14.dp,
                            top = 11.dp,
                            bottom = 11.dp
                        ),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        lesson.number.toString().padStart(2, '0'),
                        style = SwissType.monoNumber.copy(fontWeight = FontWeight.Bold, fontSize = 13.sp),
                        color = if (sub != null) swiss.signal else subjectColor ?: swiss.inkMuted,
                        modifier = Modifier.widthIn(min = 24.dp).padding(top = 2.dp),
                        textAlign = TextAlign.Start
                    )
                    Column(Modifier.weight(1f).padding(start = 6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (sub != null) {
                                Text(
                                    SubstitutionDisplay.headline(sub),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = fg,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (isCancelled) swiss.bgSurfaceElevated else swiss.signal,
                                    border = if (isCancelled) BorderStroke(1.dp, swiss.signalBorder) else null
                                ) {
                                    Text(
                                        text = if (isCancelled) "WOLNE" else "ZASTĘPSTWO",
                                        style = SwissType.monoBadge,
                                        color = if (isCancelled) swiss.signal else if (swiss.isDark) Color.Black else Color.White,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            } else {
                                val firstGroup = lesson.groups.firstOrNull()
                                val parsed = LessonGroups.parse(firstGroup?.subject)
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        personal.subjectName(firstGroup?.subject) ?: "Lekcja",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = fg,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    parsed?.label?.let { GroupBadge(LessonGroups.displayLabel(it)) }
                                }
                                if (ongoing) {
                                    Spacer(Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = swiss.heroBg
                                    ) {
                                        Text(
                                            text = "ZOSTAŁO ${LessonClock.minutesCeil(now, lesson.timeTo)}M",
                                            style = SwissType.monoBadge,
                                            color = swiss.inkOnLight,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (sub != null) {
                            SubstitutionDisplay.place(sub)?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = swiss.inkSecondary)
                            }
                            val forLine = buildString {
                                append("Za: ")
                                personal.subjectName(originalSubject)?.let { append("$it · ") }
                                append(sub.originalTeacher)
                            }
                            Text(forLine, style = MaterialTheme.typography.bodySmall, color = swiss.inkMuted)
                            SubstitutionDisplay.notes(sub)?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = swiss.signal, fontWeight = FontWeight.Medium)
                            }
                        } else {
                            lesson.groups.forEachIndexed { i, g ->
                                if (i > 0) {
                                    Spacer(Modifier.height(4.dp))
                                    val parsed = LessonGroups.parse(g.subject)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            personal.subjectName(g.subject) ?: "Lekcja",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = fg,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        parsed?.label?.let { GroupBadge(LessonGroups.displayLabel(it)) }
                                    }
                                }
                                val teacherOrJoint = (g.teacherFullName ?: g.teacherCode)
                                    ?: JointGroups.describe(g.classRef, lesson.className)
                                val meta = listOfNotNull(
                                    g.room?.takeIf { look.showRoom }?.let { "s. $it" },
                                    teacherOrJoint?.takeIf { look.showTeacher }
                                ).joinToString(" · ")
                                if (meta.isNotBlank()) {
                                    Text(
                                        meta,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = swiss.inkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            lesson.note?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = swiss.signal)
                            }
                        }

                        userNote?.let {
                            Text(
                                "Notatka: ${it.text}",
                                style = MaterialTheme.typography.bodySmall,
                                color = swiss.inkSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        schoolEvents.forEach { ev ->
                            val isExam = ev.type == pl.zse.bydgoszcz.elektron.domain.model.SchoolEventType.EXAM
                            val isQuiz = ev.type == pl.zse.bydgoszcz.elektron.domain.model.SchoolEventType.QUIZ
                            val evColor = when {
                                isExam -> swiss.signal
                                isQuiz -> swiss.inkPrimary
                                else -> swiss.inkSecondary
                            }
                            val topicLine = ev.description?.lineSequence()
                                ?.firstOrNull { !it.startsWith("Nauczyciel:", ignoreCase = true) }
                                ?.trim()
                                ?.takeIf { it.isNotBlank() }
                            val badgeText = if (topicLine != null) {
                                "${ev.badgeLabel()}: $topicLine"
                            } else if (ev.title.startsWith(ev.badgeLabel(), ignoreCase = true)) {
                                ev.title
                            } else {
                                "${ev.badgeLabel()}: ${ev.title}"
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isExam) swiss.signalTint else swiss.bgSurfaceElevated,
                                border = BorderStroke(1.dp, if (isExam) swiss.signalBorder else swiss.borderSubtle),
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                Text(
                                    badgeText,
                                    style = SwissType.monoBadge,
                                    color = evColor,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        shownBadge?.let {
                            Text(
                                it,
                                style = SwissType.monoBadge,
                                color = emphasis,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
                if (ongoing) {
                    LinearProgressIndicator(
                        progress = { LessonClock.progress(lesson.timeFrom, lesson.timeTo, now) },
                        modifier = Modifier.fillMaxWidth().height(3.dp),
                        color = swiss.signal,
                        trackColor = swiss.bgSurfaceElevated,
                        drawStopIndicator = {},
                        gapSize = 0.dp
                    )
                }
            }
        }
    }
}
