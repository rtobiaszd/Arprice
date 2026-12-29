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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = BestValueEmerald,
    onPrimary = Color.White,
    primaryContainer = BestValueContainer,
    onPrimaryContainer = BestValueOnText,
    secondary = ScannerCyan,
    onSecondary = Color.White,
    secondaryContainer = ScannerCyanContainer,
    onSecondaryContainer = ScannerCyanOnText,
    tertiary = AverageAmber,
    onTertiary = Color.White,
    tertiaryContainer = AverageContainer,
    onTertiaryContainer = AverageOnText,
    error = TrapCrimson,
    onError = Color.White,
    errorContainer = TrapContainer,
    onErrorContainer = TrapOnText,
    background = LightCanvas,
    onBackground = InkPrimary,
    surface = LightSurface,
    onSurface = InkPrimary,
    surfaceVariant = LightSurfaceElevated,
    onSurfaceVariant = InkSecondary,
    outline = LightHairline,
    outlineVariant = LightHairline
)

private val DarkColorScheme = darkColorScheme(
    primary = BestValueEmerald,
    onPrimary = HudObsidian,
    primaryContainer = Color(0xFF092E1E),
    onPrimaryContainer = BestValueEmerald,
    secondary = ScannerCyan,
    onSecondary = HudObsidian,
    secondaryContainer = Color(0xFF0C2A3B),
    onSecondaryContainer = ScannerCyan,
    tertiary = AverageAmber,
    onTertiary = HudObsidian,
    tertiaryContainer = Color(0xFF332506),
    onTertiaryContainer = AverageAmber,
    error = TrapCrimson,
    onError = HudObsidian,
    errorContainer = Color(0xFF381216),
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

val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun PrecosAoVivoTheme(
    darkTheme: Boolean = false,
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
