package com.example

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.ThemeAccentPreset
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.TsAmoledBackground
import com.example.ui.theme.TsDarkBackground
import com.example.ui.theme.TsLightBackground
import com.example.ui.theme.resolveColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class ThemePresetsUnitTest {
    @Test
    fun defaultsAndLegacyThemeMigrationRemainStable() {
        assertEquals(ThemeMode.DARK, ThemeMode.DEFAULT)
        assertEquals(ThemeAccentPreset.SEA_GLASS, ThemeAccentPreset.DEFAULT)
        assertEquals(ThemeMode.DARK, ThemeMode.fromLegacyBool(true))
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromLegacyBool(false))
        assertEquals(ThemeMode.DARK, ThemeMode.fromId("unknown"))
        assertEquals(ThemeAccentPreset.SEA_GLASS, ThemeAccentPreset.fromId("unknown"))
        assertEquals(13, ThemeAccentPreset.entries.size)
    }

    @Test
    fun accentTextAndContainersMeetWcagAaAcrossAllModes() {
        ThemeMode.entries.forEach { mode ->
            val background = when (mode) {
                ThemeMode.LIGHT -> TsLightBackground
                ThemeMode.DARK -> TsDarkBackground
                ThemeMode.AMOLED -> TsAmoledBackground
            }
            ThemeAccentPreset.entries.forEach { preset ->
                val colors = preset.resolveColors(mode)
                assertTrue(
                    "${preset.id} primary/background in ${mode.id}",
                    contrastRatio(colors.primary, background) >= MIN_AA_CONTRAST,
                )
                assertTrue(
                    "${preset.id} onPrimary/primary in ${mode.id}",
                    contrastRatio(colors.onPrimary, colors.primary) >= MIN_AA_CONTRAST,
                )
                assertTrue(
                    "${preset.id} onContainer/container in ${mode.id}",
                    contrastRatio(colors.onPrimaryContainer, colors.primaryContainer) >= MIN_AA_CONTRAST,
                )
            }
        }
    }

    private fun contrastRatio(first: Color, second: Color): Double {
        val firstLuminance = luminance(first)
        val secondLuminance = luminance(second)
        val lighter = maxOf(firstLuminance, secondLuminance)
        val darker = minOf(firstLuminance, secondLuminance)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun luminance(color: Color): Double {
        fun linear(channel: Float): Double {
            val value = channel.toDouble()
            return if (value <= 0.04045) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linear(color.red) + 0.7152 * linear(color.green) + 0.0722 * linear(color.blue)
    }

    private companion object {
        const val MIN_AA_CONTRAST = 4.5
    }
}
