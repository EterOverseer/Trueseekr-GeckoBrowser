package com.example.crash

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.design.TsRadius

@Composable
fun CrashReportDialog(
    traceText: String?,
    onDismiss: () -> Unit,
    titleText: String = stringResource(R.string.crash_dialog_title),
    emptyText: String = stringResource(R.string.settings_last_crash_log_empty),
    copiedMessage: String = stringResource(R.string.crash_dialog_copied),
    clipLabel: String = "TrueSeekr Crash Log",
    dialogTagPrefix: String = "crash_dialog",
) {
    val context = LocalContext.current
    val hasTrace = !traceText.isNullOrBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = titleText,
                modifier = Modifier.testTag("${dialogTagPrefix}_title"),
            )
        },
        text = {
            if (hasTrace) {
                Surface(
                    shape = RoundedCornerShape(TsRadius.chip),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .horizontalScroll(rememberScrollState())
                            .padding(12.dp),
                    ) {
                        SelectionContainer {
                            Text(
                                text = traceText,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("${dialogTagPrefix}_trace_text"),
                            )
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = emptyText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("${dialogTagPrefix}_empty_text"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.testTag("${dialogTagPrefix}_close_button"),
            ) {
                Text(stringResource(R.string.crash_dialog_close))
            }
        },
        dismissButton = if (hasTrace) {
            {
                TextButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText(clipLabel, traceText))
                        Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.testTag("${dialogTagPrefix}_copy_button"),
                ) {
                    Text(stringResource(R.string.crash_dialog_copy))
                }
            }
        } else {
            null
        },
    )
}

@Composable
fun MediaEventLogDialog(
    logText: String?,
    onDismiss: () -> Unit,
) {
    CrashReportDialog(
        traceText = logText,
        onDismiss = onDismiss,
        titleText = stringResource(R.string.settings_media_event_log),
        emptyText = stringResource(R.string.media_event_log_empty),
        copiedMessage = stringResource(R.string.media_event_log_copied),
        clipLabel = "TrueSeekr Media Event Log",
        dialogTagPrefix = "media_event_log_dialog",
    )
}
