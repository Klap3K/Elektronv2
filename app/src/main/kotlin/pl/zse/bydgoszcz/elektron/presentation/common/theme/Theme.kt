package pl.zse.bydgoszcz.elektron.presentation.common.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import pl.zse.bydgoszcz.elektron.domain.model.AccentColor
import pl.zse.bydgoszcz.elektron.domain.model.AccentSetting
import pl.zse.bydgoszcz.elektron.domain.repository.OledSurfaceMode

/**
 * Motyw Swiss Signal OLED v2 — czysta czerń OLED lub Grafit,
 * zaokrąglenia 20–24 dp dla kart głównych, 16 dp dla kafelków Bento,
 * z opcjonalną personalizacją koloru akcentu oraz Material You (tapeta).
 */
val ElektronShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun ElektronTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    surfaceMode: OledSurfaceMode = OledSurfaceMode.OLED,
    dynamicColor: Boolean = false,
    accent: AccentSetting = AccentSetting(),
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val baseSwiss = when {
        !darkTheme -> LightSwissColors
        surfaceMode == OledSurfaceMode.GRAPHITE -> GraphiteSwissColors
        else -> OledSwissColors
    }
    val useDynamic = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val customTones: AccentTones? = when {
        useDynamic -> {
            val dyn = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            AccentTones(dyn.primary, dyn.onPrimary, dyn.primaryContainer, dyn.onPrimaryContainer)
        }
        accent.color != AccentColor.SWISS -> {
            if (darkTheme) Accents.dark(accent) else Accents.light(accent)
        }
        else -> null
    }
    val swiss = remember(baseSwiss, customTones) {
        if (customTones != null) customSwissColors(baseSwiss, customTones) else baseSwiss
    }
    val scheme = when {
        useDynamic -> if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> remember(surfaceMode, customTones) {
            val base = oledDarkColorScheme(graphite = surfaceMode == OledSurfaceMode.GRAPHITE)
            if (customTones != null) Accents.apply(base, customTones) else base
        }
        else -> remember(customTones) {
            if (customTones != null) Accents.apply(LightColors, customTones) else LightColors
        }
    }
    CompositionLocalProvider(LocalSwissColors provides swiss) {
        MaterialTheme(
            colorScheme = scheme,
            typography = ElektronTypography,
            shapes = ElektronShapes,
            content = content
        )
    }
}
