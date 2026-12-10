package pl.zse.bydgoszcz.elektron.widget

import android.content.Context
import android.os.Build
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.glance.unit.ColorProvider
import pl.zse.bydgoszcz.elektron.domain.model.AccentColor
import pl.zse.bydgoszcz.elektron.domain.model.AccentSetting
import pl.zse.bydgoszcz.elektron.domain.model.WidgetColorMode
import pl.zse.bydgoszcz.elektron.domain.model.WidgetLook
import pl.zse.bydgoszcz.elektron.domain.repository.ThemeMode
import pl.zse.bydgoszcz.elektron.presentation.common.theme.AccentTones
import pl.zse.bydgoszcz.elektron.presentation.common.theme.Accents
import androidx.glance.color.ColorProvider as DayNightColorProvider

/**
 * Kolory widżetu wyliczone z ustawień aplikacji i widżetów:
 *  - motyw (jak w aplikacji, Auto, Jasny lub Ciemny + adaptacja do jasności tapety),
 *  - akcent kolorystyczny (jak w aplikacji, z tapety Material You lub własny dla widżetów),
 *  - opcjonalne barwione tło i przezroczystość.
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
    /** Subtelne tło scalonego bloku kilku kolejnych lekcji (np. 2.3). */
    val blockContainer: ColorProvider = ColorProvider(Color(0x14FFFFFF)),
    /** Tło wiersza bez podświetlenia — jawnie przezroczyste (patrz DayPlanWidget.LessonRow). */
    val transparent: ColorProvider = ColorProvider(Color.Transparent)
)

/** Konkretne kolory dla pojedynczego trybu (jasny/ciemny), używane przez Glance oraz podgląd w Ustawieniach. */
data class ResolvedWidgetColors(
    val background: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textFaded: Color,
    val accent: Color,
    val accentContainer: Color,
    val onAccentContainer: Color,
    val substitution: Color,
    val substitutionContainer: Color,
    val blockContainer: Color = Color(0x14FFFFFF)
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
    val blockContainer: ColorProvider @Composable get() = LocalWidgetPalette.current.blockContainer
    val transparent: ColorProvider @Composable get() = LocalWidgetPalette.current.transparent
}

object WidgetPalettes {

    fun resolvePair(
        context: Context?,
        dynamic: Boolean,
        opacity: Int = 100,
        accent: AccentSetting = AccentSetting(),
        look: WidgetLook = WidgetLook()
    ): Pair<ResolvedWidgetColors, ResolvedWidgetColors> {
        val bgAlpha = opacity.coerceIn(0, 100) / 100f
        val effectiveDynamic = when (look.colorMode) {
            WidgetColorMode.FOLLOW_APP -> dynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            WidgetColorMode.WALLPAPER -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            WidgetColorMode.CUSTOM -> false
        }
        val effectiveAccent = when (look.colorMode) {
            WidgetColorMode.FOLLOW_APP -> accent
            WidgetColorMode.WALLPAPER -> AccentSetting(AccentColor.SWISS)
            WidgetColorMode.CUSTOM -> look.accent
        }

        val dayTones: AccentTones? = when {
            effectiveDynamic && context != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                val dyn = dynamicLightColorScheme(context)
                AccentTones(dyn.primary, dyn.onPrimary, dyn.primaryContainer, dyn.onPrimaryContainer)
            }
            effectiveAccent.color != AccentColor.SWISS -> Accents.light(effectiveAccent)
            else -> null
        }
        val nightTones: AccentTones? = when {
            effectiveDynamic && context != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                val dyn = dynamicDarkColorScheme(context)
                AccentTones(dyn.primary, dyn.onPrimary, dyn.primaryContainer, dyn.onPrimaryContainer)
            }
            effectiveAccent.color != AccentColor.SWISS -> Accents.dark(effectiveAccent)
            else -> null
        }

        val dayBgBase = when {
            look.tintedBackground && dayTones != null -> lerp(Color.White, dayTones.container, 0.55f)
            look.tintedBackground -> Color(0xFFF3F3EF)
            else -> Color.White
        }
        val nightBgBase = when {
            look.tintedBackground && nightTones != null -> lerp(Color(0xFF0A0A0E), nightTones.container, 0.45f)
            look.tintedBackground -> Color(0xFF0E0E12)
            else -> Color.Black
        }

        val day = ResolvedWidgetColors(
            background = dayBgBase.copy(alpha = bgAlpha),
            textPrimary = Color(0xFF0C0C0E),
            textSecondary = Color(0xFF52525B),
            // 5.1:1 na białym/tle dnia (WCAG AA); ten sam odcień co inkMuted w aplikacji.
            textFaded = Color(0xFF68686F),
            accent = dayTones?.primary ?: Color(0xFF0C0C0E),
            accentContainer = dayTones?.container ?: Color(0xFFECECE9),
            onAccentContainer = dayTones?.onContainer ?: Color(0xFF0C0C0E),
            substitution = Color(0xFFC7300F),
            substitutionContainer = Color(0x1FC7300F),
            blockContainer = Color(0x0D000000)
        )
        val night = ResolvedWidgetColors(
            background = nightBgBase.copy(alpha = bgAlpha),
            textPrimary = Color(0xFFF5F5F7),
            textSecondary = Color(0xFFA1A1AA),
            // 6.1:1 na czerni — jak inkMuted w motywie nocnym aplikacji.
            textFaded = Color(0xFF8A8A93),
            accent = nightTones?.primary ?: Color(0xFFF5F5F7),
            accentContainer = nightTones?.container ?: Color(0xFF1A1A20),
            onAccentContainer = nightTones?.onContainer ?: Color(0xFFF5F5F7),
            substitution = Color(0xFFFF4D2E),
            substitutionContainer = Color(0x29FF4D2E),
            blockContainer = Color(0x14FFFFFF)
        )
        return day to night
    }

    /**
     * [opacity] - krycie tła widżetu w procentach (Ustawienia -> Widżety).
     */
    fun create(
        context: Context?,
        mode: ThemeMode,
        dynamic: Boolean,
        opacity: Int = 100,
        accent: AccentSetting = AccentSetting(),
        look: WidgetLook = WidgetLook()
    ): WidgetPalette {
        val (day, night) = resolvePair(context, dynamic, opacity, accent, look)

        fun role(pick: (ResolvedWidgetColors) -> Color): ColorProvider = when (mode) {
            ThemeMode.LIGHT -> ColorProvider(pick(day))
            ThemeMode.DARK -> ColorProvider(pick(night))
            ThemeMode.SYSTEM -> DayNightColorProvider(day = pick(day), night = pick(night))
        }

        return WidgetPalette(
            background = role { it.background },
            textPrimary = role { it.textPrimary },
            textSecondary = role { it.textSecondary },
            textFaded = role { it.textFaded },
            accent = role { it.accent },
            accentContainer = role { it.accentContainer },
            onAccentContainer = role { it.onAccentContainer },
            substitution = role { it.substitution },
            substitutionContainer = role { it.substitutionContainer },
            blockContainer = role { it.blockContainer }
        )
    }
}
