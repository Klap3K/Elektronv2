package pl.zse.bydgoszcz.elektron.presentation.common.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class SwissColors(
    val bgBase: Color,
    val bgSurface: Color,
    val bgSurfaceElevated: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val inkDisabled: Color,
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
    bgSurface = Color(0xFF1B2027),
    bgSurfaceElevated = Color(0xFF282F38),
    inkPrimary = Color(0xFFF3F5F7),
    inkSecondary = Color(0xFF9AA3AE),
    inkMuted = Color(0xFF9AA3AE),
    inkDisabled = Color(0xFF63636B),
    inkOnLight = Color(0xFF000000),
    heroBg = Color(0xFFF3F5F7),
    accent = Color(0xFFF3F5F7),
    accentTint = Color(0x1AFFFFFF),
    accentBorder = Color(0x38FFFFFF),
    heroInk = Color(0xFF000000),
    heroInkSecondary = Color(0xFF44444C),
    signal = Color(0xFFC49A5B),
    signalTint = Color(0x14C49A5B),
    signalBorder = Color(0x61C49A5B),
    safe = Color(0xFFF3F5F7),
    borderSubtle = Color(0x14FFFFFF),
    borderActive = Color(0x47FFFFFF),
    dockGlass = Color(0xEB1B2027),
    dockBorder = Color(0x1FFFFFFF),
    isDark = true,
    isPureOled = true
)

val GraphiteSwissColors = OledSwissColors.copy(
    bgBase = Color(0xFF0D1117),
    bgSurface = Color(0xFF21262D),
    bgSurfaceElevated = Color(0xFF2B323B),
    dockGlass = Color(0xEB21262D),
    isPureOled = false
)

val LightSwissColors = SwissColors(
    bgBase = Color(0xFFF6F6F4),
    bgSurface = Color(0xFFFFFFFF),
    bgSurfaceElevated = Color(0xFFECECE9),
    inkPrimary = Color(0xFF0C0C0E),
    inkSecondary = Color(0xFF52525B),
    // 5.1:1 na #F6F6F4, 4.7:1 na #ECECE9 — mikro-etykiety czytelne (WCAG AA).
    inkMuted = Color(0xFF68686F),
    inkDisabled = Color(0xFF71717A),
    inkOnLight = Color(0xFFFFFFFF),
    heroBg = Color(0xFF394754),
    accent = Color(0xFF394754),
    accentTint = Color(0x17394754),
    accentBorder = Color(0x55394754),
    heroInk = Color(0xFFF3F5F7),
    heroInkSecondary = Color(0xFFE0E6EC),
    // Ciemniejszy koral: 5.0:1 na tle strony, 5.4:1 na bieli (wcześniej 4.1:1 — poniżej AA).
    signal = Color(0xFFC7300F),
    signalTint = Color(0x14C7300F),
    signalBorder = Color(0x52C7300F),
    // Ciemniejsza zieleń: 5.1:1 na tle strony (wcześniej 3.5:1).
    safe = Color(0xFF047857),
    borderSubtle = Color(0x17000000),
    borderActive = Color(0x45000000),
    dockGlass = Color(0xF0FFFFFF),
    dockBorder = Color(0x1A000000),
    isDark = false,
    isPureOled = false
)

val LocalSwissColors = staticCompositionLocalOf { GraphiteSwissColors }

object ElektronColors {
    val Brand = Color(0xFFF3F5F7)
    val Signal = Color(0xFFC49A5B)
    val SubstitutionLight = Color(0xFFC7300F)
    val SubstitutionDark = Color(0xFFC49A5B)
    val SafeDark = Color(0xFFF3F5F7)
    val SafeLight = Color(0xFF047857)
}

val LightColors = lightColorScheme(
    primary = Color(0xFF394754),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E6EC),
    onPrimaryContainer = Color(0xFF09090B),
    secondary = Color(0xFF52525B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFECECE9),
    onSecondaryContainer = Color(0xFF18181B),
    tertiary = Color(0xFFC7300F),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFCE6E2),
    onTertiaryContainer = Color(0xFF5E1408),
    error = Color(0xFFC7300F),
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

fun oledDarkColorScheme(graphite: Boolean = true) = darkColorScheme(
    primary = Color(0xFFF3F5F7),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF2B323B),
    onPrimaryContainer = Color(0xFFF3F5F7),
    secondary = Color(0xFF9AA3AE),
    onSecondary = Color(0xFF000000),
    secondaryContainer = if (graphite) Color(0xFF2B323B) else Color(0xFF282F38),
    onSecondaryContainer = Color(0xFFF3F5F7),
    tertiary = Color(0xFFC49A5B),
    onTertiary = Color(0xFF000000),
    tertiaryContainer = Color(0xFF392E20),
    onTertiaryContainer = Color(0xFFF1D4AA),
    error = Color(0xFFE7A8A0),
    onError = Color(0xFF000000),
    errorContainer = Color(0xFF2D110D),
    onErrorContainer = Color(0xFFFFD5CE),
    background = if (graphite) Color(0xFF0D1117) else Color(0xFF000000),
    onBackground = Color(0xFFF3F5F7),
    surface = if (graphite) Color(0xFF0D1117) else Color(0xFF000000),
    onSurface = Color(0xFFF3F5F7),
    surfaceVariant = if (graphite) Color(0xFF21262D) else Color(0xFF1B2027),
    onSurfaceVariant = Color(0xFF9AA3AE),
    surfaceContainerLowest = if (graphite) Color(0xFF0D1117) else Color(0xFF000000),
    surfaceContainerLow = if (graphite) Color(0xFF21262D) else Color(0xFF1B2027),
    surfaceContainer = if (graphite) Color(0xFF21262D) else Color(0xFF1B2027),
    surfaceContainerHigh = if (graphite) Color(0xFF2B323B) else Color(0xFF282F38),
    surfaceContainerHighest = if (graphite) Color(0xFF21262D) else Color(0xFF1B2027),
    outline = Color(0xFF32323A),
    outlineVariant = Color(0xFF222228)
)

val DarkColors = oledDarkColorScheme()

fun customSwissColors(base: SwissColors, tones: AccentTones): SwissColors = base.copy(
    heroBg = tones.primary,
    heroInk = tones.onPrimary,
    heroInkSecondary = tones.onPrimary.copy(alpha = 0.72f),
    inkOnLight = tones.onPrimary,
    accent = tones.primary,
    accentTint = tones.primary.copy(alpha = if (base.isDark) 0.16f else 0.10f),
    accentBorder = tones.primary.copy(alpha = if (base.isDark) 0.45f else 0.36f)
)
