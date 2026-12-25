package com.example.ui.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.example.ui.theme.TsAmoledBackground
import com.example.ui.theme.TsAmoledOnBackground
import com.example.ui.theme.TsAmoledOnSurfaceVariant
import com.example.ui.theme.TsAmoledOutlineVariant
import com.example.ui.theme.TsAmoledSurface
import com.example.ui.theme.TsDarkBackground
import com.example.ui.theme.TsDarkOnBackground
import com.example.ui.theme.TsDarkOnSurfaceVariant
import com.example.ui.theme.TsDarkOutlineVariant
import com.example.ui.theme.TsDarkSurface
import com.example.ui.theme.TsLightBackground
import com.example.ui.theme.TsLightOnBackground
import com.example.ui.theme.TsLightOnSurfaceVariant
import com.example.ui.theme.TsLightOutlineVariant
import com.example.ui.theme.TsLightSurface
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ThemeAccentPreset
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.resolveColors

/**
 * A compact live-preview chip showing the accent colour swatch for one preset.
 * Tapping calls [onSelect]; the selected state is highlighted with the accent ring.
 */
@Composable
fun ThemePresetSwatchChip(
    preset: ThemeAccentPreset,
    mode: ThemeMode,
    isSelected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = preset.resolveColors(mode)
    val border = if (isSelected) {
        BorderStroke(2.dp, accent.primary)
    } else {
        BorderStroke(1.dp, accent.primary.copy(alpha = 0.35f))
    }
    Surface(
        shape    = RoundedCornerShape(TsRadius.card),
        color    = if (isSelected) accent.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        border   = border,
        modifier = modifier
            .clickable(onClick = onSelect),
    ) {
        Column(
            modifier            = Modifier.padding(TsSpacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(TsSpacing.xs),
        ) {
            // Colour swatch dot
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(accent.primary),
            )
            Text(
                text      = preset.id.replace('_', ' ')
                    .split(' ')
                    .joinToString("\n") { it.replaceFirstChar { c -> c.uppercase() } },
                style     = MaterialTheme.typography.labelSmall,
                color     = if (isSelected) accent.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines  = 2,
            )
        }
    }
}

/**
 * A mini inline preview card showing key UI elements in the target theme colours.
 * Does NOT create a full MaterialTheme scope — it just uses the resolved colours directly.
 */
@Composable
fun ThemePreviewCard(
    preset: ThemeAccentPreset,
    mode: ThemeMode,
    modifier: Modifier = Modifier,
) {
    val accent = preset.resolveColors(mode)
    val bgColor = when (mode) {
        ThemeMode.LIGHT  -> TsLightBackground
        ThemeMode.DARK   -> TsDarkBackground
        ThemeMode.AMOLED -> TsAmoledBackground
    }
    val surfColor = when (mode) {
        ThemeMode.LIGHT  -> TsLightSurface
        ThemeMode.DARK   -> TsDarkSurface
        ThemeMode.AMOLED -> TsAmoledSurface
    }
    val onBg = when (mode) {
        ThemeMode.LIGHT  -> TsLightOnBackground
        ThemeMode.DARK   -> TsDarkOnBackground
        ThemeMode.AMOLED -> TsAmoledOnBackground
    }
    val onSurfVar = when (mode) {
        ThemeMode.LIGHT  -> TsLightOnSurfaceVariant
        ThemeMode.DARK   -> TsDarkOnSurfaceVariant
        ThemeMode.AMOLED -> TsAmoledOnSurfaceVariant
    }
    val outlineV = when (mode) {
        ThemeMode.LIGHT  -> TsLightOutlineVariant
        ThemeMode.DARK   -> TsDarkOutlineVariant
        ThemeMode.AMOLED -> TsAmoledOutlineVariant
    }

    Surface(
        shape    = RoundedCornerShape(TsRadius.card),
        color    = bgColor,
        border   = BorderStroke(1.dp, outlineV),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(TsSpacing.sm)) {
            // Simulated address bar
            Surface(
                shape  = RoundedCornerShape(TsRadius.pill),
                color  = surfColor,
                border = BorderStroke(1.dp, outlineV),
            ) {
                Row(
                    modifier            = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = TsSpacing.sm, vertical = TsSpacing.xs),
                    verticalAlignment   = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(accent.primary))
                    Spacer(Modifier.width(TsSpacing.xs))
                    Text(
                        text  = "example.com",
                        style = MaterialTheme.typography.labelSmall,
                        color = onSurfVar,
                    )
                }
            }
            Spacer(Modifier.height(TsSpacing.xs))
            // Simulated card row
            Surface(
                shape  = RoundedCornerShape(TsRadius.chip),
                color  = surfColor,
                border = BorderStroke(1.dp, outlineV),
            ) {
                Row(
                    modifier          = Modifier
                        .fillMaxWidth()
                        .padding(TsSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)).background(accent.primaryContainer))
                    Spacer(Modifier.width(TsSpacing.xs))
                    Text(text = "Setting", style = MaterialTheme.typography.labelSmall, color = onBg)
                    Spacer(Modifier.weight(1f))
                    // Simulated switch knob
                    Box(
                        modifier = Modifier
                            .size(width = 24.dp, height = 14.dp)
                            .clip(RoundedCornerShape(TsRadius.pill))
                            .background(accent.primary),
                    )
                }
            }
            Spacer(Modifier.height(TsSpacing.xs))
            // Simulated primary button
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(TsRadius.chip))
                    .background(accent.primary)
                    .padding(horizontal = TsSpacing.sm, vertical = TsSpacing.xs),
            ) {
                Text(
                    text  = "Apply",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent.onPrimary,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
