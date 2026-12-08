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
import com.ktune.shared.i18n.tr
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
        title = { Text(tr("新しいバージョンがあります", "A new version is available", "يتوفر إصدار جديد", "Nova versio disponeblas")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(tr("${update.tag} が公開されています（今のバージョンは $currentVersion）。", "${update.tag} has been released (you have $currentVersion).", "صدر ${update.tag} (لديك $currentVersion).", "${update.tag} estas eldonita (vi havas $currentVersion)."))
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
            }) { Text(tr("ダウンロード", "Download", "تنزيل", "Elŝuti")) }
        },
        dismissButton = {
            TextButton(onClick = onSkip) { Text(tr("この版は通知しない", "Skip this version", "تخطي هذا الإصدار", "Preterlasi ĉi tiun version")) }
            TextButton(onClick = onDismiss) { Text(tr("あとで", "Later", "لاحقًا", "Poste")) }
        },
    )
}

/** リリースの説明（Markdown）から、見出しの # や強調・コードの記号を外して読みやすくする。 */
internal fun plainNotes(markdown: String): String =
    markdown.lines().joinToString("\n") { line ->
        (if (line.startsWith("#")) line.trimStart('#', ' ') else line).replace("`", "").replace("**", "")
    }
