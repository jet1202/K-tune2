package com.ktune.shared.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlaylistRemove
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ktune.shared.download.DownloadEntry
import com.ktune.shared.download.DownloadStatus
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

/** 曲の右側のケバブボタン。[menuState] を渡すと、長押しなどボタン以外からもメニューを開ける。 */
@Composable
fun SongMenuButton(
    song: Song,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    menuState: MutableState<Boolean> = remember { mutableStateOf(false) },
) {
    val actions = LocalSongActions.current
    var open by menuState
    IconButton(onClick = { open = true }) {
        Icon(Icons.Default.MoreVert, contentDescription = "メニュー")
    }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
        MenuItem("次に再生", Icons.AutoMirrored.Filled.PlaylistPlay) { open = false; actions.playNext(listOf(song)) }
        MenuItem("再生キューに追加", Icons.AutoMirrored.Filled.PlaylistAdd) { open = false; actions.addToQueue(listOf(song)) }
        MenuItem("プレイリストに追加", Icons.Default.LibraryAdd) { open = false; actions.addToPlaylist(listOf(song)) }
        onRemoveFromPlaylist?.let { remove ->
            MenuItem("このプレイリストから削除", Icons.Default.PlaylistRemove) { open = false; remove() }
        }
        LocalDownloadStates.current?.let { states ->
            val entry = states[song.videoId]
            when (entry?.status) {
                null, DownloadStatus.Failed ->
                    MenuItem(if (entry == null) "ダウンロード" else "ダウンロードをやり直す", Icons.Default.Download) {
                        open = false; actions.download(listOf(song))
                    }
                DownloadStatus.Completed -> MenuItem("ダウンロードを削除", Icons.Default.DeleteOutline) { open = false; actions.removeDownload(song) }
                else -> MenuItem("ダウンロードを中止", Icons.Default.Close) { open = false; actions.removeDownload(song) }
            }
        }
        MenuItem("曲の情報", Icons.Default.Info) { open = false; actions.showInfo(song) }
    }
}

/** プレイリスト画面右上のケバブメニュー。 */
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
        MenuItem("次に再生", Icons.AutoMirrored.Filled.PlaylistPlay) { open = false; onPlayNext() }
        MenuItem("再生キューに追加", Icons.AutoMirrored.Filled.PlaylistAdd) { open = false; onAddToQueue() }
        MenuItem("再生キューに追加（シャッフル）", Icons.Default.Shuffle) { open = false; onAddToQueueShuffled() }
        onAddToPlaylist?.let { add -> MenuItem("プレイリストに追加", Icons.Default.LibraryAdd) { open = false; add() } }
        onDownloadAll?.let { download -> MenuItem("すべてダウンロード", Icons.Default.Download) { open = false; download() } }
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
