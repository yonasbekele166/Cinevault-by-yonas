package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val CinemaDarkColorScheme = darkColorScheme(
    primary = CinemaCrimson,
    onPrimary = CinemaTextPrimary,
    primaryContainer = CinemaCrimsonContainer,
    onPrimaryContainer = CinemaTextPrimary,
    secondary = CinemaGold,
    onSecondary = CinemaObsidian,
    secondaryContainer = CinemaGoldContainer,
    onSecondaryContainer = CinemaGold,
    tertiary = CinemaEmerald,
    onTertiary = CinemaObsidian,
    tertiaryContainer = CinemaEmeraldContainer,
    onTertiaryContainer = CinemaEmerald,
    background = CinemaObsidian,
    onBackground = CinemaTextPrimary,
    surface = CinemaSurface,
    onSurface = CinemaTextPrimary,
    surfaceVariant = CinemaCard,
    onSurfaceVariant = CinemaTextSecondary,
    surfaceContainerHigh = CinemaCardElevated,
    outline = CinemaOutline,
    error = CinemaError,
    onError = CinemaObsidian
)

val CinemaShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CineVaultTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CinemaDarkColorScheme,
        typography = Typography,
        shapes = CinemaShapes,
        content = content
    )
}
