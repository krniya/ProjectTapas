package app.tapas.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightScheme = lightColorScheme(
    primary = Indigo900,
    onPrimary = Sheet,
    primaryContainer = Indigo200,
    onPrimaryContainer = Ink,
    inversePrimary = NightIndigo300,
    secondary = Indigo700,
    onSecondary = Sheet,
    secondaryContainer = Indigo100,
    onSecondaryContainer = Ink,
    tertiary = Turmeric,
    onTertiary = Ink,
    tertiaryContainer = Color(0xFFF6DFA6),
    onTertiaryContainer = Ink,
    background = Ground,
    onBackground = Ink,
    surface = Ground,
    onSurface = Ink,
    surfaceVariant = Indigo100,
    onSurfaceVariant = Muted,
    surfaceTint = Indigo900,
    surfaceContainerLowest = Sheet,
    surfaceContainerLow = Sheet,
    surfaceContainer = Indigo50,
    surfaceContainerHigh = Indigo100,
    surfaceContainerHighest = Indigo200,
    surfaceBright = Sheet,
    surfaceDim = Indigo100,
    inverseSurface = Ink,
    inverseOnSurface = Ground,
    outline = Indigo500,
    outlineVariant = Hairline,
    error = Madder,
    onError = Sheet,
    errorContainer = Color(0xFFF7DAD7),
    onErrorContainer = Color(0xFF410E0B),
    scrim = Color.Black,
)

private val DarkScheme = darkColorScheme(
    primary = NightIndigo100,
    onPrimary = NightGround,
    primaryContainer = NightIndigo700,
    onPrimaryContainer = NightInk,
    inversePrimary = Indigo900,
    secondary = NightIndigo300,
    onSecondary = NightGround,
    secondaryContainer = NightContainerHigh,
    onSecondaryContainer = NightInk,
    tertiary = NightTurmeric,
    onTertiary = Color(0xFF1C1400),
    tertiaryContainer = Color(0xFF4A3708),
    onTertiaryContainer = Color(0xFFFBE3AE),
    background = NightGround,
    onBackground = NightInk,
    surface = NightGround,
    onSurface = NightInk,
    surfaceVariant = NightContainer,
    onSurfaceVariant = NightMuted,
    surfaceTint = NightIndigo100,
    surfaceContainerLowest = NightGround,
    surfaceContainerLow = NightSheet,
    surfaceContainer = NightSheet,
    surfaceContainerHigh = NightContainer,
    surfaceContainerHighest = NightContainerHigh,
    surfaceBright = NightContainerHigh,
    surfaceDim = NightGround,
    inverseSurface = NightInk,
    inverseOnSurface = NightGround,
    outline = NightOutline,
    outlineVariant = NightHairline,
    error = NightMadder,
    onError = Color(0xFF410E0B),
    errorContainer = Color(0xFF6B1E19),
    onErrorContainer = Color(0xFFF7DAD7),
    scrim = Color.Black,
)

val TapasShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

internal val LocalTapasColors = staticCompositionLocalOf { LightTapasColors }

/**
 * The Tapas theme. Dynamic (wallpaper) colour is deliberately not supported: the
 * palette is part of the app's identity and keeps heatmap levels predictable.
 */
@Composable
fun TapasTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val tapasColors = if (darkTheme) DarkTapasColors else LightTapasColors
    CompositionLocalProvider(LocalTapasColors provides tapasColors) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkScheme else LightScheme,
            typography = TapasTypography,
            shapes = TapasShapes,
            content = content,
        )
    }
}

object TapasTheme {
    /** Tapas-specific colours (heat ramp, beads, guru bead) on top of the Material scheme. */
    val colors: TapasColors
        @Composable @ReadOnlyComposable get() = LocalTapasColors.current
}
