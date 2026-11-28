package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val VectorStrikeDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = VoidObsidian,
    primaryContainer = CyanMuted,
    onPrimaryContainer = ElectricCyan,
    secondary = EmberCoral,
    onSecondary = VoidObsidian,
    secondaryContainer = EmberMuted,
    onSecondaryContainer = EmberCoral,
    tertiary = SolarAmber,
    onTertiary = VoidObsidian,
    background = VoidObsidian,
    onBackground = TextPrimary,
    surface = TacticalNavy,
    onSurface = TextPrimary,
    surfaceVariant = SlateArmor,
    onSurfaceVariant = TextSecondary,
    outline = SlateBorder,
    error = CrimsonAlert,
    onError = TextPrimary
)

private val VectorStrikeShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun VectorStrikeTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = VectorStrikeDarkColorScheme,
        typography = VectorStrikeTypography,
        shapes = VectorStrikeShapes,
        content = content
    )
}
