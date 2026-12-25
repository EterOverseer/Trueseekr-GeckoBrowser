package com.example.ui.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalTrueSeekrColors

// ─────────────────────────────────────────────────────────────
// TsStatusChip — coloured pill badge (success / warning / error)
// ─────────────────────────────────────────────────────────────

enum class TsChipVariant { SUCCESS, WARNING, ERROR, NEUTRAL }

@Composable
fun TsStatusChip(
    text: String,
    variant: TsChipVariant = TsChipVariant.NEUTRAL,
    modifier: Modifier = Modifier,
) {
    val ext = LocalTrueSeekrColors.current
    val (bg, content) = when (variant) {
        TsChipVariant.SUCCESS  -> ext.successContainer to ext.onSuccessContainer
        TsChipVariant.WARNING  -> ext.warningContainer to ext.onWarningContainer
        TsChipVariant.ERROR    ->
            MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        TsChipVariant.NEUTRAL  ->
            MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape    = RoundedCornerShape(TsRadius.chip),
        color    = bg,
        modifier = modifier,
    ) {
        Text(
            text      = text,
            style     = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color     = content,
            modifier  = Modifier.padding(horizontal = TsSpacing.md, vertical = TsSpacing.xs),
        )
    }
}

// ─────────────────────────────────────────────────────────────
// TsMonoCounter — large monospaced numeric display
// ─────────────────────────────────────────────────────────────

@Composable
fun TsMonoCounter(
    value: String,
    label: String? = null,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onBackground,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text  = value,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontFeatureSettings = "tnum",
            ),
            color = color,
            fontWeight = FontWeight.Bold,
        )
        if (label != null) {
            Text(
                text  = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────
// TsMetricTile — small metric card: number + label
// ─────────────────────────────────────────────────────────────

@Composable
fun TsMetricTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.primary,
) {
    val border = LocalTrueSeekrColors.current.cardBorder
    Surface(
        shape    = RoundedCornerShape(TsRadius.card),
        color    = MaterialTheme.colorScheme.surfaceContainerHigh,
        border   = BorderStroke(1.dp, border),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier.padding(horizontal = TsSpacing.md, vertical = TsSpacing.sm),
            contentAlignment = Alignment.Center,
        ) {
            TsMonoCounter(value = value, label = label, color = valueColor)
        }
    }
}
