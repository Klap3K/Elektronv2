package pl.zse.bydgoszcz.elektron.widget

import pl.zse.bydgoszcz.elektron.domain.model.AccentSetting
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.glance.unit.ColorProvider
import pl.zse.bydgoszcz.elektron.domain.repository.ThemeMode
import androidx.glance.color.ColorProvider as DayNightColorProvider

/**
 * Kolory widżetu wyliczone z ustawień aplikacji:
 *  - motyw jasny/ciemny/systemowy jak w aplikacji (dawniej widżety zawsze szły za systemem),
 *  - kolory z tapety (Android 12+), jeśli włączone w Ustawieniach; inaczej paleta z logo.
 */
data class WidgetPalette(
    val background: ColorProvider,
    val textPrimary: ColorProvider,
    val textSecondary: ColorProvider,
    val textFaded: ColorProvider,
    val accent: ColorProvider,
    val accentContainer: ColorProvider,
    val onAccentContainer: ColorProvider,
    val substitution: ColorProvider,
    val substitutionContainer: ColorProvider,
    /** Tło wiersza bez podświetlenia — jawnie przezroczyste (patrz DayPlanWidget.LessonRow). */
    val transparent: ColorProvider = ColorProvider(Color.Transparent)
)

/** Paleta dostarczana do treści widżetu (provideContent -> CompositionLocalProvider). */
val LocalWidgetPalette = staticCompositionLocalOf { WidgetPalettes.create(null, ThemeMode.SYSTEM, dynamic = false) }

/** Dostęp do bieżącej palety z kodu widżetów: WidgetColors.accent itd. */
object WidgetColors {
    val background: ColorProvider @Composable get() = LocalWidgetPalette.current.background
    val textPrimary: ColorProvider @Composable get() = LocalWidgetPalette.current.textPrimary
    val textSecondary: ColorProvider @Composable get() = LocalWidgetPalette.current.textSecondary
    val textFaded: ColorProvider @Composable get() = LocalWidgetPalette.current.textFaded
    val accent: ColorProvider @Composable get() = LocalWidgetPalette.current.accent
    val accentContainer: ColorProvider @Composable get() = LocalWidgetPalette.current.accentContainer
    val onAccentContainer: ColorProvider @Composable get() = LocalWidgetPalette.current.onAccentContainer
    val substitution: ColorProvider @Composable get() = LocalWidgetPalette.current.substitution
    val substitutionContainer: ColorProvider @Composable get() = LocalWidgetPalette.current.substitutionContainer
    val transparent: ColorProvider @Composable get() = LocalWidgetPalette.current.transparent
}

object WidgetPalettes {

    /**
     * [opacity] - krycie tła widżetu w procentach (Ustawienia -> Widżety).
     *
     * Paleta 1:1 z systemem Swiss Signal: monochromatyczne cyfry i lekcje, koralowy sygnał tylko
     * dla zastępstw. [context], [dynamic] i [accent] zostają dla zgodności wywołań.
     */
    fun create(
        context: Context?,
        mode: ThemeMode,
        dynamic: Boolean,
        opacity: Int = 100,
        accent: AccentSetting = AccentSetting()
    ): WidgetPalette {
        val bgAlpha = opacity.coerceIn(0, 100) / 100f

        fun role(dayHex: Long, nightHex: Long, alpha: Float = 1f): ColorProvider {
            val day = Color(dayHex).copy(alpha = alpha)
            val night = Color(nightHex).copy(alpha = alpha)
            return when (mode) {
                ThemeMode.LIGHT -> ColorProvider(day)
                ThemeMode.DARK -> ColorProvider(night)
                ThemeMode.SYSTEM -> DayNightColorProvider(day = day, night = night)
            }
        }

        return WidgetPalette(
            background = role(0xFFFFFFFF, 0xFF000000, bgAlpha),
            textPrimary = role(0xFF0C0C0E, 0xFFF5F5F7),
            textSecondary = role(0xFF52525B, 0xFFA1A1AA),
            textFaded = role(0xFF71717A, 0xFF63636B),
            accent = role(0xFF0C0C0E, 0xFFF5F5F7),
            accentContainer = role(0xFF0C0C0E, 0xFFF5F5F7),
            onAccentContainer = role(0xFFFFFFFF, 0xFF000000),
            substitution = role(0xFFE0391C, 0xFFFF4D2E),
            substitutionContainer = role(0x14E0391C, 0x1FFF4D2E)
        )
    }
}
