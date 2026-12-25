package com.example.ui.theme

import android.animation.ValueAnimator
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import com.example.ui.design.LocalReducedMotion
import com.example.ui.design.TsRadius

private val TrueSeekrShapes = Shapes(
    extraSmall = RoundedCornerShape(TsRadius.chip),
    small = RoundedCornerShape(TsRadius.chip),
    medium = RoundedCornerShape(TsRadius.card),
    large = RoundedCornerShape(TsRadius.sheet),
    extraLarge = RoundedCornerShape(TsRadius.sheet),
)

// ─────────────────────────────────────────────────────────────
// Internal helpers that build a full M3 colour scheme from a
// (ThemeMode, ThemeAccentPreset) pair.
// ─────────────────────────────────────────────────────────────

private fun buildDarkScheme(accent: ResolvedAccentColors, bg: Color, surf: Color, surfEl: Color, surfHigh: Color, outline: Color, outlineV: Color) =
    darkColorScheme(
        primary                 = accent.primary,
        onPrimary               = accent.onPrimary,
        primaryContainer        = accent.primaryContainer,
        onPrimaryContainer      = accent.onPrimaryContainer,
        secondary               = TsDarkSuccess,
        onSecondary             = TsDarkOnSuccess,
        secondaryContainer      = TsDarkSuccessContainer,
        onSecondaryContainer    = TsDarkOnSuccessContainer,
        tertiary                = TsDarkWarning,
        onTertiary              = TsDarkOnWarning,
        tertiaryContainer       = TsDarkWarningContainer,
        onTertiaryContainer     = TsDarkOnWarningContainer,
        background              = bg,
        onBackground            = TsDarkOnBackground,
        surface                 = surf,
        onSurface               = TsDarkOnBackground,
        surfaceVariant          = surfEl,
        onSurfaceVariant        = TsDarkOnSurfaceVariant,
        surfaceContainerLowest  = bg,
        surfaceContainerLow     = surf,
        surfaceContainer        = surfEl,
        surfaceContainerHigh    = surfHigh,
        surfaceContainerHighest = Color(0xFF2C373A),
        outline                 = outline,
        outlineVariant          = outlineV,
        error                   = TsDarkError,
        onError                 = TsDarkOnError,
        errorContainer          = TsDarkErrorContainer,
        onErrorContainer        = TsDarkOnErrorContainer,
    )

private fun buildLightScheme(accent: ResolvedAccentColors) =
    lightColorScheme(
        primary                 = accent.primary,
        onPrimary               = accent.onPrimary,
        primaryContainer        = accent.primaryContainer,
        onPrimaryContainer      = accent.onPrimaryContainer,
        secondary               = TsLightSuccess,
        onSecondary             = TsLightOnSuccess,
        secondaryContainer      = TsLightSuccessContainer,
        onSecondaryContainer    = TsLightOnSuccessContainer,
        tertiary                = TsLightWarning,
        onTertiary              = TsLightOnWarning,
        tertiaryContainer       = TsLightWarningContainer,
        onTertiaryContainer     = TsLightOnWarningContainer,
        background              = TsLightBackground,
        onBackground            = TsLightOnBackground,
        surface                 = TsLightSurface,
        onSurface               = TsLightOnBackground,
        surfaceVariant          = TsLightSurfaceElevated,
        onSurfaceVariant        = TsLightOnSurfaceVariant,
        surfaceContainerLowest  = TsLightSurface,
        surfaceContainerLow     = TsLightSurfaceElevated,
        surfaceContainer        = TsLightSurfaceHigh,
        surfaceContainerHigh    = Color(0xFFD6DEDE),
        surfaceContainerHighest = Color(0xFFCDD5D5),
        outline                 = TsLightOutline,
        outlineVariant          = TsLightOutlineVariant,
        error                   = TsLightError,
        onError                 = TsLightOnError,
        errorContainer          = TsLightErrorContainer,
        onErrorContainer        = TsLightOnErrorContainer,
    )

// ─────────────────────────────────────────────────────────────
// Extended-colour provider helpers
// ─────────────────────────────────────────────────────────────

private fun extendedColors(mode: ThemeMode, accent: ResolvedAccentColors) =
    TrueSeekrExtendedColors(
        seekLine            = accent.primary,
        dockSurface         = when (mode) {
            ThemeMode.LIGHT  -> TsLightBackground
            ThemeMode.DARK   -> TsDarkBackground
            ThemeMode.AMOLED -> TsAmoledBackground
        },
        cardBorder          = when (mode) {
            ThemeMode.LIGHT  -> TsLightOutlineVariant
            ThemeMode.DARK   -> TsDarkOutlineVariant
            ThemeMode.AMOLED -> TsAmoledOutlineVariant
        },
        success             = if (mode == ThemeMode.LIGHT) TsLightSuccess        else TsDarkSuccess,
        onSuccess           = if (mode == ThemeMode.LIGHT) TsLightOnSuccess      else TsDarkOnSuccess,
        successContainer    = if (mode == ThemeMode.LIGHT) TsLightSuccessContainer else TsDarkSuccessContainer,
        onSuccessContainer  = if (mode == ThemeMode.LIGHT) TsLightOnSuccessContainer else TsDarkOnSuccessContainer,
        warning             = if (mode == ThemeMode.LIGHT) TsLightWarning        else TsDarkWarning,
        onWarning           = if (mode == ThemeMode.LIGHT) TsLightOnWarning      else TsDarkOnWarning,
        warningContainer    = if (mode == ThemeMode.LIGHT) TsLightWarningContainer else TsDarkWarningContainer,
        onWarningContainer  = if (mode == ThemeMode.LIGHT) TsLightOnWarningContainer else TsDarkOnWarningContainer,
    )

// ─────────────────────────────────────────────────────────────
// Public theme composable
// ─────────────────────────────────────────────────────────────

/**
 * Root theme composable.
 *
 * New call-sites should pass [themeMode] and [accentPreset].
 *
 * Existing call-sites using the legacy [darkTheme] Boolean parameter continue to work:
 * - true  → ThemeMode.DARK  + SEA_GLASS (default)
 * - false → ThemeMode.LIGHT + SEA_GLASS (default)
 *
 * When [themeMode] is supplied it takes precedence over [darkTheme].
 */
@Composable
fun TrueSeekrBrowserTheme(
    // Legacy parameter — still respected when themeMode is null
    darkTheme: Boolean = true,
    // New parameters
    themeMode: ThemeMode? = null,
    accentPreset: ThemeAccentPreset = ThemeAccentPreset.DEFAULT,
    reducedMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val resolvedMode = themeMode ?: ThemeMode.fromLegacyBool(darkTheme)
    val accent = accentPreset.resolveColors(resolvedMode)
    val motionReduced = reducedMotion || !ValueAnimator.areAnimatorsEnabled()

    val colorScheme = when (resolvedMode) {
        ThemeMode.LIGHT  -> buildLightScheme(accent)
        ThemeMode.DARK   -> buildDarkScheme(
            accent, TsDarkBackground, TsDarkSurface, TsDarkSurfaceElevated, TsDarkSurfaceHigh,
            TsDarkOutline, TsDarkOutlineVariant,
        )
        ThemeMode.AMOLED -> buildDarkScheme(
            accent, TsAmoledBackground, TsAmoledSurface, TsAmoledSurfaceElevated, TsAmoledSurfaceHigh,
            TsAmoledOutline, TsAmoledOutlineVariant,
        )
    }

    val extended = extendedColors(resolvedMode, accent)

    CompositionLocalProvider(
        LocalTrueSeekrColors provides extended,
        LocalReducedMotion provides motionReduced,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography  = Typography,
            shapes      = TrueSeekrShapes,
            content     = content,
        )
    }
}
