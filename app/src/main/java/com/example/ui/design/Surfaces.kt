package com.example.ui.design

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalTrueSeekrColors

// ─────────────────────────────────────────────────────────────
// TsCard — standard 16 dp card with hairline outline border
// ─────────────────────────────────────────────────────────────

@Composable
fun TsCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(horizontal = TsSpacing.base, vertical = TsSpacing.md),
    surfaceColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    borderColor: Color = LocalTrueSeekrColors.current.cardBorder,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        shape     = RoundedCornerShape(TsRadius.card),
        color     = surfaceColor,
        border    = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp,
        modifier  = modifier,
    ) {
        Column(
            modifier            = Modifier.padding(padding),
            verticalArrangement = Arrangement.spacedBy(TsSpacing.sm),
            content             = content,
        )
    }
}

// ─────────────────────────────────────────────────────────────
// TsSectionCard — elevated card for settings rows / grouped items
// ─────────────────────────────────────────────────────────────

@Composable
fun TsSectionCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(horizontal = TsSpacing.base, vertical = TsSpacing.base),
    content: @Composable ColumnScope.() -> Unit,
) {
    val border = LocalTrueSeekrColors.current.cardBorder
    Surface(
        shape          = RoundedCornerShape(TsRadius.cardLarge),
        color          = MaterialTheme.colorScheme.surfaceContainerHigh,
        border         = BorderStroke(1.dp, border),
        tonalElevation = 0.dp,
        modifier       = modifier,
    ) {
        Column(
            modifier            = Modifier.padding(padding),
            verticalArrangement = Arrangement.spacedBy(TsSpacing.sm),
            content             = content,
        )
    }
}

// ─────────────────────────────────────────────────────────────
// TsSheetHeader — sheet top-drag area + title row
// ─────────────────────────────────────────────────────────────

@Composable
fun TsSheetHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailingContent: (@Composable RowScope.() -> Unit)? = null,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        // drag handle
        Row(
            modifier            = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
        ) {
            Surface(
                modifier = Modifier
                    .width(32.dp)
                    .height(4.dp)
                    .padding(vertical = 0.dp),
                shape = RoundedCornerShape(TsRadius.pill),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
            ) {}
        }
        Spacer(Modifier.height(TsSpacing.sm))
        Row(
            modifier            = Modifier
                .fillMaxWidth()
                .padding(horizontal = TsSpacing.base),
            verticalAlignment   = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text  = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            if (trailingContent != null) {
                Row(content = trailingContent)
            }
        }
        Spacer(Modifier.height(TsSpacing.sm))
        TsDivider()
    }
}

// ─────────────────────────────────────────────────────────────
// TsDivider — hairline separator using outlineVariant
// ─────────────────────────────────────────────────────────────

@Composable
fun TsDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier  = modifier,
        thickness = 1.dp,
        color     = MaterialTheme.colorScheme.outlineVariant,
    )
}
