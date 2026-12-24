package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val TrueSeekrDarkColorScheme = darkColorScheme(
    primary = BrandPurpleDarkPrimary,
    onPrimary = Color(0xFF22073B),
    primaryContainer = BrandPurpleDarkContainer,
    onPrimaryContainer = BrandPurpleOnDarkContainer,
    secondary = ShieldEmerald,
    onSecondary = Color(0xFF042117),
    secondaryContainer = ShieldEmeraldContainer,
    onSecondaryContainer = Color(0xFFA7F3D0),
    tertiary = WarningAmber,
    onTertiary = Color(0xFF2B1902),
    tertiaryContainer = WarningAmberContainer,
    onTertiaryContainer = Color(0xFFFDE68A),
    background = ObsidianBackground,
    onBackground = InkLightPrimary,
    surface = ObsidianSurface,
    onSurface = InkLightPrimary,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = InkLightSecondary,
    surfaceContainerLowest = Color(0xFF150D22),
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceElevated,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = Color(0xFF392754),
    outline = ObsidianOutline,
    outlineVariant = Color(0xFF2F2047),
    error = DangerRed,
    onError = Color(0xFF2B070B),
    errorContainer = DangerRedContainer,
    onErrorContainer = Color(0xFFFECACA),
)

private val TrueSeekrLightColorScheme = lightColorScheme(
    primary = BrandPurpleLightPrimary,
    onPrimary = Color.White,
    primaryContainer = BrandPurpleLightContainer,
    onPrimaryContainer = BrandPurpleOnLightContainer,
    secondary = Color(0xFF059669),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD1FAE5),
    onSecondaryContainer = Color(0xFF064E3B),
    tertiary = Color(0xFFD97706),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF78350F),
    background = LightBackground,
    onBackground = LightInkPrimary,
    surface = LightSurface,
    onSurface = LightInkPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightInkSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = LightSurface,
    surfaceContainer = Color(0xFFEEE6FC),
    surfaceContainerHigh = Color(0xFFE7DCFA),
    surfaceContainerHighest = Color(0xFFDED0F5),
    outline = LightOutline,
    outlineVariant = Color(0xFFE4D8F6),
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
)

@Composable
fun TrueSeekrBrowserTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) TrueSeekrDarkColorScheme else TrueSeekrLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content,
    )
}
