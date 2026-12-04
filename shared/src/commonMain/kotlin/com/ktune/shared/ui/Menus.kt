package com.ktune.shared.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.PlaylistRemove
import com.ktune.shared.download.DownloadEntry
import com.ktune.shared.download.DownloadStatus
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ktune.shared.model.Song

/** 曲のメニューから呼ぶ操作。画面ごとに渡さずに済むよう CompositionLocal で配る。 */
interface SongActions {
    fun playNext(songs: List<Song>)
    fun addToQueue(songs: List<Song>)
    fun showInfo(song: Song)
    fun download(songs: List<Song>) = Unit
    fun addToPlaylist(songs: List<Song>) = Unit
    fun removeDownload(song: Song) = Unit
}

val LocalSongActions = staticCompositionLocalOf<SongActions> {
    object : SongActions {
        override fun playNext(songs: List<Song>) = Unit
        override fun addToQueue(songs: List<Song>) = Unit
        override fun showInfo(song: Song) = Unit
    }
}

/** 曲IDごとのダウンロードの状態。ダウンロードに対応していない環境では null。 */
val LocalDownloadStates = compositionLocalOf<Map<String, DownloadEntry>?> { null }

/** 曲の右側のケバブボタン。 */
@Composable
fun SongMenuButton(song: Song, onRemoveFromPlaylist: (() -> Unit)? = null) {
    val actions = LocalSongActions.current
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }) {
        Icon(Icons.Default.MoreVert, contentDescription = "メニュー")
    }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
        DropdownMenuItem(
            text = { Text("次に再生") },
            leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistPlay, null) },
            onClick = { open = false; actions.playNext(listOf(song)) },
        )
        DropdownMenuItem(
            text = { Text("再生キューに追加") },
            leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, null) },
            onClick = { open = false; actions.addToQueue(listOf(song)) },
        )
        DropdownMenuItem(
            text = { Text("プレイリストに追加") },
            leadingIcon = { Icon(Icons.Default.LibraryAdd, null) },
            onClick = { open = false; actions.addToPlaylist(listOf(song)) },
        )
        onRemoveFromPlaylist?.let { remove ->
            DropdownMenuItem(
                text = { Text("このプレイリストから削除") },
                leadingIcon = { Icon(Icons.Default.PlaylistRemove, null) },
                onClick = { open = false; remove() },
            )
        }
        LocalDownloadStates.current?.let { states ->
            val entry = states[song.videoId]
            when (entry?.status) {
                null, DownloadStatus.Failed -> DropdownMenuItem(
                    text = { Text(if (entry == null) "ダウンロード" else "ダウンロードをやり直す") },
                    leadingIcon = { Icon(Icons.Default.Download, null) },
                    onClick = { open = false; actions.download(listOf(song)) },
                )
                DownloadStatus.Completed -> DropdownMenuItem(
                    text = { Text("ダウンロードを削除") },
                    leadingIcon = { Icon(Icons.Default.DeleteOutline, null) },
                    onClick = { open = false; actions.removeDownload(song) },
                )
                else -> DropdownMenuItem(
                    text = { Text("ダウンロードを中止") },
                    leadingIcon = { Icon(Icons.Default.Close, null) },
                    onClick = { open = false; actions.removeDownload(song) },
                )
            }
        }
        DropdownMenuItem(
            text = { Text("曲の情報") },
            leadingIcon = { Icon(Icons.Default.Info, null) },
            onClick = { open = false; actions.showInfo(song) },
        )
    }
}

/** プレイリスト画面右上のケバブメニュー。曲の取得が必要なので、各操作は suspend の取得関数を受け取る。 */
@Composable
fun CollectionMenuButton(
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToQueueShuffled: () -> Unit,
    onDownloadAll: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }) {
        Icon(Icons.Default.MoreVert, contentDescription = "メニュー")
    }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
        DropdownMenuItem(
            text = { Text("次に再生") },
            leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistPlay, null) },
            onClick = { open = false; onPlayNext() },
        )
        DropdownMenuItem(
            text = { Text("再生キューに追加") },
            leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, null) },
            onClick = { open = false; onAddToQueue() },
        )
        DropdownMenuItem(
            text = { Text("再生キューに追加（シャッフル）") },
            leadingIcon = { Icon(Icons.Default.Shuffle, null) },
            onClick = { open = false; onAddToQueueShuffled() },
        )
        onAddToPlaylist?.let { add ->
            DropdownMenuItem(
                text = { Text("プレイリストに追加") },
                leadingIcon = { Icon(Icons.Default.LibraryAdd, null) },
                onClick = { open = false; add() },
            )
        }
        onDownloadAll?.let { download ->
            DropdownMenuItem(
                text = { Text("すべてダウンロード") },
                leadingIcon = { Icon(Icons.Default.Download, null) },
                onClick = { open = false; download() },
            )
        }
    }
}

@Composable
fun SongInfoDialog(song: Song, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("閉じる") } },
        title = { Text("曲の情報") },
        text = {
            SelectionContainer {
                Column {
                    InfoLine("タイトル", song.title)
                    InfoLine("アーティスト", song.artists.ifBlank { "不明" })
                    song.album?.let { InfoLine("アルバム", it) }
                    song.durationText?.let { InfoLine("長さ", it) }
                    InfoLine("動画ID", song.videoId)
                    InfoLine("URL", "https://music.youtube.com/watch?v=${song.videoId}")
                }
            }
        },
    )
}

@Composable
internal fun InfoLine(label: String, value: String) {
    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value, style = MaterialTheme.typography.bodyLarge)
    Spacer(Modifier.height(8.dp))
}
