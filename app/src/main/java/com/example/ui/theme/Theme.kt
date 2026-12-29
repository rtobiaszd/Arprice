package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = BestValueEmerald,
    onPrimary = HudObsidian,
    primaryContainer = BestValueContainer,
    onPrimaryContainer = BestValueEmerald,
    secondary = ScannerCyan,
    onSecondary = HudObsidian,
    secondaryContainer = ScannerCyanContainer,
    onSecondaryContainer = ScannerCyan,
    tertiary = AverageAmber,
    onTertiary = HudObsidian,
    tertiaryContainer = AverageContainer,
    onTertiaryContainer = AverageAmber,
    error = TrapCrimson,
    onError = HudObsidian,
    errorContainer = TrapContainer,
    onErrorContainer = TrapCrimson,
    background = HudObsidian,
    onBackground = DarkTextPrimary,
    surface = HudSlateSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = HudSlateElevated,
    onSurfaceVariant = DarkTextSecondary,
    outline = HudHairline,
    outlineVariant = HudHairline
)

private val LightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = BestValueContainer,
    onPrimaryContainer = BestValueEmerald,
    secondary = LightSecondary,
    onSecondary = LightOnPrimary,
    secondaryContainer = LightSurfaceVariant,
    onSecondaryContainer = LightSecondary,
    tertiary = AverageAmber,
    onTertiary = HudObsidian,
    error = TrapCrimson,
    onError = LightOnPrimary,
    background = LightCanvas,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    outline = HudHairline
)

val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun PrecosAoVivoTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
