package pl.zse.bydgoszcz.elektron.presentation.common.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Swiss Signal OLED v2 Design Tokens (Nothing OS / Dieter Rams):
 * czysta czerń OLED (#000000) albo Grafit (#0B0B0D), ostra biel (#F5F5F7),
 * zdyscyplinowany koralowy sygnał (#FF4D2E) i stonowana zieleń zapasu (#34D399).
 */
@Immutable
data class SwissColors(
    val bgBase: Color,
    val bgSurface: Color,
    val bgSurfaceElevated: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val inkOnLight: Color,
    val heroBg: Color,
    val heroInk: Color,
    val heroInkSecondary: Color,
    val signal: Color,
    val signalTint: Color,
    val signalBorder: Color,
    val safe: Color,
    val borderSubtle: Color,
    val borderActive: Color,
    val dockGlass: Color,
    val dockBorder: Color,
    val accent: Color = signal,
    val accentTint: Color = signalTint,
    val accentBorder: Color = signalBorder,
    val isDark: Boolean,
    val isPureOled: Boolean
)

val OledSwissColors = SwissColors(
    bgBase = Color(0xFF000000),
    bgSurface = Color(0xFF0D0D0F),
    bgSurfaceElevated = Color(0xFF16161A),
    inkPrimary = Color(0xFFF5F5F7),
    inkSecondary = Color(0xFFA1A1AA),
    inkMuted = Color(0xFF63636B),
    inkOnLight = Color(0xFF000000),
    heroBg = Color(0xFFF5F5F7),
    heroInk = Color(0xFF000000),
    heroInkSecondary = Color(0xFF44444C),
    signal = Color(0xFFFF4D2E),
    signalTint = Color(0x1FFF4D2E),
    signalBorder = Color(0x61FF4D2E),
    safe = Color(0xFF34D399),
    borderSubtle = Color(0x14FFFFFF),
    borderActive = Color(0x47FFFFFF),
    dockGlass = Color(0xEB101014),
    dockBorder = Color(0x1FFFFFFF),
    isDark = true,
    isPureOled = true
)

val GraphiteSwissColors = OledSwissColors.copy(
    bgBase = Color(0xFF0B0B0D),
    bgSurface = Color(0xFF141418),
    bgSurfaceElevated = Color(0xFF1E1E24),
    dockGlass = Color(0xEB18181D),
    isPureOled = false
)

val LightSwissColors = SwissColors(
    bgBase = Color(0xFFF6F6F4),
    bgSurface = Color(0xFFFFFFFF),
    bgSurfaceElevated = Color(0xFFECECE9),
    inkPrimary = Color(0xFF0C0C0E),
    inkSecondary = Color(0xFF52525B),
    inkMuted = Color(0xFF71717A),
    inkOnLight = Color(0xFFFFFFFF),
    heroBg = Color(0xFF0C0C0E),
    heroInk = Color(0xFFF5F5F7),
    heroInkSecondary = Color(0xFFA1A1AA),
    signal = Color(0xFFE0391C),
    signalTint = Color(0x14E0391C),
    signalBorder = Color(0x52E0391C),
    safe = Color(0xFF059669),
    borderSubtle = Color(0x17000000),
    borderActive = Color(0x45000000),
    dockGlass = Color(0xF0FFFFFF),
    dockBorder = Color(0x1A000000),
    isDark = false,
    isPureOled = false
)

val LocalSwissColors = staticCompositionLocalOf { OledSwissColors }

object ElektronColors {
    val Brand = Color(0xFFF5F5F7)
    val Signal = Color(0xFFFF4D2E)
    val SubstitutionLight = Color(0xFFE0391C)
    val SubstitutionDark = Color(0xFFFF4D2E)
    val SafeDark = Color(0xFF34D399)
    val SafeLight = Color(0xFF059669)
}

val LightColors = lightColorScheme(
    primary = Color(0xFF0C0C0E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4E4E7),
    onPrimaryContainer = Color(0xFF09090B),
    secondary = Color(0xFF52525B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFECECE9),
    onSecondaryContainer = Color(0xFF18181B),
    tertiary = Color(0xFFE0391C),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFCE6E2),
    onTertiaryContainer = Color(0xFF5E1408),
    error = Color(0xFFE0391C),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF640B0B),
    background = Color(0xFFF6F6F4),
    onBackground = Color(0xFF0C0C0E),
    surface = Color(0xFFF6F6F4),
    onSurface = Color(0xFF0C0C0E),
    surfaceVariant = Color(0xFFFFFFFF),
    onSurfaceVariant = Color(0xFF52525B),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFECECE9),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFFFFFFF),
    outline = Color(0xFFD4D4D8),
    outlineVariant = Color(0xFFE4E4E7)
)

fun oledDarkColorScheme(graphite: Boolean = false) = darkColorScheme(
    primary = Color(0xFFF5F5F7),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF232329),
    onPrimaryContainer = Color(0xFFF5F5F7),
    secondary = Color(0xFFA1A1AA),
    onSecondary = Color(0xFF000000),
    secondaryContainer = if (graphite) Color(0xFF1E1E24) else Color(0xFF16161A),
    onSecondaryContainer = Color(0xFFF5F5F7),
    tertiary = Color(0xFFFF4D2E),
    onTertiary = Color(0xFF000000),
    tertiaryContainer = Color(0xFF2A120E),
    onTertiaryContainer = Color(0xFFFFCFC7),
    error = Color(0xFFFF4D2E),
    onError = Color(0xFF000000),
    errorContainer = Color(0xFF2D110D),
    onErrorContainer = Color(0xFFFFD5CE),
    background = if (graphite) Color(0xFF0B0B0D) else Color(0xFF000000),
    onBackground = Color(0xFFF5F5F7),
    surface = if (graphite) Color(0xFF0B0B0D) else Color(0xFF000000),
    onSurface = Color(0xFFF5F5F7),
    surfaceVariant = if (graphite) Color(0xFF141418) else Color(0xFF0D0D0F),
    onSurfaceVariant = Color(0xFFA1A1AA),
    surfaceContainerLowest = if (graphite) Color(0xFF0B0B0D) else Color(0xFF000000),
    surfaceContainerLow = if (graphite) Color(0xFF141418) else Color(0xFF0D0D0F),
    surfaceContainer = if (graphite) Color(0xFF18181D) else Color(0xFF101014),
    surfaceContainerHigh = if (graphite) Color(0xFF1E1E24) else Color(0xFF16161A),
    surfaceContainerHighest = if (graphite) Color(0xFF141418) else Color(0xFF0D0D0F),
    outline = Color(0xFF32323A),
    outlineVariant = Color(0xFF222228)
)

val DarkColors = oledDarkColorScheme(graphite = false)

fun customSwissColors(base: SwissColors, tones: AccentTones): SwissColors = base.copy(
    heroBg = tones.primary,
    heroInk = tones.onPrimary,
    heroInkSecondary = tones.onPrimary.copy(alpha = 0.72f),
    inkOnLight = tones.onPrimary,
    accent = tones.primary,
    accentTint = tones.primary.copy(alpha = if (base.isDark) 0.16f else 0.10f),
    accentBorder = tones.primary.copy(alpha = if (base.isDark) 0.45f else 0.36f)
)
