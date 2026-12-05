package com.ktune.shared.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.ktune.shared.update.AppUpdate

/** 「新しいバージョンがあります」のお知らせ。 */
@Composable
fun UpdateDialog(
    update: AppUpdate,
    currentVersion: String,
    onDismiss: () -> Unit,
    onSkip: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新しいバージョンがあります") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("${update.tag} が公開されています（今のバージョンは $currentVersion）。")
                if (update.notes.isNotBlank()) {
                    Text(
                        plainNotes(update.notes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                runCatching { uriHandler.openUri(update.url) }
                onDismiss()
            }) { Text("ダウンロード") }
        },
        dismissButton = {
            TextButton(onClick = onSkip) { Text("この版は通知しない") }
            TextButton(onClick = onDismiss) { Text("あとで") }
        },
    )
}

/** リリースの説明（Markdown）から、見出しの # や強調・コードの記号を外して読みやすくする。 */
internal fun plainNotes(markdown: String): String =
    markdown.lines().joinToString("\n") { line ->
        (if (line.startsWith("#")) line.trimStart('#', ' ') else line).replace("`", "").replace("**", "")
    }
