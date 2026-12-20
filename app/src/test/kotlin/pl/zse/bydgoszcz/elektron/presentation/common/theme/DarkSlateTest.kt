package pl.zse.bydgoszcz.elektron.presentation.common.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DarkSlateTest {
    @Test
    fun keyLabelsRemainLegibleOnBothEndsOfTheGradient() {
        val colors = GraphiteSwissColors
        val inks = listOf(colors.inkPrimary, colors.inkSecondary, colors.accent, colors.signal)
        for (base in listOf(colors.bgBase, slateEnd)) {
            for (fill in listOf(Color.Transparent, colors.glassFill, colors.accentTint)) {
                val background = fill.compositeOver(base)
                for (ink in inks) {
                    val contrast = (ink.luminance() + 0.05f) / (background.luminance() + 0.05f)
                    assertTrue("$ink on $background has contrast $contrast", contrast >= 4.5f)
                }
            }
        }
    }

    @Test
    fun selectedGlassIsBrighterAndMatchesMaterialAccent() {
        val colors = GraphiteSwissColors
        assertTrue(colors.glassFill.alpha in 0.05f..0.08f)
        assertTrue(colors.accentTint.alpha in 0.08f..0.12f)
        assertEquals(colors.inkPrimary, colors.accent)
        assertEquals(colors.accent, oledDarkColorScheme().primary)
        assertEquals(Color(0xFFC49A5B), colors.signal)
    }
}
