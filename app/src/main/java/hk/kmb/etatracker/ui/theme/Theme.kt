package hk.kmb.etatracker.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = KmbRed,
    onPrimary = Color.White,
    primaryContainer = KmbRedLight,
    onPrimaryContainer = KmbRedDark,
    secondary = CtbBlue,
    onSecondary = Color.White,
    secondaryContainer = CtbBlueSoft,
    onSecondaryContainer = CtbBlue,
    tertiary = BusYellow,
    background = LightBg,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceMuted,
    outline = LightOutline
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFEF5350),
    onPrimary = Color(0xFF2B0000),
    primaryContainer = KmbRedDarkSurface,
    onPrimaryContainer = Color(0xFFFFD6D6),
    secondary = CtbBlueDark,
    onSecondary = Color(0xFF00213D),
    secondaryContainer = Color(0xFF10324E),
    onSecondaryContainer = Color(0xFFBFE1FF),
    tertiary = BusYellow,
    background = DarkBg,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceMuted,
    outline = DarkOutline
)

@Composable
fun KmbEtaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        content = content
    )
}
