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
import pl.zse.bydgoszcz.elektron.domain.model.AccentSetting
import pl.zse.bydgoszcz.elektron.domain.repository.OledSurfaceMode

/**
 * Motyw Swiss Signal OLED v2 — czysta czerń OLED lub Grafit,
 * zaokrąglenia 20–24 dp dla kart głównych, 16 dp dla kafelków Bento.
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
    val swiss = when {
        !darkTheme -> LightSwissColors
        surfaceMode == OledSurfaceMode.GRAPHITE -> GraphiteSwissColors
        else -> OledSwissColors
    }
    val scheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> remember(surfaceMode, accent) {
            val base = oledDarkColorScheme(graphite = surfaceMode == OledSurfaceMode.GRAPHITE)
            Accents.apply(base, Accents.dark(accent))
        }
        else -> remember(accent) { Accents.apply(LightColors, Accents.light(accent)) }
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
