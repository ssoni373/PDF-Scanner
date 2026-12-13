package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = OpticalCobalt,
    onPrimary = Color.White,
    primaryContainer = OpticalCobaltContainer,
    onPrimaryContainer = OnOpticalCobaltContainer,
    secondary = LaserEmerald,
    onSecondary = Color.White,
    secondaryContainer = LaserEmeraldContainer,
    onSecondaryContainer = OnLaserEmeraldContainer,
    tertiary = ReceiptAmber,
    onTertiary = Color.White,
    tertiaryContainer = ReceiptAmberContainer,
    onTertiaryContainer = OnReceiptAmberContainer,
    background = StudioPaperBg,
    onBackground = StudioInk,
    surface = StudioSurface,
    onSurface = StudioInk,
    surfaceVariant = StudioSurfaceVariant,
    onSurfaceVariant = StudioSlateMuted,
    outline = StudioOutline,
    outlineVariant = StudioOutlineSubtle,
    error = ErrorRed,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = CobaltDarkPrimary,
    onPrimary = CobaltDarkOnPrimary,
    primaryContainer = CobaltDarkContainer,
    onPrimaryContainer = CobaltDarkOnContainer,
    secondary = EmeraldDarkSecondary,
    onSecondary = EmeraldDarkOnSecondary,
    secondaryContainer = EmeraldDarkContainer,
    onSecondaryContainer = EmeraldDarkOnContainer,
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF451A03),
    tertiaryContainer = Color(0xFF78350F),
    onTertiaryContainer = Color(0xFFFEF3C7),
    background = ObsidianBg,
    onBackground = ObsidianOnSurface,
    surface = ObsidianSurface,
    onSurface = ObsidianOnSurface,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = ObsidianMuted,
    outline = ObsidianOutline,
    outlineVariant = Color(0xFF1F2937),
    error = ErrorRedDark,
    onError = Color(0xFF450A0A)
)

private val ScanCraftShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ScanCraftTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ScanCraftTypography,
        shapes = ScanCraftShapes,
        content = content
    )
}
