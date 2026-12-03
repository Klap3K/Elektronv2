package pl.zse.bydgoszcz.elektron.presentation.common.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Paleta eLektron — akcent z logo (atom #00B6DD) + neutralne tła w stylu iOS
 * (systemGroupedBackground, secondaryLabel, separator).
 *
 * #00B6DD ma na białym za słaby kontrast dla tekstu (~2.3:1), więc w trybie jasnym
 * akcent jest przyciemniony (#007C98), a w ciemnym rozjaśniony (#3DCFEF).
 * Akcent można zmienić w Ustawieniach - patrz Accents.
 */
object ElektronColors {
    val Brand = Color(0xFF00B6DD)

    // Wyróżnienie zastępstw i statusów
    val SubstitutionLight = Color(0xFFF59E0B)
    val SubstitutionDark = Color(0xFFFBBF24)
    val SuccessLight = Color(0xFF16A34A)
    val SuccessDark = Color(0xFF4ADE80)
    val WarningLight = Color(0xFFD97706)
    val WarningDark = Color(0xFFFBBF24)
}

val LightColors = lightColorScheme(
    primary = Color(0xFF007896),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD9F3FA),
    onPrimaryContainer = Color(0xFF003544),
    secondary = Color(0xFF4F5D6B),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE4ECF2),
    onSecondaryContainer = Color(0xFF18222C),
    tertiary = Color(0xFFB85D00),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFEED9),
    onTertiaryContainer = Color(0xFF4A2500),
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF640B0B),
    background = Color(0xFFF3F5F8),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFF3F5F8),
    onSurface = Color(0xFF0F172A),
    // Celowo o odcień inny niż karty (surfaceContainer*): Material wybiera kolor treści po samym
    // kolorze tła i przy identycznym surfaceVariant tytuły w kartach i arkuszach były szare.
    surfaceVariant = Color(0xFFF9FBFD),
    onSurfaceVariant = Color(0xFF5A6573),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFECEFF4),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFFFFFFF),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0)
)

val DarkColors = darkColorScheme(
    primary = Color(0xFF38D4F5),
    onPrimary = Color(0xFF002D3A),
    primaryContainer = Color(0xFF0B313F),
    onPrimaryContainer = Color(0xFFBDF2FF),
    secondary = Color(0xFF9FB0C2),
    onSecondary = Color(0xFF141E28),
    secondaryContainer = Color(0xFF1E2636),
    onSecondaryContainer = Color(0xFFE2E8F0),
    tertiary = Color(0xFFFFA929),
    onTertiary = Color(0xFF381F00),
    tertiaryContainer = Color(0xFF332310),
    onTertiaryContainer = Color(0xFFFFDFB3),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF3B1518),
    onErrorContainer = Color(0xFFFECACA),
    background = Color(0xFF070A10),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF070A10),
    onSurface = Color(0xFFF8FAFC),
    // Jak w jasnym: o odcień inny niż karty (#111622), inaczej tytuły w kartach były szare.
    surfaceVariant = Color(0xFF151B29),
    onSurfaceVariant = Color(0xFF94A3B8),
    surfaceContainerLowest = Color(0xFF070A10),
    surfaceContainerLow = Color(0xFF111622),
    surfaceContainer = Color(0xFF0C1019),
    surfaceContainerHigh = Color(0xFF111622),
    surfaceContainerHighest = Color(0xFF111622),
    outline = Color(0xFF334155),
    outlineVariant = Color(0xFF1E2738)
)
