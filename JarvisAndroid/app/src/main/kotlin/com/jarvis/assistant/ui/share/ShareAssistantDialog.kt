package com.jarvis.assistant.ui.share

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.assistant.R
import com.jarvis.assistant.ui.theme.JarvisColors

/**
 * "Shared to Jarvis" action sheet — text/plain SEND intents from any app.
 * Every destructive or publishing action goes through the normal, user-confirmed
 * pipelines elsewhere in the app; nothing here executes silently.
 */
@Composable
fun ShareAssistantDialog(
    sharedText: String,
    onSummarize: () -> Unit,
    onSaveToMemory: () -> Unit,
    onRemindInTwoHours: () -> Unit,
    onSavePublishDraft: () -> Unit,
    onDismiss: () -> Unit,
) {
    val preview = sharedText.trim().let { if (it.length > 260) it.take(260) + "…" else it }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RectangleShape,
        containerColor = JarvisColors.HudSurface,
        title = {
            Text(
                text = stringResource(R.string.share_dialog_title),
                color = JarvisColors.IceCyan,
                fontSize = 15.sp,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = preview,
                    color = JarvisColors.TextSecondary,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                )
                OutlinedButton(onClick = onSummarize, shape = RectangleShape, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.action_share_summarize), color = JarvisColors.ElectricCyan, fontSize = 12.sp)
                }
                OutlinedButton(onClick = onSaveToMemory, shape = RectangleShape, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.action_share_save_memory), color = JarvisColors.ElectricCyan, fontSize = 12.sp)
                }
                OutlinedButton(onClick = onRemindInTwoHours, shape = RectangleShape, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.action_share_remind), color = JarvisColors.ElectricCyan, fontSize = 12.sp)
                }
                OutlinedButton(onClick = onSavePublishDraft, shape = RectangleShape, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.action_share_publish), color = JarvisColors.ElectricCyan, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = JarvisColors.TextSecondary)
            }
        },
    )
}
