package com.example.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Three background/surface modes that the user can choose independently of the accent preset.
 */
enum class ThemeMode(val id: String) {
    LIGHT("light"),
    DARK("dark"),
    AMOLED("amoled"),
    ;

    companion object {
        val DEFAULT = DARK

        fun fromId(id: String?): ThemeMode =
            entries.firstOrNull { it.id == id } ?: DEFAULT

        /**
         * Migrate from the old Boolean darkThemeEnabled field:
         * true → DARK, false → LIGHT.
         * Called only when theme_mode has not yet been written.
         */
        fun fromLegacyBool(dark: Boolean): ThemeMode = if (dark) DARK else LIGHT
    }
}

/**
 * One of the 13 accent colour presets.
 */
enum class ThemeAccentPreset(val id: String) {
    SEA_GLASS("sea_glass"),
    OCEAN_BLUE("ocean_blue"),
    FOREST("forest"),
    SUNSET("sunset"),
    SAKURA("sakura"),
    LAVENDER("lavender"),
    AMBER("amber"),
    MINT("mint"),
    ARCTIC("arctic"),
    CITRUS("citrus"),
    MONOCHROME("monochrome"),
    CORAL_REEF("coral_reef"),
    AURORA("aurora"),
    ;

    companion object {
        val DEFAULT = SEA_GLASS

        fun fromId(id: String?): ThemeAccentPreset =
            entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

/**
 * Resolved accent colours for one (preset × mode) combination.
 */
data class ResolvedAccentColors(
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
)

/** Returns the accent colours for the given preset and mode (DARK is shared with AMOLED). */
fun ThemeAccentPreset.resolveColors(mode: ThemeMode): ResolvedAccentColors {
    val light = mode == ThemeMode.LIGHT
    return when (this) {
        ThemeAccentPreset.SEA_GLASS -> ResolvedAccentColors(
            primary           = if (light) SeaGlassLightPrimary      else SeaGlassDarkPrimary,
            onPrimary         = if (light) SeaGlassLightOnPrimary     else SeaGlassDarkOnPrimary,
            primaryContainer  = if (light) SeaGlassLightContainer     else SeaGlassDarkContainer,
            onPrimaryContainer = if (light) SeaGlassLightOnContainer  else SeaGlassDarkOnContainer,
        )
        ThemeAccentPreset.OCEAN_BLUE -> ResolvedAccentColors(
            primary           = if (light) OceanBlueLightPrimary      else OceanBlueDarkPrimary,
            onPrimary         = if (light) OceanBlueLightOnPrimary     else OceanBlueDarkOnPrimary,
            primaryContainer  = if (light) OceanBlueLightContainer     else OceanBlueDarkContainer,
            onPrimaryContainer = if (light) OceanBlueLightOnContainer  else OceanBlueDarkOnContainer,
        )
        ThemeAccentPreset.FOREST -> ResolvedAccentColors(
            primary           = if (light) ForestLightPrimary         else ForestDarkPrimary,
            onPrimary         = if (light) ForestLightOnPrimary        else ForestDarkOnPrimary,
            primaryContainer  = if (light) ForestLightContainer        else ForestDarkContainer,
            onPrimaryContainer = if (light) ForestLightOnContainer     else ForestDarkOnContainer,
        )
        ThemeAccentPreset.SUNSET -> ResolvedAccentColors(
            primary           = if (light) SunsetLightPrimary         else SunsetDarkPrimary,
            onPrimary         = if (light) SunsetLightOnPrimary        else SunsetDarkOnPrimary,
            primaryContainer  = if (light) SunsetLightContainer        else SunsetDarkContainer,
            onPrimaryContainer = if (light) SunsetLightOnContainer     else SunsetDarkOnContainer,
        )
        ThemeAccentPreset.SAKURA -> ResolvedAccentColors(
            primary           = if (light) SakuraLightPrimary         else SakuraDarkPrimary,
            onPrimary         = if (light) SakuraLightOnPrimary        else SakuraDarkOnPrimary,
            primaryContainer  = if (light) SakuraLightContainer        else SakuraDarkContainer,
            onPrimaryContainer = if (light) SakuraLightOnContainer     else SakuraDarkOnContainer,
        )
        ThemeAccentPreset.LAVENDER -> ResolvedAccentColors(
            primary           = if (light) LavenderLightPrimary       else LavenderDarkPrimary,
            onPrimary         = if (light) LavenderLightOnPrimary      else LavenderDarkOnPrimary,
            primaryContainer  = if (light) LavenderLightContainer      else LavenderDarkContainer,
            onPrimaryContainer = if (light) LavenderLightOnContainer   else LavenderDarkOnContainer,
        )
        ThemeAccentPreset.AMBER -> ResolvedAccentColors(
            primary           = if (light) AmberLightPrimary          else AmberDarkPrimary,
            onPrimary         = if (light) AmberLightOnPrimary         else AmberDarkOnPrimary,
            primaryContainer  = if (light) AmberLightContainer         else AmberDarkContainer,
            onPrimaryContainer = if (light) AmberLightOnContainer      else AmberDarkOnContainer,
        )
        ThemeAccentPreset.MINT -> ResolvedAccentColors(
            primary           = if (light) MintLightPrimary           else MintDarkPrimary,
            onPrimary         = if (light) MintLightOnPrimary          else MintDarkOnPrimary,
            primaryContainer  = if (light) MintLightContainer          else MintDarkContainer,
            onPrimaryContainer = if (light) MintLightOnContainer       else MintDarkOnContainer,
        )
        ThemeAccentPreset.ARCTIC -> ResolvedAccentColors(
            primary           = if (light) ArcticLightPrimary         else ArcticDarkPrimary,
            onPrimary         = if (light) ArcticLightOnPrimary        else ArcticDarkOnPrimary,
            primaryContainer  = if (light) ArcticLightContainer        else ArcticDarkContainer,
            onPrimaryContainer = if (light) ArcticLightOnContainer     else ArcticDarkOnContainer,
        )
        ThemeAccentPreset.CITRUS -> ResolvedAccentColors(
            primary           = if (light) CitrusLightPrimary         else CitrusDarkPrimary,
            onPrimary         = if (light) CitrusLightOnPrimary        else CitrusDarkOnPrimary,
            primaryContainer  = if (light) CitrusLightContainer        else CitrusDarkContainer,
            onPrimaryContainer = if (light) CitrusLightOnContainer     else CitrusDarkOnContainer,
        )
        ThemeAccentPreset.MONOCHROME -> ResolvedAccentColors(
            primary           = if (light) MonochromeLightPrimary     else MonochromeDarkPrimary,
            onPrimary         = if (light) MonochromeLightOnPrimary    else MonochromeDarkOnPrimary,
            primaryContainer  = if (light) MonochromeLightContainer    else MonochromeDarkContainer,
            onPrimaryContainer = if (light) MonochromeLightOnContainer else MonochromeDarkOnContainer,
        )
        ThemeAccentPreset.CORAL_REEF -> ResolvedAccentColors(
            primary           = if (light) CoralReefLightPrimary      else CoralReefDarkPrimary,
            onPrimary         = if (light) CoralReefLightOnPrimary     else CoralReefDarkOnPrimary,
            primaryContainer  = if (light) CoralReefLightContainer     else CoralReefDarkContainer,
            onPrimaryContainer = if (light) CoralReefLightOnContainer  else CoralReefDarkOnContainer,
        )
        ThemeAccentPreset.AURORA -> ResolvedAccentColors(
            primary           = if (light) AuroraLightPrimary         else AuroraDarkPrimary,
            onPrimary         = if (light) AuroraLightOnPrimary        else AuroraDarkOnPrimary,
            primaryContainer  = if (light) AuroraLightContainer        else AuroraDarkContainer,
            onPrimaryContainer = if (light) AuroraLightOnContainer     else AuroraDarkOnContainer,
        )
    }
}
