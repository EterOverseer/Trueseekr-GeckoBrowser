package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Extended colour tokens that live outside the standard M3 colour scheme.
 * Access via  `LocalTrueSeekrColors.current`.
 */
@Immutable
data class TrueSeekrExtendedColors(
    /** SeekLine / progress bar fill on the Navbar edge. */
    val seekLine: Color,
    /** Dock background (bottom bar pill). */
    val dockSurface: Color,
    /** Card hairline border. */
    val cardBorder: Color,
    /** Semantic success foreground. */
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    /** Semantic warning foreground. */
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
)

val LocalTrueSeekrColors = compositionLocalOf {
    TrueSeekrExtendedColors(
        seekLine            = SeaGlassDarkPrimary,
        dockSurface         = TsDarkBackground,
        cardBorder          = TsDarkOutlineVariant,
        success             = TsDarkSuccess,
        onSuccess           = TsDarkOnSuccess,
        successContainer    = TsDarkSuccessContainer,
        onSuccessContainer  = TsDarkOnSuccessContainer,
        warning             = TsDarkWarning,
        onWarning           = TsDarkOnWarning,
        warningContainer    = TsDarkWarningContainer,
        onWarningContainer  = TsDarkOnWarningContainer,
    )
}

/** Convenience extension so callers don't need an explicit MaterialTheme hop. */
val TrueSeekrExtendedColors.isDefault get() = seekLine == SeaGlassDarkPrimary
