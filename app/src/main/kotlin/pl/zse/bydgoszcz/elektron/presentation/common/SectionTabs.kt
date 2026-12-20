package pl.zse.bydgoszcz.elektron.presentation.common

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import pl.zse.bydgoszcz.elektron.presentation.common.theme.LocalSwissColors

/** Etykiety zachowują pełną szerokość również przy dużym tekście systemowym. */
@Composable
internal fun SectionTabs(
    labels: List<String>,
    active: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit
) {
    val colors = LocalSwissColors.current
    val scroll = rememberScrollState()
    var center by remember { mutableIntStateOf(0) }
    LaunchedEffect(center, scroll.viewportSize) {
        scroll.animateScrollTo((center - scroll.viewportSize / 2).coerceIn(0, scroll.maxValue))
    }
    Row(modifier.horizontalScroll(scroll).selectableGroup()) {
        labels.forEachIndexed { index, label ->
            val selected = index == active
            Box(
                Modifier.onGloballyPositioned {
                    if (selected) center = it.positionInParent().x.toInt() + it.size.width / 2
                }.selectable(selected, role = Role.Tab) { onSelect(index) }
                    .heightIn(min = 48.dp).width(IntrinsicSize.Max),
                contentAlignment = Alignment.Center
            ) {
                Text(label, Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) colors.accent else colors.inkSecondary)
                if (selected) {
                    Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 12.dp)
                        .height(3.dp).background(colors.accent, MaterialTheme.shapes.small))
                }
            }
        }
    }
}
