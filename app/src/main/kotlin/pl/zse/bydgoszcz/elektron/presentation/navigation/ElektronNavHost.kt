package pl.zse.bydgoszcz.elektron.presentation.navigation

import pl.zse.bydgoszcz.elektron.presentation.common.theme.slateBackground
import androidx.compose.ui.draw.blur
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.zse.bydgoszcz.elektron.domain.model.LessonLinks
import pl.zse.bydgoszcz.elektron.domain.model.LessonTarget
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import pl.zse.bydgoszcz.elektron.presentation.announcements.AnnouncementsScreen
import pl.zse.bydgoszcz.elektron.presentation.announcements.AnnouncementsViewModel
import pl.zse.bydgoszcz.elektron.presentation.calendar.CalendarViewModel
import pl.zse.bydgoszcz.elektron.presentation.common.ElektronAppViewModel
import pl.zse.bydgoszcz.elektron.presentation.common.LocalScreenVisible
import pl.zse.bydgoszcz.elektron.presentation.common.MainNavigation
import pl.zse.bydgoszcz.elektron.presentation.common.currentDateFlow
import pl.zse.bydgoszcz.elektron.presentation.dashboard.CountdownConfigDialog
import pl.zse.bydgoszcz.elektron.presentation.dashboard.DashboardScreen
import pl.zse.bydgoszcz.elektron.presentation.dashboard.DashboardViewModel
import pl.zse.bydgoszcz.elektron.presentation.dashboard.DutyConfigDialog
import pl.zse.bydgoszcz.elektron.presentation.groups.GroupsScreen
import pl.zse.bydgoszcz.elektron.presentation.journal.JournalScreen
import pl.zse.bydgoszcz.elektron.presentation.journal.JournalTab
import pl.zse.bydgoszcz.elektron.presentation.settings.SettingsScreen
import pl.zse.bydgoszcz.elektron.presentation.settings.SettingsViewModel
import pl.zse.bydgoszcz.elektron.presentation.subjects.SubjectsScreen
import pl.zse.bydgoszcz.elektron.presentation.substitutions.SubstitutionsScreen
import pl.zse.bydgoszcz.elektron.presentation.timetable.TimetableScreen
import pl.zse.bydgoszcz.elektron.presentation.timetable.TimetableViewModel
import pl.zse.bydgoszcz.elektron.presentation.transit.TransitScreen
import pl.zse.bydgoszcz.elektron.presentation.transit.TransitViewModel
import kotlin.math.abs

private enum class OverlayScreen {
    SUBSTITUTIONS,
    ANNOUNCEMENTS,
    TRANSIT,
    SETTINGS
}

private val PRIMARY_ROUTES = listOf(
    ElektronRoutes.DASHBOARD,
    ElektronRoutes.TIMETABLE,
    ElektronRoutes.JOURNAL
)

/**
 * Główny układ aplikacji w stylu Swiss Signal OLED v2:
 * - 3 główne sekcje w poziomym pagerze (`Start`, `Plan`, `Dziennik`)
 * - pływający Split Floating Dock (3+1)
 * - wysuwany z dołu Bento Command Sheet
 * - warstwowe ekrany podrzędne (`Zastępstwa`, `Ogłoszenia`, `Odjazdy`, `Ustawienia`, `Grupy`, `Przedmioty`)
 */
@Composable
fun ElektronNavHost(
    deepLink: String? = null,
    onDeepLinkConsumed: () -> Unit = {},
    startRoute: String = ElektronRoutes.DASHBOARD
) {
    val scope = rememberCoroutineScope()
    val appViewModel: ElektronAppViewModel = hiltViewModel()
    val appState by appViewModel.state.collectAsStateWithLifecycle()

    val transitViewModel: TransitViewModel = hiltViewModel()
    val transitSettings by transitViewModel.settings.collectAsStateWithLifecycle()
    if (!transitSettings.ready) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val timetableViewModel: TimetableViewModel = hiltViewModel()
    val announcementsViewModel: AnnouncementsViewModel = hiltViewModel()
    val dashboardViewModel: DashboardViewModel = hiltViewModel()
    val settingsViewModel: SettingsViewModel = hiltViewModel()
    val calendarViewModel: CalendarViewModel = hiltViewModel()

    val dashboardState by dashboardViewModel.state.collectAsStateWithLifecycle()
    val settingsState by settingsViewModel.state.collectAsStateWithLifecycle()
    val upcomingEvents by calendarViewModel.upcomingEvents.collectAsStateWithLifecycle()

    var savedActiveRoute by rememberSaveable { mutableStateOf<String?>(null) }
    val initialOverlay = remember(deepLink, startRoute) {
        if (deepLink == null && savedActiveRoute == null) {
            when (startRoute) {
                ElektronRoutes.SUBSTITUTIONS -> OverlayScreen.SUBSTITUTIONS
                ElektronRoutes.TRANSIT -> OverlayScreen.TRANSIT
                else -> null
            }
        } else null
    }
    var activeOverlay by rememberSaveable { mutableStateOf<OverlayScreen?>(initialOverlay) }
    var journalInitialTab by rememberSaveable { mutableStateOf(JournalTab.GRADES) }
    var journalTabRequest by rememberSaveable { mutableStateOf(0) }
    var menuOpen by rememberSaveable { mutableStateOf(false) }

    var showGroups by rememberSaveable { mutableStateOf(false) }
    var showSubjects by rememberSaveable { mutableStateOf(false) }
    var showBellsDialog by rememberSaveable { mutableStateOf(false) }
    var showDutyDialog by rememberSaveable { mutableStateOf(false) }
    var showCountdownDialog by rememberSaveable { mutableStateOf(false) }

    val initialPrimaryRoute = remember(deepLink) {
        val dl = routeForDeepLink(deepLink)
        if (dl != null && dl in PRIMARY_ROUTES) dl else savedActiveRoute ?: if (startRoute in PRIMARY_ROUTES) startRoute else ElektronRoutes.DASHBOARD
    }
    val startPage = PRIMARY_ROUTES.indexOf(initialPrimaryRoute).coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = startPage) { PRIMARY_ROUTES.size }

    val sectionAlpha = remember { Animatable(1f) }
    val animateTo: suspend (Int) -> Unit = { index ->
        val current = pagerState.currentPage
        if (abs(index - current) > 1) {
            try {
                sectionAlpha.animateTo(0f, tween(90))
                pagerState.scrollToPage(index)
                sectionAlpha.animateTo(1f, tween(160))
            } finally {
                withContext(NonCancellable) { sectionAlpha.snapTo(1f) }
            }
        } else {
            pagerState.animateScrollToPage(
                index,
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
            )
        }
    }

    LaunchedEffect(pagerState) {
        var last = PRIMARY_ROUTES.getOrNull(pagerState.settledPage)
        snapshotFlow { PRIMARY_ROUTES.getOrNull(pagerState.settledPage) }.collect { route ->
            if (route != null) {
                if (route != last && (route == ElektronRoutes.TIMETABLE || last == ElektronRoutes.TIMETABLE)) {
                    timetableViewModel.applyOpeningDay()
                }
                last = route
                savedActiveRoute = route
            }
        }
    }

    val goToPrimary: (String) -> Unit = { route ->
        activeOverlay = null
        showGroups = false
        showSubjects = false
        menuOpen = false
        val index = PRIMARY_ROUTES.indexOf(route)
        if (index >= 0) scope.launch { animateTo(index) }
    }

    val openLesson: (LessonTarget) -> Unit = { target ->
        timetableViewModel.openLesson(target)
        goToPrimary(ElektronRoutes.TIMETABLE)
    }

    LaunchedEffect(deepLink) {
        deepLink?.let { link ->
            val route = routeForDeepLink(link)
            if (route != null) {
                showGroups = false
                showSubjects = false
                menuOpen = false
                val lesson = LessonLinks.parseDeepLink(link, AppClock.today())
                if (lesson != null) {
                    openLesson(lesson)
                } else {
                    when (route) {
                        ElektronRoutes.DASHBOARD, ElektronRoutes.TIMETABLE -> goToPrimary(route)
                        ElektronRoutes.JOURNAL -> {
                            if (link == "grades") {
                                journalInitialTab = JournalTab.GRADES
                                journalTabRequest++
                            }
                            goToPrimary(route)
                        }
                        ElektronRoutes.SUBSTITUTIONS -> activeOverlay = OverlayScreen.SUBSTITUTIONS
                        ElektronRoutes.ANNOUNCEMENTS -> activeOverlay = OverlayScreen.ANNOUNCEMENTS
                        ElektronRoutes.TRANSIT -> activeOverlay = OverlayScreen.TRANSIT
                        ElektronRoutes.SETTINGS -> activeOverlay = OverlayScreen.SETTINGS
                    }
                }
            }
            onDeepLinkConsumed()
        }
    }

    val subOverlayOpen = showGroups || showSubjects
    val anyOverlayOpen = subOverlayOpen || activeOverlay != null

    BackHandler(enabled = subOverlayOpen) {
        showGroups = false
        showSubjects = false
    }
    BackHandler(enabled = !subOverlayOpen && menuOpen) {
        menuOpen = false
    }
    BackHandler(enabled = !subOverlayOpen && !menuOpen && activeOverlay != null) {
        activeOverlay = null
    }
    BackHandler(enabled = !anyOverlayOpen && !menuOpen && PRIMARY_ROUTES.getOrNull(pagerState.currentPage) != ElektronRoutes.DASHBOARD) {
        goToPrimary(ElektronRoutes.DASHBOARD)
    }

    val navigationError by transitViewModel.navigationError.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(navigationError) {
        navigationError?.let {
            snackbar.showSnackbar(it)
            transitViewModel.navigationError.value = null
        }
    }

    val today by currentDateFlow().collectAsStateWithLifecycle(AppClock.today())
    val upcomingExamsCount = remember(upcomingEvents, today) {
        upcomingEvents.count { !it.date.isBefore(today) && it.type.isAssessment }
    }
    val selectedClassShort = remember(settingsState.classes, settingsState.selectedClassId) {
        settingsState.classes.firstOrNull { it.id == settingsState.selectedClassId }?.shortName
            ?: dashboardState.className
    }

    if (showBellsDialog) {
        BellsDialog(lessons = dashboardState.lessons, onDismiss = { showBellsDialog = false })
    }
    if (showDutyDialog) {
        DutyConfigDialog(
            initialNumber = dashboardState.duty?.studentNumber,
            initialSize = dashboardState.duty?.classSize ?: 30,
            onDismiss = { showDutyDialog = false },
            onSave = { number, size ->
                dashboardViewModel.setStudentNumber(number)
                dashboardViewModel.setClassSize(size)
                showDutyDialog = false
            }
        )
    }
    if (showCountdownDialog) {
        CountdownConfigDialog(
            initialSettings = dashboardState.countdown,
            onDismiss = { showCountdownDialog = false },
            onSave = { newSettings ->
                dashboardViewModel.setCountdownSettings(newSettings)
                showCountdownDialog = false
            }
        )
    }

    BoxWithConstraints(Modifier.fillMaxSize().slateBackground()) {
        val rail = maxWidth >= 600.dp && maxHeight >= 320.dp
        val navigation: @Composable (Modifier) -> Unit = { modifier ->
            MainNavigation(
                currentRoute = PRIMARY_ROUTES.getOrNull(pagerState.targetPage) ?: ElektronRoutes.DASHBOARD,
                menuOpen = menuOpen,
                hasUnreadBadge = dashboardState.upcomingSubstitutions.isNotEmpty(),
                onSelectRoute = goToPrimary,
                onToggleMenu = { menuOpen = !menuOpen },
                rail = rail,
                hidden = transitSettings.preferences.hiddenTabs,
                modifier = modifier
            )
        }
        Scaffold(
            modifier = Modifier.padding(start = if (rail) 96.dp else 0.dp)
                .then(if (menuOpen) Modifier.blur(18.dp) else Modifier),
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground,
            bottomBar = { if (!rail) navigation(Modifier) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbar, modifier = Modifier.padding(bottom = 84.dp)) }
        ) { padding ->
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                flingBehavior = PagerDefaults.flingBehavior(
                    state = pagerState,
                    snapPositionalThreshold = 0.2f,
                    snapAnimationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)
                ),
                key = { PRIMARY_ROUTES[it] },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .graphicsLayer { alpha = sectionAlpha.value }
            ) { page ->
                CompositionLocalProvider(
                    LocalScreenVisible provides (pagerState.settledPage == page && !anyOverlayOpen && !menuOpen)
                ) {
                    when (PRIMARY_ROUTES[page]) {
                        ElektronRoutes.DASHBOARD -> DashboardScreen(
                            onOpenTimetable = { day ->
                                day?.let(timetableViewModel::openDay)
                                goToPrimary(ElektronRoutes.TIMETABLE)
                            },
                            onOpenSubstitutions = { activeOverlay = OverlayScreen.SUBSTITUTIONS },
                            onOpenTransit = { activeOverlay = OverlayScreen.TRANSIT },
                            onOpenAnnouncement = { id ->
                                announcementsViewModel.openArticle(id)
                                activeOverlay = OverlayScreen.ANNOUNCEMENTS
                            },
                            onOpenJournal = { tab ->
                                journalInitialTab = tab
                                journalTabRequest++
                                goToPrimary(ElektronRoutes.JOURNAL)
                            },
                            transitViewModel = transitViewModel
                        )
                        ElektronRoutes.TIMETABLE -> TimetableScreen(
                            isShown = pagerState.settledPage == page && !anyOverlayOpen
                        )
                        ElektronRoutes.JOURNAL -> JournalScreen(
                            initialTab = journalInitialTab,
                            tabRequestKey = journalTabRequest,
                            onOpenEventDate = { date ->
                                timetableViewModel.openDay(date)
                                goToPrimary(ElektronRoutes.TIMETABLE)
                            },
                            onOpenAnnouncements = { activeOverlay = OverlayScreen.ANNOUNCEMENTS }
                        )
                    }
                }
            }
        }

        // Secondary overlays (Substitutions, Announcements, Transit, Settings)
        AnimatedVisibility(
            visible = activeOverlay != null,
            enter = slideInHorizontally(tween(240)) { it / 4 } + fadeIn(tween(180)),
            exit = slideOutHorizontally(tween(200)) { it / 4 } + fadeOut(tween(150))
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope { while (true) awaitPointerEvent() }
                    }
            ) {
                CompositionLocalProvider(LocalScreenVisible provides (!subOverlayOpen && activeOverlay != null)) {
                    when (activeOverlay) {
                        OverlayScreen.SUBSTITUTIONS -> SubstitutionsScreen(
                            onOpenLesson = openLesson,
                            onBack = { activeOverlay = null }
                        )
                        OverlayScreen.ANNOUNCEMENTS -> AnnouncementsScreen(
                            onBack = { activeOverlay = null }
                        )
                        OverlayScreen.TRANSIT -> TransitScreen(
                            viewModel = transitViewModel,
                            onClose = { activeOverlay = null }
                        )
                        OverlayScreen.SETTINGS -> SettingsScreen(
                            subOverlayOpen = subOverlayOpen,
                            onOpenGroups = { showGroups = true },
                            onOpenSubjects = { showSubjects = true },
                            onBack = { activeOverlay = null },
                            transitViewModel = transitViewModel
                        )
                        null -> Unit
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showGroups,
            enter = slideInHorizontally(tween(280)) { it } + fadeIn(tween(200)),
            exit = slideOutHorizontally(tween(240)) { it } + fadeOut(tween(200))
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope { while (true) awaitPointerEvent() }
                    }
            ) {
                GroupsScreen(asSetupStep = false, onClose = { showGroups = false })
            }
        }

        AnimatedVisibility(
            visible = showSubjects,
            enter = slideInHorizontally(tween(280)) { it } + fadeIn(tween(200)),
            exit = slideOutHorizontally(tween(240)) { it } + fadeOut(tween(200))
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope { while (true) awaitPointerEvent() }
                    }
            ) {
                SubjectsScreen(onClose = { showSubjects = false })
            }
        }

        // Bento Command Sheet
        BentoCommandSheet(
            rail = rail,
            hidden = transitSettings.preferences.hiddenTabs,
            onPrimary = goToPrimary,
            visible = menuOpen,
            classes = settingsState.classes,
            selectedClassId = settingsState.selectedClassId,
            selectedClassShort = selectedClassShort,
            substitutionsCount = dashboardState.upcomingSubstitutions.size,
            upcomingExamsCount = upcomingExamsCount,
            showTransit = transitSettings.preferences.visible,
            duty = dashboardState.duty,
            countdown = dashboardState.countdown,
            surfaceMode = appState.oledSurfaceMode,
            onSelectClass = { classId ->
                settingsViewModel.setClass(classId)
            },
            onOpenSubstitutions = {
                menuOpen = false
                activeOverlay = OverlayScreen.SUBSTITUTIONS
            },
            onOpenMessages = {
                menuOpen = false
                journalInitialTab = JournalTab.MESSAGES
                journalTabRequest++
                goToPrimary(ElektronRoutes.JOURNAL)
            },
            onOpenAnnouncements = {
                menuOpen = false
                activeOverlay = OverlayScreen.ANNOUNCEMENTS
            },
            onOpenExams = {
                menuOpen = false
                journalInitialTab = JournalTab.EXAMS
                journalTabRequest++
                goToPrimary(ElektronRoutes.JOURNAL)
            },
            onOpenTransit = {
                menuOpen = false
                activeOverlay = OverlayScreen.TRANSIT
            },
            onOpenBells = {
                menuOpen = false
                showBellsDialog = true
            },
            onOpenDuty = {
                menuOpen = false
                showDutyDialog = true
            },
            onOpenCountdown = {
                menuOpen = false
                showCountdownDialog = true
            },
            onSurfaceModeChange = { mode ->
                appViewModel.setOledSurfaceMode(mode)
            },
            onOpenSettings = {
                menuOpen = false
                activeOverlay = OverlayScreen.SETTINGS
            },
            onDismiss = { menuOpen = false }
        )

        if (rail && !anyOverlayOpen) {
            navigation(Modifier.align(Alignment.CenterStart))
        }
    }
}

private fun routeForDeepLink(link: String?): String? = when {
    LessonLinks.isLessonDeepLink(link) ->
        if (LessonLinks.parseDeepLink(link, AppClock.today()) != null) ElektronRoutes.TIMETABLE else null
    else -> sectionRoute(link)
}

private fun sectionRoute(link: String?): String? = when (link) {
    "dashboard" -> ElektronRoutes.DASHBOARD
    "timetable" -> ElektronRoutes.TIMETABLE
    "journal", "grades" -> ElektronRoutes.JOURNAL
    "substitutions" -> ElektronRoutes.SUBSTITUTIONS
    "announcements" -> ElektronRoutes.ANNOUNCEMENTS
    "transit" -> ElektronRoutes.TRANSIT
    "settings" -> ElektronRoutes.SETTINGS
    else -> null
}
