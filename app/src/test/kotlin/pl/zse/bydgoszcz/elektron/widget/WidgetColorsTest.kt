package pl.zse.bydgoszcz.elektron.widget

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.zse.bydgoszcz.elektron.domain.model.AccentColor
import pl.zse.bydgoszcz.elektron.domain.model.AccentSetting
import pl.zse.bydgoszcz.elektron.domain.model.WidgetColorMode
import pl.zse.bydgoszcz.elektron.domain.model.WidgetLook
import pl.zse.bydgoszcz.elektron.domain.model.WidgetThemeOverride

class WidgetColorsTest {

    @Test
    fun swissDefaultHasDistinctAccentAndContainerForProgressBarAndHighlightedRow() {
        val (day, night) = WidgetPalettes.resolvePair(
            context = null,
            dynamic = false,
            opacity = 100,
            accent = AccentSetting(AccentColor.SWISS),
            look = WidgetLook()
        )
        // Regresja v2.2.3: accent == accentContainer ukrywało pasek postępu i numer lekcji.
        assertNotEquals(day.accent, day.accentContainer)
        assertNotEquals(night.accent, night.accentContainer)
        assertEquals(day.textPrimary, day.onAccentContainer)
        assertEquals(night.textPrimary, night.onAccentContainer)
    }

    @Test
    fun customWidgetColorOverridesAppAccentIndependently() {
        val appAccent = AccentSetting(AccentColor.BLUE)
        val widgetAccent = AccentSetting(AccentColor.PURPLE)

        val (_, followNight) = WidgetPalettes.resolvePair(
            context = null,
            dynamic = false,
            opacity = 100,
            accent = appAccent,
            look = WidgetLook(colorMode = WidgetColorMode.FOLLOW_APP)
        )
        val (_, customNight) = WidgetPalettes.resolvePair(
            context = null,
            dynamic = false,
            opacity = 100,
            accent = appAccent,
            look = WidgetLook(colorMode = WidgetColorMode.CUSTOM, accent = widgetAccent)
        )
        assertNotEquals(followNight.accent, customNight.accent)
        assertNotEquals(followNight.accentContainer, customNight.accentContainer)
    }

    @Test
    fun tintedBackgroundTintsSurfaceWhilePreservingOpacity() {
        val (plainDay, plainNight) = WidgetPalettes.resolvePair(
            context = null,
            dynamic = false,
            opacity = 60,
            accent = AccentSetting(AccentColor.GREEN),
            look = WidgetLook(opacity = 60, tintedBackground = false)
        )
        val (tintedDay, tintedNight) = WidgetPalettes.resolvePair(
            context = null,
            dynamic = false,
            opacity = 60,
            accent = AccentSetting(AccentColor.GREEN),
            look = WidgetLook(opacity = 60, tintedBackground = true)
        )

        assertNotEquals(plainDay.background, tintedDay.background)
        assertNotEquals(plainNight.background, tintedNight.background)
        assertEquals(0.6f, tintedDay.background.alpha, 0.01f)
        assertEquals(0.6f, tintedNight.background.alpha, 0.01f)
        assertTrue(tintedNight.background.red < 0.25f && tintedNight.background.green > tintedNight.background.red)
    }

    @Test
    fun widgetEnumKeysFallbackSafely() {
        assertEquals(WidgetColorMode.FOLLOW_APP, WidgetColorMode.fromKey(null))
        assertEquals(WidgetColorMode.CUSTOM, WidgetColorMode.fromKey("custom"))
        assertEquals(WidgetThemeOverride.FOLLOW_APP, WidgetThemeOverride.fromKey("unknown"))
        assertEquals(WidgetThemeOverride.DARK, WidgetThemeOverride.fromKey("dark"))
    }
}
