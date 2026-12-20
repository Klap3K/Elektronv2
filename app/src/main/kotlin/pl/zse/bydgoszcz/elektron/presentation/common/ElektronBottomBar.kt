package pl.zse.bydgoszcz.elektron.presentation.common

import pl.zse.bydgoszcz.elektron.presentation.common.theme.glassFill
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalSwissColors
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.zIndex
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import pl.zse.bydgoszcz.elektron.domain.model.NavigationOrder


import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsTransit
import androidx.compose.material.icons.outlined.DirectionsTransit
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import pl.zse.bydgoszcz.elektron.presentation.navigation.ElektronRoutes

data class BottomDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector
)

val bottomDestinations = listOf(
    BottomDestination(ElektronRoutes.DASHBOARD, "Strona główna", Icons.Outlined.Home, Icons.Filled.Home),
    BottomDestination(ElektronRoutes.TIMETABLE, "Plan", Icons.Outlined.CalendarMonth, Icons.Filled.CalendarMonth),
    BottomDestination(ElektronRoutes.SUBSTITUTIONS, "Zastępstwa", Icons.Outlined.EventBusy, Icons.Filled.EventBusy),
    BottomDestination(ElektronRoutes.ANNOUNCEMENTS, "Ogłoszenia", Icons.Outlined.Campaign, Icons.Filled.Campaign),
    BottomDestination(ElektronRoutes.SETTINGS, "Ustawienia", Icons.Outlined.Settings, Icons.Filled.Settings)
)

fun bottomDestinationsForTransit(enabled: Boolean, order: List<String> = emptyList()): List<BottomDestination> {
    val all = bottomDestinations.toMutableList().apply {
        if (enabled) add(3, BottomDestination(ElektronRoutes.TRANSIT, "Odjazdy", Icons.Outlined.DirectionsTransit, Icons.Filled.DirectionsTransit))
    }.associateBy { it.route }
    return NavigationOrder.normalize(order).mapNotNull(all::get)
}

fun visibleBottomDestinations(hidden: Set<String>, showTransit: Boolean, order: List<String> = emptyList()): List<BottomDestination> =
    bottomDestinationsForTransit(showTransit, order).filter { it.route == ElektronRoutes.SETTINGS || it.route !in hidden }

@Composable
internal fun MainNavigation(
    currentRoute: String,
    menuOpen: Boolean,
    hasUnreadBadge: Boolean,
    onSelectRoute: (String) -> Unit,
    onToggleMenu: () -> Unit,
    rail: Boolean,
    modifier: Modifier = Modifier,
    hidden: Set<String> = emptySet()
) {
    val colors = LocalSwissColors.current
    val items = remember(hidden) {
        listOf(
            BottomDestination(ElektronRoutes.DASHBOARD, "Start", Icons.Outlined.Home, Icons.Filled.Home),
            BottomDestination(ElektronRoutes.TIMETABLE, "Plan", Icons.Outlined.CalendarMonth, Icons.Filled.CalendarMonth),
            BottomDestination(ElektronRoutes.JOURNAL, "Dziennik", Icons.AutoMirrored.Outlined.MenuBook, Icons.AutoMirrored.Filled.MenuBook),
            BottomDestination("menu", "Więcej", Icons.Rounded.GridView, Icons.Rounded.Close)
        ).filterNot { it.route != "menu" && it.route in hidden }
    }
    val content: @Composable (Modifier) -> Unit = { itemModifier ->
        items.forEach { item ->
            val menu = item.route == "menu"
            val active = if (menuOpen) menu else currentRoute == item.route
            val tint = if (active) colors.accent else colors.inkSecondary
            Column(
                itemModifier.clip(MaterialTheme.shapes.small)
                    .background(if (active) colors.accentTint else Color.Transparent)
                    .selectable(active, role = Role.Tab) {
                        if (menu) onToggleMenu() else onSelectRoute(item.route)
                    }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box {
                    Icon(if (active) item.selectedIcon else item.icon, null, tint = tint, modifier = Modifier.size(24.dp))
                    if (menu && hasUnreadBadge) {
                        Box(Modifier.align(Alignment.TopEnd).size(8.dp).background(colors.signal, CircleShape)
                            .semantics { contentDescription = "Nadchodzące zastępstwa" })
                    }
                }
                Text(if (menu && menuOpen) "Zamknij" else item.label, style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center, color = tint)
            }
        }
    }
    if (rail) {
        Column(
            modifier.fillMaxHeight().width(96.dp).background(colors.glassFill).systemBarsPadding()
                .verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) { content(Modifier.fillMaxWidth().heightIn(min = 64.dp)) }
    } else {
        Row(
            modifier.fillMaxWidth().background(colors.glassFill).navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) { content(Modifier.weight(1f).heightIn(min = 60.dp)) }
    }
}

@Composable
fun ElektronBottomBar(
    currentRoute: String?,
    onNavigate: (String) -> Unit,
    destinations: List<BottomDestination> = bottomDestinations,
    onReorder: (List<String>, (Boolean) -> Unit) -> Unit = { _, done -> done(true) }
) {
    if (destinations.isEmpty()) return
    val routes = destinations.map { it.route }
    val latestRoutes by rememberUpdatedState(routes)
    val latestReorder by rememberUpdatedState(onReorder)
    var preview by remember { mutableStateOf(routes) }
    var dragged by remember { mutableStateOf<String?>(null) }
    var dragCenter by remember { mutableFloatStateOf(0f) }
    var pending by remember { mutableStateOf(false) }
    var dragStartOrder by remember { mutableStateOf(routes) }
    LaunchedEffect(routes) { if (dragged == null && !pending) preview = routes }
    val commit: (List<String>) -> Unit = { order ->
        preview = order; pending = true
        latestReorder(order) { success ->
            pending = false
            if (!success) preview = latestRoutes
        }
    }
    val latestCommit by rememberUpdatedState(commit)
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // Podpis zawsze w jednej linii (patrz labelStyle) - miejsce na jedną linię, nie dwie: pasek
    // 84 dp zamiast 100 dp przy zwykłej czcionce (132 -> 100 dp przy 2,0), więcej miejsca na plan.
    val labelHeight = (16 * density.fontScale).dp
    val barHeight = (58 + 16 * density.fontScale).dp
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f))
        Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            BoxWithConstraints(Modifier.fillMaxWidth().windowInsetsPadding(NavigationBarDefaults.windowInsets).height(barHeight)) {
                val widthPx = constraints.maxWidth.toFloat()
                val slotWidth = maxWidth / destinations.size
                val halfSlot = widthPx / destinations.size / 2
                val byRoute = destinations.associateBy { it.route }
                // Jedna wielkość podpisów dla całego paska: najdłuższy ("Zastępstwa") mieści się w jednej
                // linii. Przy 6 zakładkach dawniej łamał się w środku słowa ("Zastępstw / a").
                // Najwyżej do 75% - dalej wielokropek, bez łamania słowa.
                val baseLabelStyle = MaterialTheme.typography.labelSmall
                val labelMeasurer = androidx.compose.ui.text.rememberTextMeasurer()
                val captions = destinations.map { if (it.route == ElektronRoutes.DASHBOARD) "Start" else it.label }
                val labelWidthPx = with(density) { (slotWidth - 8.dp).toPx() }
                val labelStyle = remember(captions, labelWidthPx, baseLabelStyle, density) {
                    val widest = captions.maxOfOrNull {
                        labelMeasurer.measure(it, baseLabelStyle, maxLines = 1, softWrap = false).size.width
                    } ?: 0
                    val scale = if (widest <= 0 || widest <= labelWidthPx) 1f else (labelWidthPx / widest).coerceAtLeast(0.75f)
                    fun androidx.compose.ui.unit.TextUnit.scaled() = if (isSpecified) this * scale else this
                    if (scale == 1f) baseLabelStyle
                    else baseLabelStyle.copy(fontSize = baseLabelStyle.fontSize.scaled(), letterSpacing = baseLabelStyle.letterSpacing.scaled())
                }
                val displayOrder = preview.takeIf { it.toSet() == routes.toSet() } ?: routes
                Box(Modifier.fillMaxSize().pointerInput(destinations.map { it.route }.toSet(), widthPx, rtl) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { point ->
                            if (!pending && preview.size > 1) {
                                val index = NavigationOrder.targetIndex(point.x, widthPx, preview.size, rtl)
                                dragged = preview.getOrNull(index)
                                dragStartOrder = preview
                                dragCenter = NavigationOrder.slotLeft(index, widthPx, preview.size, rtl) + halfSlot
                            }
                        },
                        onDrag = { change, amount ->
                            dragged?.let { route ->
                                change.consume()
                                dragCenter = (dragCenter + amount.x).coerceIn(halfSlot, widthPx - halfSlot)
                                val target = NavigationOrder.targetIndex(dragCenter, widthPx, preview.size, rtl)
                                preview = NavigationOrder.move(preview, route, target)
                            }
                        },
                        onDragEnd = {
                            val changed = dragged != null && preview != dragStartOrder
                            dragged = null
                            if (changed) latestCommit(preview)
                        },
                        onDragCancel = { dragged = null; preview = latestRoutes }
                    )
                }) {
                    displayOrder.forEachIndexed { index, route ->
                        val dest = byRoute[route] ?: return@forEachIndexed
                        key(route) {
                            val isDragged = dragged == route
                            val targetX = if (isDragged) dragCenter - halfSlot else NavigationOrder.slotLeft(index, widthPx, displayOrder.size, rtl)
                            val animatedX by animateFloatAsState(targetX,
                                animationSpec = if (isDragged) snap() else spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium), label = "tabPosition")
                            val scale by animateFloatAsState(if (isDragged) 1.12f else 1f, label = "tabLift")
                            val interaction = remember { MutableInteractionSource() }
                            val selected = currentRoute == route
                            val color by animateColorAsState(
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                label = "tabTint"
                            )
                            val pillColor by animateColorAsState(
                                if (selected || isDragged) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f)
                                else Color.Transparent,
                                label = "tabPill"
                            )
                            val pillShape = RoundedCornerShape(16.dp)
                            val caption = if (route == ElektronRoutes.DASHBOARD) "Start" else dest.label
                            Column(
                                Modifier.align(AbsoluteAlignment.TopLeft).width(slotWidth).fillMaxHeight().zIndex(if (isDragged) 1f else 0f)
                                    .graphicsLayer {
                                        translationX = if (isDragged) targetX else animatedX
                                    }
                                    .clickable(interactionSource = interaction, indication = null,
                                        enabled = dragged == null && !pending, role = Role.Tab) { onNavigate(route) }
                                    .semantics(mergeDescendants = true) {
                                        this.selected = selected
                                        contentDescription = dest.label
                                        stateDescription = "Pozycja ${index + 1} z ${displayOrder.size}"
                                        customActions = buildList {
                                            if (!pending && index > 0) add(CustomAccessibilityAction("Przesuń wcześniej") {
                                                latestCommit(NavigationOrder.move(preview, route, index - 1)); true
                                            })
                                            if (!pending && index < preview.lastIndex) add(CustomAccessibilityAction("Przesuń później") {
                                                latestCommit(NavigationOrder.move(preview, route, index + 1)); true
                                            })
                                        }
                                    }.padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Top
                            ) {
                                // Keep the slot stationary in size: only the pill icon indicator lifts.
                                // The shared interaction source confines pressed feedback to the pill.
                                Box(
                                    Modifier
                                        .width(minOf(56.dp, (slotWidth - 8.dp).coerceAtLeast(36.dp)))
                                        .height(34.dp)
                                        .graphicsLayer { scaleX = scale; scaleY = scale }
                                        .shadow(if (isDragged) 6.dp else 0.dp, pillShape)
                                        .clip(pillShape)
                                        .background(pillColor)
                                        .then(
                                            if (selected || isDragged) Modifier.border(
                                                1.dp,
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                                pillShape
                                            ) else Modifier
                                        )
                                        .indication(interaction, LocalIndication.current),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(if (selected) dest.selectedIcon else dest.icon, null, tint = color, modifier = Modifier.size(22.dp))
                                }
                                Spacer(Modifier.height(5.dp))
                                Box(Modifier.fillMaxWidth().height(labelHeight).padding(horizontal = 4.dp), contentAlignment = Alignment.TopCenter) {
                                    Text(
                                        caption,
                                        color = color,
                                        style = labelStyle,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
