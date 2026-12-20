package pl.zse.bydgoszcz.elektron.presentation.navigation

import pl.zse.bydgoszcz.elektron.presentation.common.theme.glassEdge
import pl.zse.bydgoszcz.elektron.presentation.common.theme.glassFill
import androidx.compose.material3.TextButton
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import pl.zse.bydgoszcz.elektron.presentation.common.interfaceEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DirectionsTransit
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pl.zse.bydgoszcz.elektron.domain.model.ClassroomDuty
import pl.zse.bydgoszcz.elektron.domain.model.CountdownSettings
import pl.zse.bydgoszcz.elektron.domain.model.SchoolClass
import pl.zse.bydgoszcz.elektron.domain.repository.OledSurfaceMode
import pl.zse.bydgoszcz.elektron.presentation.common.pressable
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalSwissColors
import pl.zse.bydgoszcz.elektron.presentation.common.theme.SwissType

/**
 * Menu dodatkowych ekranów i narzędzi otwierane z zakładki Więcej.
 */
@Composable
fun BentoCommandSheet(
    visible: Boolean,
    rail: Boolean,
    hidden: Set<String>,
    onPrimary: (String) -> Unit,
    classes: List<SchoolClass>,
    selectedClassId: String?,
    selectedClassShort: String?,
    substitutionsCount: Int,
    upcomingExamsCount: Int,
    showTransit: Boolean,
    duty: ClassroomDuty?,
    countdown: CountdownSettings,
    surfaceMode: OledSurfaceMode,
    onSelectClass: (String) -> Unit,
    onOpenSubstitutions: () -> Unit,
    onOpenMessages: () -> Unit,
    onOpenAnnouncements: () -> Unit,
    onOpenExams: () -> Unit,
    onOpenTransit: () -> Unit,
    onOpenBells: () -> Unit,
    onOpenDuty: () -> Unit,
    onOpenCountdown: () -> Unit,
    onSurfaceModeChange: (OledSurfaceMode) -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val swiss = LocalSwissColors.current
    BackHandler(enabled = visible) { onDismiss() }

    Box(Modifier.fillMaxSize().padding(start = if (rail) 96.dp else 0.dp)) {
        // Przyciemnione tło
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.62f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }

        // Wysuwany arkusz Bento Command Sheet
        AnimatedVisibility(
            visible = visible,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .widthIn(max = 620.dp)
                .statusBarsPadding()
                .padding(top = 12.dp),
            enter = slideInVertically(
                initialOffsetY = { it / 12 },
                animationSpec = tween(220, easing = interfaceEasing)
            ) + fadeIn(tween(160, easing = interfaceEasing)),
            exit = slideOutVertically(
                targetOffsetY = { it / 12 },
                animationSpec = tween(160, easing = interfaceEasing)
            ) + fadeOut(tween(140, easing = interfaceEasing))
        ) {
            var dragOffset by remember { mutableFloatStateOf(0f) }
            val sheetShape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { translationY = dragOffset.coerceAtLeast(0f) }
                    .clip(sheetShape)
                    .background(if (swiss.isDark && android.os.Build.VERSION.SDK_INT >= 31) swiss.glassFill else swiss.bgSurface)
                    .border(swiss.glassEdge ?: androidx.compose.foundation.BorderStroke(1.dp, swiss.borderSubtle), sheetShape)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (dragOffset > 64.dp.toPx()) onDismiss()
                                dragOffset = 0f
                            },
                            onDragCancel = { dragOffset = 0f },
                            onVerticalDrag = { _, delta ->
                                dragOffset = (dragOffset + delta).coerceAtLeast(0f)
                            }
                        )
                    }
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 24.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Drag handle
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier
                            .width(38.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(swiss.borderActive)
                    )
                }

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Więcej", style = MaterialTheme.typography.headlineMedium,
                        color = swiss.inkPrimary, modifier = Modifier.weight(1f))
                    TextButton(onClick = { onDismiss(); onOpenSettings() }) { Text("Ustawienia") }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Zamknij menu", tint = swiss.inkSecondary)
                    }
                }

                // Szybki przełącznik klasy
                if (classes.isNotEmpty()) {
                    var showAllClasses by remember { mutableStateOf(false) }
                    Row(Modifier.fillMaxWidth().clickable { showAllClasses = !showAllClasses }
                        .padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(selectedClassShort?.let { "Klasa $it" } ?: "Wybierz klasę",
                            Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = swiss.inkPrimary)
                        Text(if (showAllClasses) "Zwiń" else "Zmień klasę", color = swiss.accent,
                            style = MaterialTheme.typography.labelLarge)
                    }
                    if (showAllClasses) {
                        val displayedClasses = classes
                        val rows = remember(displayedClasses) { displayedClasses.chunked(4) }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            rows.forEach { rowClasses ->
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    rowClasses.forEach { schoolClass ->
                                        val isSelected = schoolClass.id == selectedClassId
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (isSelected) swiss.heroBg else swiss.bgSurfaceElevated)
                                                .border(
                                                    1.dp,
                                                    if (isSelected) swiss.heroBg else swiss.borderSubtle,
                                                    RoundedCornerShape(10.dp)
                                                )
                                                .pressable {
                                                    onSelectClass(schoolClass.id)
                                                    onDismiss()
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                schoolClass.shortName,
                                                style = SwissType.monoTime,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isSelected) swiss.heroInk else swiss.inkPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    repeat(4 - rowClasses.size) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Szkoła", style = MaterialTheme.typography.titleMedium, color = swiss.inkPrimary)
                    if (ElektronRoutes.DASHBOARD in hidden) {
                        TextButton(onClick = { onPrimary(ElektronRoutes.DASHBOARD) }) { Text("Start") }
                    }
                    if (ElektronRoutes.TIMETABLE in hidden) {
                        TextButton(onClick = { onPrimary(ElektronRoutes.TIMETABLE) }) { Text("Plan lekcji") }
                    }
                    if (ElektronRoutes.SUBSTITUTIONS !in hidden) {
                        ModuleRow(
                            icon = Icons.Outlined.EventBusy,
                            badgeText = if (substitutionsCount > 0) "$substitutionsCount" else null,
                            badgeIsSignal = substitutionsCount > 0,
                            title = "Zastępstwa",
                            subtitle = if (substitutionsCount > 0) "Aktywne zmiany" else "Brak zmian",
                            onClick = { onDismiss(); onOpenSubstitutions() }
                        )
                    }
                    ModuleRow(
                        icon = Icons.Outlined.MailOutline,
                        badgeText = null,
                        badgeIsSignal = false,
                        title = "Wiadomości",
                        subtitle = "Informacje o dostępności wiadomości",
                        onClick = { onDismiss(); onOpenMessages() }
                    )
                    if (ElektronRoutes.ANNOUNCEMENTS !in hidden) {
                        ModuleRow(
                            icon = Icons.Outlined.Campaign,
                            badgeText = null,
                            badgeIsSignal = false,
                            title = "Ogłoszenia",
                            subtitle = "Aktualności ZSE",
                            onClick = { onDismiss(); onOpenAnnouncements() }
                        )
                    }
                    ModuleRow(
                        icon = Icons.Outlined.CalendarMonth,
                        badgeText = if (upcomingExamsCount > 0) "$upcomingExamsCount" else null,
                        badgeIsSignal = upcomingExamsCount > 0,
                        title = "Sprawdziany",
                        subtitle = if (upcomingExamsCount > 0) "Najbliższe terminy" else "Terminarz",
                        onClick = { onDismiss(); onOpenExams() }
                    )
                    if (showTransit) {
                        ModuleRow(
                            icon = Icons.Outlined.DirectionsTransit,
                            badgeText = null,
                            badgeIsSignal = false,
                            title = "Odjazdy",
                            subtitle = "Połączenia ze szkoły",
                            onClick = { onDismiss(); onOpenTransit() }
                        )
                    }
                }

                Column {
                    Text("Narzędzia", style = MaterialTheme.typography.titleMedium, color = swiss.inkPrimary)
                    ToolRow(Icons.Outlined.AccessTime, "Dzwonki", onClick = onOpenBells)
                    ToolRow(Icons.Outlined.CleaningServices, "Dyżurni",
                        duty?.let { "${it.currentDutyNumber1} i ${it.currentDutyNumber2}" }, onOpenDuty)
                    ToolRow(Icons.Outlined.HourglassTop, "Odliczanie",
                        if (countdown.enabled) CountdownSettings.formatDays(countdown.daysRemaining) else null, onOpenCountdown)
                }

                // Wariant ciemnego tła
                if (swiss.isDark) Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(swiss.bgSurfaceElevated)
                            .border(1.dp, swiss.borderSubtle, RoundedCornerShape(14.dp))
                            .padding(4.dp)
                    ) {
                        val isOled = surfaceMode == OledSurfaceMode.OLED
                        SurfaceSegmentBtn(
                            label = "Czysty OLED",
                            selected = isOled,
                            modifier = Modifier.weight(1f),
                            onClick = { onSurfaceModeChange(OledSurfaceMode.OLED) }
                        )
                        SurfaceSegmentBtn(
                            label = "Dark Slate",
                            selected = !isOled,
                            modifier = Modifier.weight(1f),
                            onClick = { onSurfaceModeChange(OledSurfaceMode.GRAPHITE) }
                        )
                    }

                }
            }
        }
    }
}

@Composable
private fun ModuleRow(
    icon: ImageVector,
    badgeText: String?,
    badgeIsSignal: Boolean,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val colors = LocalSwissColors.current
    Row(Modifier.fillMaxWidth().pressable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, contentDescription = null, tint = colors.inkSecondary)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.inkSecondary)
        }
        if (badgeText != null) {
            Text(badgeText, color = if (badgeIsSignal) colors.signal else colors.inkSecondary,
                style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun ToolRow(
    icon: ImageVector,
    label: String,
    value: String? = null,
    onClick: () -> Unit
) {
    val colors = LocalSwissColors.current
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, contentDescription = null, tint = colors.inkSecondary)
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = colors.inkPrimary)
        if (value != null) Text(value, style = MaterialTheme.typography.labelLarge, color = colors.inkSecondary)
    }
}

@Composable
private fun SurfaceSegmentBtn(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val swiss = LocalSwissColors.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) swiss.accentTint else Color.Transparent)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) swiss.accent else swiss.inkSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false
        )
    }
}
