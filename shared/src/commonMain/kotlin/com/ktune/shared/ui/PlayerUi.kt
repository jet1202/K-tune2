package com.ktune.shared.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ktune.shared.model.Song
import com.ktune.shared.player.EndAction
import com.ktune.shared.player.PlayerController
import com.ktune.shared.player.PlayerState
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** 画面下に出る小さなプレイヤー。 */
@Composable
fun MiniPlayer(state: PlayerState, controller: PlayerController, onExpand: () -> Unit) {
    val song = state.current ?: return
    Surface(tonalElevation = 6.dp, modifier = Modifier.fillMaxWidth()) {
        Column {
            val progress = if (state.durationMs > 0) state.positionMs.toFloat() / state.durationMs else 0f
            LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(2.dp))
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onExpand).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(song.thumbnailUrl, 44.dp, shape = RoundedCornerShape(6.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                    Text(
                        song.artists,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                PlayPauseButton(state, controller, small = true)
                IconButton(onClick = controller::next, enabled = state.hasNext) {
                    Icon(Icons.Default.SkipNext, contentDescription = "次の曲")
                }
            }
        }
    }
}

@Composable
private fun PlayPauseButton(state: PlayerState, controller: PlayerController, small: Boolean) {
    if (state.isBuffering && !small) {
        Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    if (small) {
        IconButton(onClick = controller::togglePlayPause) {
            if (state.isBuffering) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Icon(if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = "再生/一時停止")
            }
        }
    } else {
        FilledIconButton(onClick = controller::togglePlayPause, modifier = Modifier.size(72.dp)) {
            Icon(
                if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = "再生/一時停止",
                modifier = Modifier.size(40.dp),
            )
        }
    }
}

private enum class NowPlayingPanel { Artwork, Lyrics, Queue }

/** 全画面の「再生中」画面。 */
@Composable
fun NowPlayingScreen(
    state: PlayerState,
    controller: PlayerController,
    onCollapse: () -> Unit,
    onOutputDevice: (() -> Unit)?,
    onMessage: (String) -> Unit,
) {
    val song = state.current ?: return
    var panel by remember { mutableStateOf(NowPlayingPanel.Artwork) }
    fun toggle(p: NowPlayingPanel) {
        panel = if (panel == p) NowPlayingPanel.Artwork else p
    }

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).statusBarsPadding().navigationBarsPadding()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onCollapse) { Icon(Icons.Default.KeyboardArrowDown, contentDescription = "閉じる") }
                Text(
                    when (panel) {
                        NowPlayingPanel.Artwork -> "再生中"
                        NowPlayingPanel.Lyrics -> "歌詞"
                        NowPlayingPanel.Queue -> "再生キュー"
                    },
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                when (panel) {
                    NowPlayingPanel.Queue -> QueuePanel(state, controller, onMessage)
                    NowPlayingPanel.Lyrics -> Text(
                        "歌詞の表示は今後のアップデートで対応予定です",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    NowPlayingPanel.Artwork -> Artwork(
                        song.thumbnailUrl,
                        320.dp,
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                        shape = RoundedCornerShape(16.dp),
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Column(Modifier.fillMaxWidth()) {
                Text(
                    song.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    song.artists,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(8.dp))
            SeekBar(state, controller)

            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RepeatButton(state, controller)
                IconButton(onClick = controller::previous, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "前の曲", modifier = Modifier.size(36.dp))
                }
                PlayPauseButton(state, controller, small = false)
                IconButton(onClick = controller::next, enabled = state.hasNext, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Default.SkipNext, contentDescription = "次の曲", modifier = Modifier.size(36.dp))
                }
                IconButton(onClick = { controller.shuffleQueue(); onMessage("キューをシャッフルしました") }) {
                    Icon(Icons.Default.Shuffle, contentDescription = "キューをシャッフル", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // 下部オプション
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                BottomOption("歌詞", Icons.Default.Lyrics, panel == NowPlayingPanel.Lyrics) { toggle(NowPlayingPanel.Lyrics) }
                BottomOption("再生キュー", Icons.AutoMirrored.Filled.QueueMusic, panel == NowPlayingPanel.Queue) { toggle(NowPlayingPanel.Queue) }
                BottomOption("再生デバイス", Icons.Default.Speaker, false) {
                    onOutputDevice?.invoke() ?: onMessage("この環境では再生デバイスを選べません")
                }
            }
        }
    }
}

@Composable
private fun BottomOption(label: String, icon: ImageVector, active: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 1曲リピートの切り替え。オンのときは1曲リピートのアイコンになる。 */
@Composable
private fun RepeatButton(state: PlayerState, controller: PlayerController) {
    val queueRepeat = state.endAction == EndAction.RepeatQueue
    IconButton(onClick = { controller.setRepeatOne(!state.repeatOne) }) {
        Icon(
            if (state.repeatOne) Icons.Default.RepeatOne else Icons.Default.Repeat,
            contentDescription = "1曲リピート",
            tint = when {
                state.repeatOne -> MaterialTheme.colorScheme.primary
                queueRepeat -> MaterialTheme.colorScheme.onSurface
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

@Composable
private fun SeekBar(state: PlayerState, controller: PlayerController) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val duration = state.durationMs.coerceAtLeast(1)
    val value = dragging ?: (state.positionMs.toFloat() / duration).coerceIn(0f, 1f)
    Slider(
        value = value,
        onValueChange = { dragging = it },
        onValueChangeFinished = {
            dragging?.let { controller.seekTo((it * duration).toLong()) }
            dragging = null
        },
        enabled = state.durationMs > 0,
    )
    Row(Modifier.fillMaxWidth()) {
        val shown = dragging?.let { (it * duration).toLong() } ?: state.positionMs
        Text(formatTime(shown), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        Text(formatTime(state.durationMs), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 並べ替え用に、同じ曲が複数あっても区別できるキーを付ける。 */
private data class QueueEntry(val key: String, val song: Song)

private fun keyed(queue: List<Song>): List<QueueEntry> {
    val seen = HashMap<String, Int>()
    return queue.map { song ->
        val n = (seen[song.videoId] ?: 0) + 1
        seen[song.videoId] = n
        QueueEntry("${song.videoId}#$n", song)
    }
}

/** 再生キュー。ドラッグで並べ替え、×で削除。上部にシャッフル・全削除・繰り返し設定。 */
@Composable
private fun QueuePanel(state: PlayerState, controller: PlayerController, onMessage: (String) -> Unit) {
    var entries by remember { mutableStateOf(keyed(state.queue)) }
    var dragFrom by remember { mutableStateOf<Int?>(null) }
    // ドラッグ中以外は、プレイヤーの実際のキューに合わせる
    LaunchedEffect(state.queue) { if (dragFrom == null) entries = keyed(state.queue) }

    val listState = rememberLazyListState()
    LaunchedEffect(Unit) { if (state.currentIndex > 0) listState.scrollToItem(state.currentIndex) }
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        entries = entries.toMutableList().apply { add(to.index, removeAt(from.index)) }
    }
    val currentKey = entries.getOrNull(state.currentIndex)?.key
    var confirmClear by remember { mutableStateOf(false) }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("キューをすべて削除しますか？") },
            text = { Text("再生中の曲以外の${state.queue.size - 1}曲をキューから削除します。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    controller.clearQueue()
                    onMessage("キューを削除しました")
                }) { Text("削除") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("キャンセル") } },
        )
    }

    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${state.queue.size}曲",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { controller.shuffleQueue(); onMessage("キューをシャッフルしました") }) {
                Icon(Icons.Default.Shuffle, contentDescription = "すべてシャッフル")
            }
            IconButton(onClick = { confirmClear = true }, enabled = state.queue.size > 1) {
                Icon(Icons.Default.DeleteSweep, contentDescription = "キューをすべて削除")
            }
        }
        EndActionSelector(state.endAction, controller::setEndAction)
        LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth()) {
            itemsIndexed(entries, key = { _, e -> e.key }) { index, entry ->
                ReorderableItem(reorderState, key = entry.key) { isDragging ->
                    Surface(
                        color = if (isDragging) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().clickable { controller.skipToIndex(index) }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Default.DragHandle,
                                contentDescription = "並べ替え",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .draggableHandle(
                                        onDragStarted = { dragFrom = index },
                                        onDragStopped = {
                                            val from = dragFrom
                                            val to = entries.indexOfFirst { it.key == entry.key }
                                            dragFrom = null
                                            if (from != null && to >= 0 && from != to) controller.moveQueueItem(from, to)
                                        },
                                    )
                                    .padding(8.dp),
                            )
                            Artwork(entry.song.thumbnailUrl, 44.dp, shape = RoundedCornerShape(6.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    entry.song.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (entry.key == currentKey) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    entry.song.artists,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (entry.key != currentKey) {
                                IconButton(onClick = { controller.removeQueueItem(index) }) {
                                    Icon(Icons.Default.Close, contentDescription = "キューから削除", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            } else {
                                Spacer(Modifier.width(48.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** キューの最後の曲が終わったときの動作を選ぶ。キューの上にいつも表示しておく。 */
@Composable
private fun EndActionSelector(current: EndAction, onSelect: (EndAction) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Text(
            "キューの最後まで再生したら",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EndAction.entries.forEach { action ->
                FilterChip(
                    selected = action == current,
                    onClick = { onSelect(action) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    label = {
                        Text(
                            when (action) {
                                EndAction.Stop -> "停止"
                                EndAction.RepeatQueue -> "繰り返す"
                                EndAction.Autoplay -> "似た曲を再生"
                            },
                        )
                    },
                    leadingIcon = {
                        Icon(
                            when (action) {
                                EndAction.Stop -> Icons.Default.Stop
                                EndAction.RepeatQueue -> Icons.Default.Repeat
                                EndAction.Autoplay -> Icons.Default.AutoAwesome
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                )
            }
        }
    }
}

@Composable
fun ErrorBanner(message: String, onDismiss: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(8.dp).clickable(onClick = onDismiss),
    ) {
        Text(
            message,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(12.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
