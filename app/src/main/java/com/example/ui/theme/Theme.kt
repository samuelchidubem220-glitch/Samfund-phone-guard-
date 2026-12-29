package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val PhoneGuardDarkColorScheme = darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = TextOnEmerald,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = EmeraldBright,
    secondary = TealAccent,
    onSecondary = TextOnEmerald,
    secondaryContainer = NavyCardElevated,
    onSecondaryContainer = TextPrimary,
    tertiary = SkyInfo,
    onTertiary = NavyAbyss,
    tertiaryContainer = SkyContainer,
    onTertiaryContainer = SkyInfo,
    background = NavyDeep,
    onBackground = TextPrimary,
    surface = NavySurface,
    onSurface = TextPrimary,
    surfaceVariant = NavyCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = NavyAbyss,
    surfaceContainerLow = NavySurface,
    surfaceContainer = NavyCard,
    surfaceContainerHigh = NavyCardElevated,
    surfaceContainerHighest = NavyOutlineSubtle,
    outline = NavyOutline,
    outlineVariant = NavyOutlineSubtle,
    error = CoralAlert,
    onError = TextPrimary,
    errorContainer = CoralContainer,
    onErrorContainer = CoralAlert,
)

val PhoneGuardShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun PhoneGuardTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = PhoneGuardDarkColorScheme,
        typography = PhoneGuardTypography,
        shapes = PhoneGuardShapes,
        content = content,
    )
}
