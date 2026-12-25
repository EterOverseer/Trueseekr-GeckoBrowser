package com.example.ui.design

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// ─────────────────────────────────────────────────────────────
// TsPrimaryButton
// ─────────────────────────────────────────────────────────────

@Composable
fun TsPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
) {
    Button(
        onClick       = onClick,
        enabled       = enabled,
        shape         = RoundedCornerShape(TsRadius.button),
        contentPadding = PaddingValues(horizontal = TsSpacing.lg, vertical = TsSpacing.md),
        colors        = ButtonDefaults.buttonColors(
            containerColor         = MaterialTheme.colorScheme.primary,
            contentColor           = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
            disabledContentColor   = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
        ),
        modifier      = modifier.defaultMinSize(minHeight = TsMinTouchTarget),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector        = leadingIcon,
                contentDescription = null,
                modifier           = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(TsSpacing.sm))
        }
        Text(text = text, fontWeight = FontWeight.SemiBold)
    }
}

// ─────────────────────────────────────────────────────────────
// TsDestructiveButton — uses error colour scheme
// ─────────────────────────────────────────────────────────────

@Composable
fun TsDestructiveButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick        = onClick,
        enabled        = enabled,
        shape          = RoundedCornerShape(TsRadius.button),
        contentPadding = PaddingValues(horizontal = TsSpacing.lg, vertical = TsSpacing.md),
        colors         = ButtonDefaults.buttonColors(
            containerColor       = MaterialTheme.colorScheme.error,
            contentColor         = MaterialTheme.colorScheme.onError,
        ),
        modifier       = modifier.defaultMinSize(minHeight = TsMinTouchTarget),
    ) {
        Text(text = text, fontWeight = FontWeight.SemiBold)
    }
}

// ─────────────────────────────────────────────────────────────
// TsSecondaryButton — outlined / ghost style
// ─────────────────────────────────────────────────────────────

@Composable
fun TsSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
) {
    OutlinedButton(
        onClick        = onClick,
        enabled        = enabled,
        shape          = RoundedCornerShape(TsRadius.button),
        contentPadding = PaddingValues(horizontal = TsSpacing.lg, vertical = TsSpacing.md),
        colors         = ButtonDefaults.outlinedButtonColors(
            contentColor = MaterialTheme.colorScheme.primary,
        ),
        modifier       = modifier.defaultMinSize(minHeight = TsMinTouchTarget),
    ) {
        if (leadingIcon != null) {
            Icon(imageVector = leadingIcon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(TsSpacing.sm))
        }
        Text(text = text, fontWeight = FontWeight.Medium)
    }
}

// ─────────────────────────────────────────────────────────────
// TsIconAction — 48 dp icon-only touch target
// ─────────────────────────────────────────────────────────────

@Composable
fun TsIconAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    IconButton(
        onClick  = onClick,
        modifier = modifier.defaultMinSize(minWidth = TsMinTouchTarget, minHeight = TsMinTouchTarget),
    ) {
        Icon(
            imageVector        = icon,
            contentDescription = contentDescription,
            tint               = tint,
            modifier           = Modifier.size(22.dp),
        )
    }
}
