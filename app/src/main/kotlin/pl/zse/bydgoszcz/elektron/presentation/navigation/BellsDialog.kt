package pl.zse.bydgoszcz.elektron.presentation.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pl.zse.bydgoszcz.elektron.domain.model.Lesson
import pl.zse.bydgoszcz.elektron.domain.util.AppClock
import pl.zse.bydgoszcz.elektron.presentation.common.rememberNow
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalSwissColors
import pl.zse.bydgoszcz.elektron.presentation.common.theme.SwissType
import java.time.Duration
import java.time.LocalTime

private data class BellSlot(
    val number: Int,
    val from: LocalTime,
    val to: LocalTime,
    val breakAfterMin: Long?
)

private val DEFAULT_ZSE_BELLS = listOf(
    1 to (LocalTime.of(8, 0) to LocalTime.of(8, 45)),
    2 to (LocalTime.of(8, 55) to LocalTime.of(9, 40)),
    3 to (LocalTime.of(9, 50) to LocalTime.of(10, 35)),
    4 to (LocalTime.of(10, 45) to LocalTime.of(11, 30)),
    5 to (LocalTime.of(11, 45) to LocalTime.of(12, 30)),
    6 to (LocalTime.of(12, 40) to LocalTime.of(13, 25)),
    7 to (LocalTime.of(13, 30) to LocalTime.of(14, 15)),
    8 to (LocalTime.of(14, 20) to LocalTime.of(15, 5)),
    9 to (LocalTime.of(15, 10) to LocalTime.of(15, 55))
)

/**
 * Okno rozkładu godzin lekcyjnych i przerw (wyliczane z planu lub domyślne dzwonki ZSE).
 */
@Composable
fun BellsDialog(
    lessons: List<Lesson>,
    onDismiss: () -> Unit
) {
    val swiss = LocalSwissColors.current
    val current = rememberNow().value
    val now = current.toLocalTime()
    // W weekend dzwonków nie ma - bez tego sobotnia 10:00 pokazywała trwającą lekcję.
    val schoolDay = current.dayOfWeek <= java.time.DayOfWeek.FRIDAY

    val slots = remember(lessons) {
        val fromPlan = lessons
            .distinctBy { it.number }
            .sortedBy { it.number }
            .map { it.number to (it.timeFrom to it.timeTo) }
        val raw = if (fromPlan.size >= 4) fromPlan else DEFAULT_ZSE_BELLS
        raw.mapIndexed { index, (num, range) ->
            val next = raw.getOrNull(index + 1)
            val breakMin = next?.let { Duration.between(range.second, it.second.first).toMinutes().takeIf { m -> m > 0 } }
            BellSlot(num, range.first, range.second, breakMin)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = swiss.bgSurface,
        title = {
            Column {
                Text("Dzwonki", style = SwissType.kicker, color = swiss.inkMuted)
                Spacer(Modifier.height(2.dp))
                Text("Godziny lekcji i przerw", style = MaterialTheme.typography.titleLarge, color = swiss.inkPrimary)
            }
        },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                slots.forEachIndexed { idx, slot ->
                    val isOngoing = schoolDay && now >= slot.from && now < slot.to
                    val isBreakAfter = schoolDay && slot.breakAfterMin != null && now >= slot.to &&
                        slots.getOrNull(idx + 1)?.let { now < it.from } == true

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isOngoing) swiss.accentTint else swiss.bgSurfaceElevated)
                            .border(
                                1.dp,
                                if (isOngoing) swiss.accentBorder else swiss.borderSubtle,
                                RoundedCornerShape(12.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                slot.number.toString(),
                                style = SwissType.monoTime,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isOngoing) swiss.accent else swiss.inkMuted
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                "${slot.from}–${slot.to}",
                                style = SwissType.monoTime,
                                color = if (isOngoing) swiss.accent else swiss.inkPrimary
                            )
                        }
                        if (isOngoing) {
                            Text(
                                "Teraz",
                                style = SwissType.monoBadge,
                                color = swiss.accent
                            )
                        } else if (slot.breakAfterMin != null) {
                            Text(
                                "przerwa ${slot.breakAfterMin} min",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isBreakAfter) swiss.signal else swiss.inkSecondary
                            )
                        }
                    }
                    if (idx < slots.lastIndex) {
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Zamknij", color = swiss.inkPrimary, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}
