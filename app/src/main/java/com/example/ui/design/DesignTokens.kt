package com.example.ui.design

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Shape radii — the single source of truth for corner rounding.
 *
 * Usage:
 *   RoundedCornerShape(TsRadius.card)      // general card
 *   RoundedCornerShape(TsRadius.sheet)     // bottom sheet header
 *   RoundedCornerShape(TsRadius.dock)      // bottom dock container
 *   RoundedCornerShape(TsRadius.chip)      // filter chip / badge
 */
object TsRadius {
    val dock:        Dp = 24.dp
    val sheet:       Dp = 28.dp
    val cardLarge:   Dp = 22.dp
    val card:        Dp = 16.dp
    val chip:        Dp = 12.dp
    val button:      Dp = 14.dp
    val pill:        Dp = 999.dp
}

/**
 * Spacing — 8-dp base grid.
 */
object TsSpacing {
    val xs:   Dp = 4.dp
    val sm:   Dp = 8.dp
    val md:   Dp = 12.dp
    val base: Dp = 16.dp
    val lg:   Dp = 20.dp
    val xl:   Dp = 24.dp
    val xxl:  Dp = 32.dp
}

/**
 * Minimum touch-target size (WCAG 2.1 / Material 3 recommendation).
 */
val TsMinTouchTarget: Dp = 48.dp

/**
 * Seek-line height above the Navbar.
 */
val TsSeekLineHeight: Dp = 2.dp

/**
 * Navbar default height for new users / after Reset to Default.
 * Existing saved values are preserved — this is only used as the
 * new default in [com.example.browser.BarHeightRegistry].
 */
const val TsNavbarDefaultHeightDp: Int = 60
