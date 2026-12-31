package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val ColorElevatedHighest = Color(0xFF242E40)

private val TurboDarkColorScheme = darkColorScheme(
    primary = TurboOrange,
    onPrimary = VoidBlack,
    primaryContainer = TurboOrangeContainer,
    onPrimaryContainer = TurboOrangeOnContainer,
    secondary = CryoCyan,
    onSecondary = VoidBlack,
    secondaryContainer = CryoCyanContainer,
    onSecondaryContainer = TextPrimary,
    tertiary = VoltLime,
    onTertiary = VoidBlack,
    tertiaryContainer = VoltLimeContainer,
    onTertiaryContainer = TextPrimary,
    error = RecCrimson,
    onError = TextPrimary,
    errorContainer = RecCrimsonContainer,
    onErrorContainer = TextPrimary,
    background = VoidBlack,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = CarbonCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = VoidBlack,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = CarbonCard,
    surfaceContainerHigh = CarbonElevated,
    surfaceContainerHighest = ColorElevatedHighest,
    outline = CarbonOutline,
    outlineVariant = CarbonOutlineSubtle,
)

private val TurboShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun TurboRecTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = TurboDarkColorScheme,
        typography = TurboTypography,
        shapes = TurboShapes,
        content = content,
    )
}
