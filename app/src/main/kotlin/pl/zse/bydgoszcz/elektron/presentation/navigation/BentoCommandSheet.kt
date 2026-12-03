package pl.zse.bydgoszcz.elektron.presentation.navigation

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pl.zse.bydgoszcz.elektron.R
import pl.zse.bydgoszcz.elektron.domain.model.ClassroomDuty
import pl.zse.bydgoszcz.elektron.domain.model.CountdownSettings
import pl.zse.bydgoszcz.elektron.domain.model.SchoolClass
import pl.zse.bydgoszcz.elektron.domain.repository.OledSurfaceMode
import pl.zse.bydgoszcz.elektron.presentation.common.pressable
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalSwissColors
import pl.zse.bydgoszcz.elektron.presentation.common.theme.SwissType

/**
 * Bento Command Sheet (Menu) wysuwane z prawego przycisku Split Floating Dock (3+1).
 */
@Composable
fun BentoCommandSheet(
    visible: Boolean,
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

    Box(Modifier.fillMaxSize()) {
        // Przyciemnione tło
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.72f))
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
                .statusBarsPadding()
                .padding(top = 12.dp),
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
            ) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            var dragOffset by remember { mutableFloatStateOf(0f) }
            val sheetShape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { translationY = dragOffset.coerceAtLeast(0f) }
                    .clip(sheetShape)
                    .background(swiss.bgSurface)
                    .border(1.dp, swiss.borderSubtle, sheetShape)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (dragOffset > 140f) onDismiss()
                                dragOffset = 0f
                            },
                            onDragCancel = { dragOffset = 0f },
                            onVerticalDrag = { _, delta ->
                                dragOffset = (dragOffset + delta).coerceAtLeast(0f)
                            }
                        )
                    }
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 92.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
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

                // Nagłówek arkusza: logo + nazwa + aktywna klasa
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(R.drawable.ic_logo),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(swiss.inkPrimary),
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("ELEKTRON-VULCAN", style = SwissType.kicker, color = swiss.inkMuted)
                            Text(
                                "Centrum poleceń",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = swiss.inkPrimary
                            )
                        }
                    }
                    selectedClassShort?.let { cls ->
                        Surface(
                            shape = CircleShape,
                            color = swiss.bgSurfaceElevated,
                            border = androidx.compose.foundation.BorderStroke(1.dp, swiss.borderSubtle)
                        ) {
                            Text(
                                cls,
                                style = SwissType.monoBadge,
                                color = swiss.inkPrimary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Szybki przełącznik klasy (siatka 4x2 z możliwością rozwinięcia wszystkich klas)
                if (classes.isNotEmpty()) {
                    var showAllClasses by remember { mutableStateOf(false) }
                    val displayedClasses = remember(classes, selectedClassId, showAllClasses) {
                        if (showAllClasses || classes.size <= 8) {
                            classes
                        } else {
                            val top = classes.take(8)
                            val sel = classes.firstOrNull { it.id == selectedClassId }
                            if (sel != null && top.none { it.id == sel.id }) {
                                listOf(sel) + classes.filter { it.id != sel.id }.take(7)
                            } else {
                                top
                            }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("PRZEŁĄCZ KLASĘ", style = SwissType.kicker, color = swiss.inkMuted)
                            if (classes.size > 8) {
                                Text(
                                    text = if (showAllClasses) "Zwiń ▴" else "Wszystkie (${classes.size}) ▾",
                                    style = SwissType.monoBadge,
                                    color = swiss.inkSecondary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { showAllClasses = !showAllClasses }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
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
                                                .height(36.dp)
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
                                                fontWeight = FontWeight.Bold,
                                                color = if (isSelected) swiss.inkOnLight else swiss.inkPrimary,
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

                // Siatka modułów Bento (2x2)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("MODUŁY", style = SwissType.kicker, color = swiss.inkMuted)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BentoModuleTile(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Outlined.EventBusy,
                            badgeText = if (substitutionsCount > 0) "$substitutionsCount dziś" else null,
                            badgeIsSignal = substitutionsCount > 0,
                            title = "Zastępstwa",
                            subtitle = if (substitutionsCount > 0) "Aktywne zmiany" else "Brak zmian",
                            onClick = { onDismiss(); onOpenSubstitutions() }
                        )
                        BentoModuleTile(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Outlined.MailOutline,
                            badgeText = null,
                            badgeIsSignal = false,
                            title = "Wiadomości",
                            subtitle = "Komunikaty konta",
                            onClick = { onDismiss(); onOpenMessages() }
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BentoModuleTile(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Outlined.Campaign,
                            badgeText = null,
                            badgeIsSignal = false,
                            title = "Ogłoszenia",
                            subtitle = "Aktualności ZSE",
                            onClick = { onDismiss(); onOpenAnnouncements() }
                        )
                        BentoModuleTile(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Outlined.CalendarMonth,
                            badgeText = if (upcomingExamsCount > 0) "$upcomingExamsCount" else null,
                            badgeIsSignal = upcomingExamsCount > 0,
                            title = "Sprawdziany",
                            subtitle = if (upcomingExamsCount > 0) "Nadchodzące testy" else "Terminarz iCal",
                            onClick = { onDismiss(); onOpenExams() }
                        )
                    }
                    if (showTransit) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(swiss.bgSurfaceElevated)
                                .border(1.dp, swiss.borderSubtle, RoundedCornerShape(16.dp))
                                .pressable { onDismiss(); onOpenTransit() }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.DirectionsTransit, null, tint = swiss.inkPrimary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Text("Odjazdy komunikacji", style = MaterialTheme.typography.titleSmall, color = swiss.inkPrimary)
                            }
                            Text("NA ŻYWO ›", style = SwissType.monoBadge, color = swiss.inkSecondary)
                        }
                    }
                }

                // Pasek szybkich narzędzi (3 kompaktowe chipy)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("NARZĘDZIA", style = SwissType.kicker, color = swiss.inkMuted)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        QuickToolChip(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Outlined.AccessTime,
                            label = "Dzwonki",
                            onClick = onOpenBells
                        )
                        QuickToolChip(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Outlined.CleaningServices,
                            label = duty?.let { "#${it.currentDutyNumber1}/${it.currentDutyNumber2}" } ?: "Dyżurny",
                            onClick = onOpenDuty
                        )
                        QuickToolChip(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Outlined.HourglassTop,
                            label = if (countdown.enabled) "${countdown.daysRemaining}d" else "Odliczanie",
                            onClick = onOpenCountdown
                        )
                    }
                }

                // Dolny pasek sterowania: Czysty OLED / Grafit + Ustawienia
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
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
                            label = "Grafit",
                            selected = !isOled,
                            modifier = Modifier.weight(1f),
                            onClick = { onSurfaceModeChange(OledSurfaceMode.GRAPHITE) }
                        )
                    }
                    Row(
                        modifier = Modifier
                            .height(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(swiss.bgSurfaceElevated)
                            .border(1.dp, swiss.borderSubtle, RoundedCornerShape(14.dp))
                            .pressable { onDismiss(); onOpenSettings() }
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Outlined.Settings, null, tint = swiss.inkPrimary, modifier = Modifier.size(18.dp))
                        Text("Ustawienia", style = MaterialTheme.typography.labelLarge, color = swiss.inkPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun BentoModuleTile(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    badgeText: String?,
    badgeIsSignal: Boolean,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val swiss = LocalSwissColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(swiss.bgSurfaceElevated)
            .border(1.dp, if (badgeIsSignal) swiss.signalBorder else swiss.borderSubtle, RoundedCornerShape(16.dp))
            .pressable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = swiss.inkPrimary, modifier = Modifier.size(20.dp))
            if (badgeText != null) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (badgeIsSignal) swiss.signalTint else swiss.bgSurface)
                        .border(1.dp, if (badgeIsSignal) swiss.signalBorder else swiss.borderSubtle, RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        badgeText.uppercase(),
                        style = SwissType.monoBadge,
                        color = if (badgeIsSignal) swiss.signal else swiss.inkSecondary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
        Column {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = swiss.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = swiss.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickToolChip(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val swiss = LocalSwissColors.current
    Row(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(swiss.bgSurfaceElevated)
            .border(1.dp, swiss.borderSubtle, RoundedCornerShape(12.dp))
            .pressable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = null, tint = swiss.inkSecondary, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(5.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = swiss.inkPrimary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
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
            .background(if (selected) swiss.heroBg else Color.Transparent)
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
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) swiss.inkOnLight else swiss.inkSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false
        )
    }
}
