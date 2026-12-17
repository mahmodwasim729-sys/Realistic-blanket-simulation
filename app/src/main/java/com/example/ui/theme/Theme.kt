package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val BlanketStudioColorScheme = darkColorScheme(
    primary = WarmTerracotta,
    onPrimary = StudioObsidian,
    primaryContainer = StudioSurfaceElevated,
    onPrimaryContainer = WarmLinen,
    secondary = ChampagneGold,
    onSecondary = StudioObsidian,
    tertiary = DeepEmerald,
    background = StudioObsidian,
    onBackground = WarmLinen,
    surface = StudioSurface,
    onSurface = WarmLinen,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = MutedLinen,
    outline = StudioBorder,
)

@Composable
fun BlanketSimulatorTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = BlanketStudioColorScheme,
        typography = BlanketTypography,
        content = content,
    )
}
