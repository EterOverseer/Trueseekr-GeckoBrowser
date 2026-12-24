package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Redesigned Light Palette — Soft Lavender / Purple
val LightBackground = Color(0xFFFBF8FF)
val LightSurface = Color(0xFFF4EEFE)
val LightSurfaceElevated = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFEDE4FC)
val LightInkPrimary = Color(0xFF24133B)
val LightInkSecondary = Color(0xFF66557F)
val LightOutline = Color(0xFFD9C8F2)
val BrandPurpleLightPrimary = Color(0xFF8B24B0)
val BrandPurpleLightContainer = Color(0xFFEEDBF8)
val BrandPurpleOnLightContainer = Color(0xFF470D5F)

// Redesigned Dark Palette — Deep Violet Obsidian
val ObsidianBackground = Color(0xFF120B1C)
val ObsidianSurface = Color(0xFF1B1228)
val ObsidianSurfaceElevated = Color(0xFF241836)
val ObsidianSurfaceHigh = Color(0xFF2E1F45)
val ObsidianOutline = Color(0xFF3E2B5C)
val BrandPurpleDarkPrimary = Color(0xFFC084FC)
val BrandPurpleDarkAccent = Color(0xFFA855F7)
val BrandPurpleDarkContainer = Color(0xFF3B1A5C)
val BrandPurpleOnDarkContainer = Color(0xFFF3E8FF)

// Compatibility aliases mapped to cohesive purple palette
val CyanPrimary = BrandPurpleDarkPrimary
val CyanBlueAccent = BrandPurpleDarkAccent
val CyanPrimaryDark = BrandPurpleLightPrimary
val CyanContainer = BrandPurpleDarkContainer
val CyanOnContainer = BrandPurpleOnDarkContainer

val ShieldEmerald = Color(0xFF10B981)
val ShieldEmeraldContainer = Color(0xFF0E3228)
val WarningAmber = Color(0xFFF59E0B)
val WarningAmberContainer = Color(0xFF38240A)
val SeriesYellowBorder = Color(0xFFFACC15)
val EnhancerPurple = Color(0xFFA855F7)
val EnhancerPurpleLight = Color(0xFFD8B4FE)
val EnhancerPurpleContainer = Color(0xFF2D1645)
val EnhancerVerificationBlue = Color(0xFF38BDF8)
val DangerRed = Color(0xFFF87171)
val DangerRedContainer = Color(0xFF3D141B)

val InkLightPrimary = Color(0xFFF5EEFF)
val InkLightSecondary = Color(0xFFB9A6D4)

// Subtle rainbow gradient accent (used sparingly on progress, hero orbit, and active accents)
val TrueSeekrRainbowColors = listOf(
    Color(0xFFEC4899), // pink
    Color(0xFFF97316), // orange
    Color(0xFFEAB308), // yellow
    Color(0xFF22C55E), // green
    Color(0xFF06B6D4), // cyan
    Color(0xFF8B24B0), // purple
)

val TrueSeekrRainbowBrush: Brush
    get() = Brush.horizontalGradient(colors = TrueSeekrRainbowColors)

val TrueSeekrOrbitBrush: Brush
    get() = Brush.sweepGradient(colors = TrueSeekrRainbowColors + TrueSeekrRainbowColors.first())
