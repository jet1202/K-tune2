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
import androidx.compose.material3.SliderDefaults
import androidx.compose.ui.graphics.takeOrElse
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
import com.ktune.shared.model.CommentPage
import com.ktune.shared.lyrics.Lyrics
import com.ktune.shared.network.SmbSongs
import androidx.compose.material.icons.automirrored.outlined.Comment
import com.ktune.shared.player.EndAction
import com.ktune.shared.player.PlayerController
import com.ktune.shared.player.PlayerState
import com.ktune.shared.player.PlaybackDetails
import com.ktune.shared.settings.EqualizerInfo
import com.ktune.shared.settings.Settings
import com.ktune.shared.settings.StreamQuality
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.RadioButton
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.outlined.Info
import androidx.compose.runtime.collectAsState
import kotlin.math.roundToInt
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** 画面下に出る小さなプレイヤー。 */
@Composable
fun MiniPlayer(state: PlayerState, controller: PlayerController, onExpand: () -> Unit) {
    val song = state.current ?: return
    Surface(tonalElevation = 6.dp, modifier = Modifier.fillMaxWidth()) {
        Column {
            val progress = if (state.durationMs > 0) state.positionMs.toFloat() / state.durationMs else 0f
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = LocalSeekBarColor.current.takeOrElse { MaterialTheme.colorScheme.primary },
            )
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

private enum class NowPlayingPanel { Artwork, Details, Lyrics, Comments, Queue }

/** 全画面の「再生中」画面。 */
@Composable
fun NowPlayingScreen(
    state: PlayerState,
    controller: PlayerController,
    onCollapse: () -> Unit,
    onOutputDevice: (() -> Unit)?,
    onMessage: (String) -> Unit,
    settings: Settings = Settings(),
    details: StateFlow<PlaybackDetails?>? = null,
    equalizer: EqualizerInfo? = null,
    loadLyrics: (suspend (Song) -> Lyrics?)? = null,
    loadComments: (suspend (String) -> CommentPage)? = null,
    loadMoreComments: (suspend (String) -> CommentPage)? = null,
) {
    val song = state.current ?: return
    var panel by remember { mutableStateOf(NowPlayingPanel.Artwork) }
    fun toggle(p: NowPlayingPanel) {
        panel = if (panel == p) NowPlayingPanel.Artwork else p
    }

    Surface(Modifier.fillMaxSize().swipeDownToClose(onCollapse)) {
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
                        NowPlayingPanel.Details -> "詳細"
                        NowPlayingPanel.Lyrics -> "歌詞"
                        NowPlayingPanel.Comments -> "コメント"
                        NowPlayingPanel.Queue -> "再生キュー"
                    },
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                when (panel) {
                    NowPlayingPanel.Queue -> QueuePanel(state, controller, onMessage)
                    NowPlayingPanel.Details -> {
                        val d = details?.collectAsState()?.value
                        DetailsPanel(song, d?.takeIf { it.videoId == song.videoId }, settings, equalizer, loadLyrics)
                    }
                    NowPlayingPanel.Lyrics ->
                        if (loadLyrics != null) LyricsPanel(song, state.positionMs, controller::seekTo, loadLyrics)
                        else Text("この環境では歌詞を表示できません", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    NowPlayingPanel.Comments ->
                        if (loadComments != null && loadMoreComments != null) CommentsPanel(song.videoId, loadComments, loadMoreComments)
                        else Text("この環境ではコメントを表示できません", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                if (settings.seekButtons) {
                    IconButton(
                        onClick = { controller.seekTo((state.positionMs - settings.seekBackSeconds * 1000L).coerceAtLeast(0)) },
                        enabled = state.durationMs > 0,
                        modifier = Modifier.size(56.dp),
                    ) {
                        Box(Modifier.semantics { contentDescription = "${settings.seekBackSeconds}秒戻す" }) { SeekIcon(forward = false, seconds = settings.seekBackSeconds) }
                    }
                }
                IconButton(onClick = controller::previous, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "前の曲", modifier = Modifier.size(36.dp))
                }
                PlayPauseButton(state, controller, small = false)
                IconButton(onClick = controller::next, enabled = state.hasNext, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Default.SkipNext, contentDescription = "次の曲", modifier = Modifier.size(36.dp))
                }
                if (settings.seekButtons) {
                    IconButton(
                        onClick = { controller.seekTo((state.positionMs + settings.seekForwardSeconds * 1000L).coerceAtMost(state.durationMs)) },
                        enabled = state.durationMs > 0,
                        modifier = Modifier.size(56.dp),
                    ) {
                        Box(Modifier.semantics { contentDescription = "${settings.seekForwardSeconds}秒進める" }) { SeekIcon(forward = true, seconds = settings.seekForwardSeconds) }
                    }
                }
            }

            // 下部オプション
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                BottomOption("詳細", Icons.Outlined.Info, panel == NowPlayingPanel.Details) { toggle(NowPlayingPanel.Details) }
                BottomOption("コメント", Icons.AutoMirrored.Outlined.Comment, panel == NowPlayingPanel.Comments) { toggle(NowPlayingPanel.Comments) }
                BottomOption("再生デバイス", Icons.Default.Speaker, false) {
                    onOutputDevice?.invoke() ?: onMessage("この環境では再生デバイスを選べません")
                }
                BottomOption("歌詞", Icons.Default.Lyrics, panel == NowPlayingPanel.Lyrics) { toggle(NowPlayingPanel.Lyrics) }
                BottomOption("再生キュー", Icons.AutoMirrored.Filled.QueueMusic, panel == NowPlayingPanel.Queue) { toggle(NowPlayingPanel.Queue) }
            }
        }
    }
}

/** 「詳細」：曲の情報と、音質・正規化・出力など再生中の音声の情報。 */
@Composable
private fun DetailsPanel(
    song: Song,
    details: PlaybackDetails?,
    settings: Settings,
    equalizer: EqualizerInfo?,
    loadLyrics: (suspend (Song) -> Lyrics?)?,
) {
    val stream = details?.stream
    // 歌詞は一度読み込むと覚えているので、「歌詞」を開いたことがあれば通信しない
    var lyricsState by remember(song.videoId) { mutableStateOf<Result<Lyrics?>?>(null) }
    if (loadLyrics != null) {
        LaunchedEffect(song.videoId) { lyricsState = runCatching { loadLyrics(song) } }
    }
    SelectionContainer {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
            DetailsHeader("曲")
            InfoLine("タイトル", song.title)
            InfoLine("アーティスト", song.artists.ifBlank { "不明" })
            song.album?.let { InfoLine("アルバム", it) }
            song.durationText?.let { InfoLine("長さ", it) }
            val smb = SmbSongs.parse(song.videoId)
            if (smb != null) InfoLine("場所（共有フォルダ）", smb.second.replace('/', '\\')) else InfoLine("動画ID", song.videoId)

            DetailsHeader("音質")
            if (details != null) InfoLine("再生元", if (smb != null) "共有フォルダ（SMB）" else if (details.offline) "ダウンロードした曲" else "ストリーミング")
            if (smb != null) {
                details?.sampleRateHz?.let { InfoLine("サンプルレート", formatSampleRate(it)) }
                details?.channelCount?.let { InfoLine("音源のチャンネル", channelLabel(it)) }
            } else if (stream == null) {
                InfoLine("音源", "読み込み中…")
            } else {
                stream.sourceLabel?.let { InfoLine("取得元", it) }
                stream.sourceVideoId?.let { InfoLine("使った動画", "$it（同じ曲の別の版）") }
                InfoLine("音質の設定", StreamQuality.entries.firstOrNull { it.name == stream.quality }?.label ?: "不明")
                InfoLine("形式", formatName(stream.mimeType, stream.codecs))
                stream.bitrate?.let { InfoLine("ビットレート", "${(it + 500) / 1000} kbps") }
                (details.sampleRateHz ?: stream.sampleRate)?.let { InfoLine("サンプルレート", formatSampleRate(it)) }
                details.channelCount?.let { InfoLine("音源のチャンネル", channelLabel(it)) }
                InfoLine("itag / クライアント", listOfNotNull(stream.itag?.toString(), stream.clientName).joinToString(" / ").ifBlank { "不明" })
            }

            DetailsHeader("音量の正規化")
            InfoLine(
                "曲の音量（基準との差）",
                when {
                    smb != null -> "情報なし（共有フォルダの曲）"
                    stream == null -> "読み込み中…"
                    stream.loudnessDb == null -> "情報なし"
                    else -> signedDb(stream.loudnessDb)
                },
            )
            InfoLine(
                "調整した量",
                when {
                    !settings.normalizeVolume -> "オフ（調整していません）"
                    smb != null -> "調整していません（音量の情報なし）"
                    stream == null -> "読み込み中…"
                    details.gainDb == null -> "調整していません（音量の情報なし）"
                    details.gainLimited -> "${signedDb(details.gainDb)}（上限で打ち切り）"
                    else -> signedDb(details.gainDb)
                },
            )
            InfoLine(
                "音量の一定化（1曲の中）",
                when {
                    !settings.stableVolume -> "オフ"
                    details?.stableGainDb == null -> "オン"
                    else -> "オン（今 ${signedDb(details.stableGainDb)}）"
                },
            )

            if (loadLyrics != null) {
                DetailsHeader("歌詞")
                val result = lyricsState
                val lyrics = result?.getOrNull()
                when {
                    result == null -> InfoLine("取得元", "読み込み中…")
                    result.isFailure -> InfoLine("取得元", "読み込めませんでした")
                    lyrics == null || lyrics.lines.all { it.text.isBlank() } ->
                        InfoLine("取得元", "見つかりませんでした（設定の「歌詞の取得元」で有効なものを探しました）")
                    else -> {
                        lyrics.details.forEach { (label, value) -> InfoLine(label, value) }
                        InfoLine("種類", if (lyrics.synced) "同期歌詞（再生位置に合わせて表示）" else "歌詞のみ（再生位置には合わせられません）")
                        InfoLine("行数", "${lyrics.lines.count { it.text.isNotBlank() }} 行")
                    }
                }
            }

            DetailsHeader("出力")
            InfoLine("ステレオ／モノラル", if (settings.mono) "モノラル" else "ステレオ")
            InfoLine("バランス", balanceLabel(settings.balance))
            InfoLine(
                "イコライザー",
                when {
                    equalizer == null -> "この端末では使えません"
                    !settings.equalizerEnabled -> "オフ"
                    else -> equalizer.presetNames.getOrNull(settings.equalizerPreset)?.let { "オン（$it）" } ?: "オン（カスタム）"
                },
            )
        }
    }
}

@Composable
private fun DetailsHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
    )
}

private fun formatName(mimeType: String?, codecs: String?): String {
    val container = mimeType?.substringAfter('/')?.substringBefore(';')?.uppercase()
    val codec = (codecs ?: mimeType?.substringAfter("codecs=\"", "")?.substringBefore('"'))
        ?.takeIf { it.isNotBlank() }
        ?.let { c ->
            when {
                c.startsWith("opus") -> "Opus"
                c.startsWith("mp4a") -> "AAC"
                c.startsWith("vorbis") -> "Vorbis"
                else -> c
            }
        }
    return listOfNotNull(codec, container?.let { "（$it）" }).joinToString("").ifBlank { "不明" }
}

private fun formatSampleRate(hz: Int): String =
    if (hz % 1000 == 0) "${hz / 1000} kHz" else "${(hz / 100) / 10.0} kHz"

private fun channelLabel(count: Int): String = when (count) {
    1 -> "モノラル（1ch）"
    2 -> "ステレオ（2ch）"
    else -> "${count}ch"
}

private fun signedDb(db: Double): String {
    val rounded = (kotlin.math.abs(db) * 10).roundToInt() / 10.0
    return when {
        rounded == 0.0 -> "0 dB"
        db > 0 -> "+$rounded dB"
        else -> "−$rounded dB"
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
    IconButton(onClick = { controller.setRepeatOne(!state.repeatOne) }) {
        Icon(
            Icons.Default.RepeatOne,
            contentDescription = if (state.repeatOne) "1曲リピート（オン）" else "1曲リピート（オフ）",
            tint = if (state.repeatOne) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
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
        colors = LocalSeekBarColor.current.takeOrElse { MaterialTheme.colorScheme.primary }.let { c ->
            SliderDefaults.colors(thumbColor = c, activeTrackColor = c, inactiveTrackColor = c.copy(alpha = 0.24f))
        },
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
            EndActionMenu(state.endAction, controller::setEndAction)
            RepeatButton(state, controller)
            IconButton(onClick = { controller.shuffleQueue(); onMessage("キューをシャッフルしました") }) {
                Icon(Icons.Default.Shuffle, contentDescription = "すべてシャッフル")
            }
            IconButton(onClick = { confirmClear = true }, enabled = state.queue.size > 1) {
                Icon(Icons.Default.DeleteSweep, contentDescription = "キューをすべて削除")
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            // 勢いよくスクロールしても、再生中の曲がいちばん上に来たところで一度止まる
            flingBehavior = rememberStopAtItemFling(listState, state.currentIndex),
        ) {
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
/** キューの最後の曲が終わったときの動作を選ぶ。押すとメニューが開く。 */
@Composable
private fun EndActionMenu(current: EndAction, onSelect: (EndAction) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) {
            Icon(endActionIcon(current), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(endActionShortLabel(current), style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Text(
                "キューの最後まで再生したら",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
            EndAction.entries.forEach { action ->
                DropdownMenuItem(
                    text = { Text(action.label) },
                    leadingIcon = { Icon(endActionIcon(action), contentDescription = null) },
                    trailingIcon = { RadioButton(selected = action == current, onClick = null) },
                    onClick = { open = false; onSelect(action) },
                )
            }
        }
    }
}

private fun endActionIcon(action: EndAction): ImageVector = when (action) {
    EndAction.Stop -> Icons.Default.Stop
    EndAction.RepeatQueue -> Icons.Default.Repeat
    EndAction.Autoplay -> Icons.Default.AutoAwesome
}

private fun endActionShortLabel(action: EndAction): String = when (action) {
    EndAction.Stop -> "停止"
    EndAction.RepeatQueue -> "繰り返す"
    EndAction.Autoplay -> "似た曲を再生"
}

/** 巻き戻し・早送りのアイコン。円い矢印の中に秒数を書く。 */
@Composable
private fun SeekIcon(forward: Boolean, seconds: Int) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(36.dp)) {
        Icon(
            Icons.Default.Replay,
            contentDescription = null,
            modifier = Modifier.fillMaxSize().graphicsLayer { if (forward) scaleX = -1f },
        )
        Text(
            seconds.toString(),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 4.dp),
        )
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
