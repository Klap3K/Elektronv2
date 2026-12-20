package pl.zse.bydgoszcz.elektron.presentation.common.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp

internal val slateEnd = Color(0xFF161C24)
private val slate = Brush.verticalGradient(listOf(GraphiteSwissColors.bgBase, slateEnd))
private val highlight = BorderStroke(
    Dp.Hairline,
    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.06f)))
)

@Composable
internal fun Modifier.slateBackground(): Modifier {
    val colors = LocalSwissColors.current
    return if (colors.isDark && !colors.isPureOled) background(slate) else background(colors.bgBase)
}

internal val SwissColors.glassEdge: BorderStroke? get() = if (isDark) highlight else null
internal val SwissColors.glassFill: Color get() = if (isDark) Color.White.copy(alpha = 0.06f) else bgSurface

internal fun Modifier.glassSelection(colors: SwissColors, shape: Shape): Modifier =
    background(colors.accentTint, shape).then(
        colors.glassEdge?.let { Modifier.border(it, shape) } ?: Modifier
    )
