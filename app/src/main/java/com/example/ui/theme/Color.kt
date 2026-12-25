package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// ─────────────────────────────────────────────────────────────
// 1.  Neutral surface tokens (3 modes)
// ─────────────────────────────────────────────────────────────

// Light
val TsLightBackground          = Color(0xFFF5F7F7)
val TsLightSurface             = Color(0xFFFFFFFF)
val TsLightSurfaceElevated     = Color(0xFFECF0F0)
val TsLightSurfaceHigh         = Color(0xFFE1E7E7)
val TsLightOnBackground        = Color(0xFF121818)
val TsLightOnSurfaceVariant    = Color(0xFF4A5656)
val TsLightOutline             = Color(0xFFB8C4C4)
val TsLightOutlineVariant      = Color(0xFFDCE3E3)

// Dark (default)
val TsDarkBackground           = Color(0xFF0E1213)
val TsDarkSurface              = Color(0xFF151B1C)
val TsDarkSurfaceElevated      = Color(0xFF1C2426)
val TsDarkSurfaceHigh          = Color(0xFF242E30)
val TsDarkOnBackground         = Color(0xFFEDF2F2)
val TsDarkOnSurfaceVariant     = Color(0xFF9BA8A8)
val TsDarkOutline              = Color(0xFF344042)
val TsDarkOutlineVariant       = Color(0xFF222B2D)

// AMOLED
val TsAmoledBackground         = Color(0xFF000000)
val TsAmoledSurface            = Color(0xFF0B0E0F)
val TsAmoledSurfaceElevated    = Color(0xFF121618)
val TsAmoledSurfaceHigh        = Color(0xFF1A2022)
val TsAmoledOnBackground       = Color(0xFFEDF2F2)
val TsAmoledOnSurfaceVariant   = Color(0xFF9BA8A8)
val TsAmoledOutline            = Color(0xFF2A3336)
val TsAmoledOutlineVariant     = Color(0xFF1B2123)

// ─────────────────────────────────────────────────────────────
// 2.  Semantic status tokens
// ─────────────────────────────────────────────────────────────

// Light
val TsLightSuccess             = Color(0xFF146B48)
val TsLightOnSuccess           = Color(0xFFFFFFFF)
val TsLightSuccessContainer    = Color(0xFFCCF0DF)
val TsLightOnSuccessContainer  = Color(0xFF063320)
val TsLightWarning             = Color(0xFF8A5000)
val TsLightOnWarning           = Color(0xFFFFFFFF)
val TsLightWarningContainer    = Color(0xFFFDE7C0)
val TsLightOnWarningContainer  = Color(0xFF3B2200)
val TsLightError               = Color(0xFFB3261E)
val TsLightOnError             = Color(0xFFFFFFFF)
val TsLightErrorContainer      = Color(0xFFF9DEDC)
val TsLightOnErrorContainer    = Color(0xFF410E0B)

// Dark / AMOLED (shared semantic tokens)
val TsDarkSuccess              = Color(0xFF6EE0A8)
val TsDarkOnSuccess            = Color(0xFF052618)
val TsDarkSuccessContainer     = Color(0xFF123827)
val TsDarkOnSuccessContainer   = Color(0xFFCCF0DF)
val TsDarkWarning              = Color(0xFFF2BE5C)
val TsDarkOnWarning            = Color(0xFF2C1A00)
val TsDarkWarningContainer     = Color(0xFF3D2908)
val TsDarkOnWarningContainer   = Color(0xFFFDE7C0)
val TsDarkError                = Color(0xFFF28B82)
val TsDarkOnError              = Color(0xFF3C0806)
val TsDarkErrorContainer       = Color(0xFF4F1B18)
val TsDarkOnErrorContainer     = Color(0xFFF9DEDC)

// ─────────────────────────────────────────────────────────────
// 3.  Accent presets  (primary / onPrimary / container / onContainer)
//     Light values followed by Dark (used for both DARK and AMOLED modes)
// ─────────────────────────────────────────────────────────────

// Sea Glass (default)
val SeaGlassLightPrimary           = Color(0xFF1F6F66)
val SeaGlassLightOnPrimary         = Color(0xFFFFFFFF)
val SeaGlassLightContainer         = Color(0xFFCFEAE5)
val SeaGlassLightOnContainer       = Color(0xFF0B322E)
val SeaGlassDarkPrimary            = Color(0xFF82C1B4)
val SeaGlassDarkOnPrimary          = Color(0xFF082420)
val SeaGlassDarkContainer          = Color(0xFF183935)
val SeaGlassDarkOnContainer        = Color(0xFFBEE5DD)

// Ocean Blue
val OceanBlueLightPrimary          = Color(0xFF1D5E9E)
val OceanBlueLightOnPrimary        = Color(0xFFFFFFFF)
val OceanBlueLightContainer        = Color(0xFFD4E6FA)
val OceanBlueLightOnContainer      = Color(0xFF0C294A)
val OceanBlueDarkPrimary           = Color(0xFF7FB8F5)
val OceanBlueDarkOnPrimary         = Color(0xFF08213D)
val OceanBlueDarkContainer         = Color(0xFF17314F)
val OceanBlueDarkOnContainer       = Color(0xFFCBE2FB)

// Forest
val ForestLightPrimary             = Color(0xFF2A6B3F)
val ForestLightOnPrimary           = Color(0xFFFFFFFF)
val ForestLightContainer           = Color(0xFFD2ECD8)
val ForestLightOnContainer         = Color(0xFF0E3019)
val ForestDarkPrimary              = Color(0xFF7EC995)
val ForestDarkOnPrimary            = Color(0xFF092512)
val ForestDarkContainer            = Color(0xFF173620)
val ForestDarkOnContainer          = Color(0xFFC1E7CC)

// Sunset
val SunsetLightPrimary             = Color(0xFFB44C1E)
val SunsetLightOnPrimary           = Color(0xFFFFFFFF)
val SunsetLightContainer           = Color(0xFFFADBD0)
val SunsetLightOnContainer         = Color(0xFF4A1B08)
val SunsetDarkPrimary              = Color(0xFFF59E78)
val SunsetDarkOnPrimary            = Color(0xFF351305)
val SunsetDarkContainer            = Color(0xFF432216)
val SunsetDarkOnContainer          = Color(0xFFFBD0BE)

// Sakura
val SakuraLightPrimary             = Color(0xFFA33E68)
val SakuraLightOnPrimary           = Color(0xFFFFFFFF)
val SakuraLightContainer           = Color(0xFFF8D8E6)
val SakuraLightOnContainer         = Color(0xFF451229)
val SakuraDarkPrimary              = Color(0xFFF097BC)
val SakuraDarkOnPrimary            = Color(0xFF360D20)
val SakuraDarkContainer            = Color(0xFF421D2E)
val SakuraDarkOnContainer          = Color(0xFFF8CFE0)

// Lavender
val LavenderLightPrimary           = Color(0xFF6246A6)
val LavenderLightOnPrimary         = Color(0xFFFFFFFF)
val LavenderLightContainer         = Color(0xFFE5DDFB)
val LavenderLightOnContainer       = Color(0xFF261452)
val LavenderDarkPrimary            = Color(0xFFB7A2F5)
val LavenderDarkOnPrimary          = Color(0xFF201148)
val LavenderDarkContainer          = Color(0xFF2B2147)
val LavenderDarkOnContainer        = Color(0xFFDDD2FB)

// Amber
val AmberLightPrimary              = Color(0xFF8C5A00)
val AmberLightOnPrimary            = Color(0xFFFFFFFF)
val AmberLightContainer            = Color(0xFFFBE4B4)
val AmberLightOnContainer          = Color(0xFF382200)
val AmberDarkPrimary               = Color(0xFFF2BE5C)
val AmberDarkOnPrimary             = Color(0xFF2C1A00)
val AmberDarkContainer             = Color(0xFF3D2B0D)
val AmberDarkOnContainer           = Color(0xFFFBE0A8)

// Mint
val MintLightPrimary               = Color(0xFF187059)
val MintLightOnPrimary             = Color(0xFFFFFFFF)
val MintLightContainer             = Color(0xFFCBECE2)
val MintLightOnContainer           = Color(0xFF073026)
val MintDarkPrimary                = Color(0xFF73D4B8)
val MintDarkOnPrimary              = Color(0xFF06261D)
val MintDarkContainer              = Color(0xFF14382E)
val MintDarkOnContainer            = Color(0xFFBDECE0)

// Arctic
val ArcticLightPrimary             = Color(0xFF1A687E)
val ArcticLightOnPrimary           = Color(0xFFFFFFFF)
val ArcticLightContainer           = Color(0xFFCEEAF1)
val ArcticLightOnContainer         = Color(0xFF092C36)
val ArcticDarkPrimary              = Color(0xFF7FD0E6)
val ArcticDarkOnPrimary            = Color(0xFF07242D)
val ArcticDarkContainer            = Color(0xFF15343D)
val ArcticDarkOnContainer          = Color(0xFFC3E8F2)

// Citrus
val CitrusLightPrimary             = Color(0xFF536A0A)
val CitrusLightOnPrimary           = Color(0xFFFFFFFF)
val CitrusLightContainer           = Color(0xFFE1ECB8)
val CitrusLightOnContainer         = Color(0xFF212D00)
val CitrusDarkPrimary              = Color(0xFFB9D466)
val CitrusDarkOnPrimary            = Color(0xFF1A2400)
val CitrusDarkContainer            = Color(0xFF293511)
val CitrusDarkOnContainer          = Color(0xFFDCEDAD)

// Monochrome
val MonochromeLightPrimary         = Color(0xFF3F454C)
val MonochromeLightOnPrimary       = Color(0xFFFFFFFF)
val MonochromeLightContainer       = Color(0xFFE2E6EA)
val MonochromeLightOnContainer     = Color(0xFF181B1F)
val MonochromeDarkPrimary          = Color(0xFFC7CFD6)
val MonochromeDarkOnPrimary        = Color(0xFF14171A)
val MonochromeDarkContainer        = Color(0xFF2A2F35)
val MonochromeDarkOnContainer      = Color(0xFFE6EAEE)

// Coral Reef
val CoralReefLightPrimary          = Color(0xFFB53D43)
val CoralReefLightOnPrimary        = Color(0xFFFFFFFF)
val CoralReefLightContainer        = Color(0xFFFAD7D9)
val CoralReefLightOnContainer      = Color(0xFF4A1215)
val CoralReefDarkPrimary           = Color(0xFFF59398)
val CoralReefDarkOnPrimary         = Color(0xFF380D10)
val CoralReefDarkContainer         = Color(0xFF441D20)
val CoralReefDarkOnContainer       = Color(0xFFFBCFD1)

// Aurora
val AuroraLightPrimary             = Color(0xFF0E6B7A)
val AuroraLightOnPrimary           = Color(0xFFFFFFFF)
val AuroraLightContainer           = Color(0xFFCBEBF0)
val AuroraLightOnContainer         = Color(0xFF052C33)
val AuroraDarkPrimary              = Color(0xFF68D3E0)
val AuroraDarkOnPrimary            = Color(0xFF042329)
val AuroraDarkContainer            = Color(0xFF13353B)
val AuroraDarkOnContainer          = Color(0xFFBEEBF2)

// ─────────────────────────────────────────────────────────────
// 4.  Legacy / compatibility aliases kept so existing
//     Composables that import them still compile.
// ─────────────────────────────────────────────────────────────

// Old Purple-based Obsidian palette → mapped to new Dark Sea-Glass tokens
@Deprecated("Use TsLightBackground", ReplaceWith("TsLightBackground"))
val LightBackground          = TsLightBackground
@Deprecated("Use TsLightSurface", ReplaceWith("TsLightSurface"))
val LightSurface             = TsLightSurface
@Deprecated("Use TsLightSurfaceElevated", ReplaceWith("TsLightSurfaceElevated"))
val LightSurfaceElevated     = TsLightSurfaceElevated
@Deprecated("Use TsLightSurfaceHigh", ReplaceWith("TsLightSurfaceHigh"))
val LightSurfaceVariant      = TsLightSurfaceHigh
val LightInkPrimary          = TsLightOnBackground
val LightInkSecondary        = TsLightOnSurfaceVariant
val LightOutline             = TsLightOutline
val BrandPurpleLightPrimary  = SeaGlassLightPrimary    // was 0xFF8B24B0
val BrandPurpleLightContainer = SeaGlassLightContainer
val BrandPurpleOnLightContainer = SeaGlassLightOnContainer

val ObsidianBackground       = TsDarkBackground        // was 0xFF120B1C
val ObsidianSurface          = TsDarkSurface           // was 0xFF1B1228
val ObsidianSurfaceElevated  = TsDarkSurfaceElevated   // was 0xFF241836
val ObsidianSurfaceHigh      = TsDarkSurfaceHigh       // was 0xFF2E1F45
val ObsidianOutline          = TsDarkOutline           // was 0xFF3E2B5C
val BrandPurpleDarkPrimary   = SeaGlassDarkPrimary     // was 0xFFC084FC
val BrandPurpleDarkAccent    = SeaGlassDarkPrimary     // was 0xFFA855F7
val BrandPurpleDarkContainer = SeaGlassDarkContainer   // was 0xFF3B1A5C
val BrandPurpleOnDarkContainer = SeaGlassDarkOnContainer // was 0xFFF3E8FF

// Old cyan aliases
val CyanPrimary              = SeaGlassDarkPrimary
val CyanBlueAccent           = SeaGlassDarkPrimary
val CyanPrimaryDark          = SeaGlassLightPrimary
val CyanContainer            = SeaGlassDarkContainer
val CyanOnContainer          = SeaGlassDarkOnContainer

// Status & misc (kept as-is; some are still referenced in Composables)
val ShieldEmerald            = TsDarkSuccess
val ShieldEmeraldContainer   = TsDarkSuccessContainer
val WarningAmber             = TsDarkWarning
val WarningAmberContainer    = TsDarkWarningContainer
val SeriesYellowBorder       = Color(0xFFFACC15)       // kept: chapter border
val EnhancerPurple           = LavenderDarkPrimary
val EnhancerPurpleLight      = LavenderDarkOnContainer
val EnhancerPurpleContainer  = LavenderDarkContainer
val EnhancerVerificationBlue = ArcticDarkPrimary
val DangerRed                = TsDarkError
val DangerRedContainer       = TsDarkErrorContainer
val InkLightPrimary          = TsDarkOnBackground
val InkLightSecondary        = TsDarkOnSurfaceVariant

// Rainbow brush removed – design forbids decorative gradients on surfaces.
// Keeping the name so existing imports compile; brush is now a solid teal Seek-line color.
val TrueSeekrRainbowColors   = listOf(SeaGlassDarkPrimary, SeaGlassDarkPrimary)
// Provide a plain-teal brush so any remaining reference compiles without crashing.
val TrueSeekrRainbowBrush    = androidx.compose.ui.graphics.Brush.horizontalGradient(
    colors = listOf(SeaGlassDarkPrimary, ArcticDarkPrimary),
)
val TrueSeekrOrbitBrush      = TrueSeekrRainbowBrush
