package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val CelenaDarkColorScheme = darkColorScheme(
    primary = CelenaGold,
    onPrimary = Color.Black,
    primaryContainer = CelenaGoldAmber,
    onPrimaryContainer = Color.White,
    secondary = CelenaGoldAmber,
    onSecondary = Color.White,
    secondaryContainer = ObsidianSurfaceHigh,
    onSecondaryContainer = TextPrimary,
    tertiary = CelenaGoldLight,
    onTertiary = Color.Black,
    background = ObsidianBlack,
    onBackground = TextPrimary,
    surface = ObsidianDrawer,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = ObsidianDrawer,
    surfaceContainer = ObsidianSurface,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = ObsidianSurfaceHighlight,
    outline = HairlineBorder,
    outlineVariant = SubtleBorder,
    error = DangerRed,
    onError = Color.White,
    errorContainer = DangerRedBg,
    onErrorContainer = DangerRedSoft
)

val CelenaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CelenaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CelenaDarkColorScheme,
        typography = CelenaTypography,
        shapes = CelenaShapes,
        content = content
    )
}
