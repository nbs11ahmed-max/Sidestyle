package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val SideStyleDarkColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = ArenaMidnight,
    primaryContainer = ArenaSurfaceVariant,
    onPrimaryContainer = NeonCyan,
    secondary = HyperMagenta,
    onSecondary = ArenaMidnight,
    secondaryContainer = ArenaSurfaceVariant,
    onSecondaryContainer = HyperMagenta,
    tertiary = GoldAmber,
    onTertiary = ArenaMidnight,
    background = ArenaMidnight,
    onBackground = TextPrimary,
    surface = ArenaSurface,
    onSurface = TextPrimary,
    surfaceVariant = ArenaSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    outline = ArenaCardBorder,
    error = ErrorCoral,
    onError = ArenaMidnight
)

@Composable
fun SideStyleTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SideStyleDarkColorScheme,
        typography = SideStyleTypography,
        content = content
    )
}
