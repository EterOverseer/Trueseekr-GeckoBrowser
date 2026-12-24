package com.example.extensions

import android.util.Log
import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.mozilla.geckoview.GeckoView

@Composable
fun ExtensionPermissionPromptDialog(
    prompt: PendingExtensionPermissionPrompt,
    onApprove: () -> Unit,
    onDeny: () -> Unit,
) {
    val heading = when {
        prompt.isOptionalPermissionRequest -> "Additional Permission Request"
        prompt.isUpdate -> "Extension Update Permissions"
        else -> "Add \"${prompt.extensionName}\"?"
    }
    Dialog(
        onDismissRequest = onDeny,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .testTag("extension_permission_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = heading,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "v${prompt.version} • ${prompt.source.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (prompt.requestedPermissions.isEmpty() && prompt.requestedOrigins.isEmpty()) {
                        Text(
                            text = "This extension does not request any special browser permissions.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        if (prompt.requestedOrigins.isNotEmpty()) {
                            Text(
                                text = "Website Access",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            prompt.requestedOrigins.forEach { origin ->
                                PermissionRow(origin)
                            }
                        }
                        if (prompt.requestedPermissions.isNotEmpty()) {
                            Text(
                                text = "Permissions",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            prompt.requestedPermissions.forEach { perm ->
                                PermissionRow(perm)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = onDeny,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("extension_permission_deny"),
                    ) {
                        Text("Deny")
                    }
                    Button(
                        onClick = onApprove,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("extension_permission_approve"),
                    ) {
                        Text(if (prompt.isUpdate) "Update" else "Allow")
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(info: ExtensionPermissionInfo) {
    val bgColor = when (info.risk) {
        PermissionRiskLevel.HIGH -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
        PermissionRiskLevel.MEDIUM -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
        PermissionRiskLevel.LOW -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val tint = when (info.risk) {
        PermissionRiskLevel.HIGH -> MaterialTheme.colorScheme.error
        PermissionRiskLevel.MEDIUM -> MaterialTheme.colorScheme.onSecondaryContainer
        PermissionRiskLevel.LOW -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = if (info.isOrigin) Icons.Rounded.Language else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = tint,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(18.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = info.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = info.explanation,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Renders a real GeckoView [org.mozilla.geckoview.GeckoSession] extension popup window
 * triggered via [org.mozilla.geckoview.WebExtension.ActionDelegate.onTogglePopup] /
 * [org.mozilla.geckoview.WebExtension.ActionDelegate.onOpenPopup].
 *
 * Uses [GeckoView.BACKEND_TEXTURE_VIEW] so the popup composes reliably inside a Compose [Dialog]
 * above the primary browser [GeckoView].
 */
@Composable
fun ExtensionPopupDialog(
    popup: ExtensionPopupState,
    onDismiss: () -> Unit,
) {
    DisposableEffect(popup.extensionId, popup.session) {
        Log.d("ExtensionPopupDialog", "popup_dialog_composed extId=${popup.extensionId}")
        onDispose {
            Log.d("ExtensionPopupDialog", "popup_dialog_disposed extId=${popup.extensionId}")
        }
    }

    ExtensionPopupDialogContent(
        extensionId = popup.extensionId,
        title = popup.title,
        isLoading = popup.isLoading,
        progress = popup.progress,
        loadError = popup.loadError,
        isCrashed = popup.isCrashed,
        onDismiss = onDismiss,
    ) { contentModifier ->
        key(popup.session) {
            AndroidView(
                factory = { ctx ->
                    GeckoView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        // TextureView avoids SurfaceView Z-ordering artifacts when stacked over the main browser GeckoView.
                        setViewBackend(GeckoView.BACKEND_TEXTURE_VIEW)
                        setSession(popup.session)
                        Log.d("ExtensionPopupDialog", "geckoview_session_attached extId=${popup.extensionId}")
                    }
                },
                update = { view ->
                    if (view.session !== popup.session) {
                        view.releaseSession()
                        view.setSession(popup.session)
                        Log.d("ExtensionPopupDialog", "geckoview_session_updated extId=${popup.extensionId}")
                    }
                },
                onRelease = { view ->
                    if (view.session === popup.session) {
                        view.releaseSession()
                        Log.d("ExtensionPopupDialog", "geckoview_session_released extId=${popup.extensionId}")
                    }
                },
                modifier = contentModifier.testTag("extension_popup_geckoview"),
            )
        }
    }
}

@Composable
internal fun ExtensionPopupDialogContent(
    extensionId: String,
    title: String,
    isLoading: Boolean,
    progress: Int,
    loadError: String?,
    isCrashed: Boolean,
    onDismiss: () -> Unit,
    popupSurface: @Composable (Modifier) -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            val chromeAllowance = 56.dp
            val maxBodyHeight = (maxHeight * 0.82f - chromeAllowance).coerceAtLeast(180.dp)
            val minPreferredHeight = 280.dp.coerceAtMost(maxBodyHeight)
            val preferredBodyHeight = (maxHeight * 0.72f - chromeAllowance).coerceIn(minPreferredHeight, maxBodyHeight)

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                shadowElevation = 12.dp,
                modifier = Modifier
                    .fillMaxWidth(0.96f)
                    .widthIn(max = 440.dp)
                    .testTag("extension_popup_dialog"),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("extension_popup_title"),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("extension_popup_close"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close extension popup",
                            )
                        }
                    }

                    if (isLoading) {
                        if (progress in 1..99) {
                            LinearProgressIndicator(
                                progress = { progress / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .testTag("extension_popup_loading"),
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .testTag("extension_popup_loading"),
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 240.dp, max = maxBodyHeight)
                            .height(preferredBodyHeight),
                    ) {
                        popupSurface(Modifier.fillMaxSize())

                        if (loadError != null || isCrashed) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("extension_popup_error"),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(36.dp),
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = if (isCrashed) "Popup stopped" else "Popup unavailable",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = loadError ?: "Unable to render popup for $extensionId.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Button(
                                        onClick = onDismiss,
                                        modifier = Modifier.testTag("extension_popup_error_close"),
                                    ) {
                                        Text("Close")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
