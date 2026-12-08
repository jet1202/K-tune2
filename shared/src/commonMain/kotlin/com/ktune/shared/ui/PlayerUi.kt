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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.FilterNone
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ktune.shared.i18n.tr
import com.ktune.shared.lyrics.Lyrics
import com.ktune.shared.model.CommentPage
import com.ktune.shared.model.Song
import com.ktune.shared.network.SmbSongs
import com.ktune.shared.player.EndAction
import com.ktune.shared.player.PlaybackDetails
import com.ktune.shared.player.PlayerController
import com.ktune.shared.player.PlayerState
import com.ktune.shared.player.duplicateIndices
import com.ktune.shared.settings.EqualizerInfo
import com.ktune.shared.settings.Settings
import com.ktune.shared.settings.StreamQuality
import com.ktune.shared.util.runCatchingCancellable
import kotlinx.coroutines.flow.StateFlow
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
                    Icon(Icons.Default.SkipNext, contentDescription = tr("次の曲", "Next"))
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
                Icon(if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = tr("再生/一時停止", "Play/pause"))
            }
        }
    } else {
        FilledIconButton(onClick = controller::togglePlayPause, modifier = Modifier.size(72.dp)) {
            Icon(
                if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = tr("再生/一時停止", "Play/pause"),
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
                IconButton(onClick = onCollapse) { Icon(Icons.Default.KeyboardArrowDown, contentDescription = tr("閉じる", "Close")) }
                Text(
                    when (panel) {
                        NowPlayingPanel.Artwork -> tr("再生中", "Now playing")
                        NowPlayingPanel.Details -> tr("詳細", "Details")
                        NowPlayingPanel.Lyrics -> tr("歌詞", "Lyrics")
                        NowPlayingPanel.Comments -> tr("コメント", "Comments")
                        NowPlayingPanel.Queue -> tr("再生キュー", "Queue")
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
                        else Text(tr("この環境では歌詞を表示できません", "Lyrics aren't available here"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    NowPlayingPanel.Comments ->
                        if (loadComments != null && loadMoreComments != null) CommentsPanel(song.videoId, loadComments, loadMoreComments)
                        else Text(tr("この環境ではコメントを表示できません", "Comments aren't available here"), color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                        Box(Modifier.semantics { contentDescription = tr("${settings.seekBackSeconds}秒戻す", "Back ${settings.seekBackSeconds} seconds") }) { SeekIcon(forward = false, seconds = settings.seekBackSeconds) }
                    }
                }
                IconButton(onClick = controller::previous, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = tr("前の曲", "Previous"), modifier = Modifier.size(36.dp))
                }
                PlayPauseButton(state, controller, small = false)
                IconButton(onClick = controller::next, enabled = state.hasNext, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Default.SkipNext, contentDescription = tr("次の曲", "Next"), modifier = Modifier.size(36.dp))
                }
                if (settings.seekButtons) {
                    IconButton(
                        onClick = { controller.seekTo((state.positionMs + settings.seekForwardSeconds * 1000L).coerceAtMost(state.durationMs)) },
                        enabled = state.durationMs > 0,
                        modifier = Modifier.size(56.dp),
                    ) {
                        Box(Modifier.semantics { contentDescription = tr("${settings.seekForwardSeconds}秒進める", "Forward ${settings.seekForwardSeconds} seconds") }) { SeekIcon(forward = true, seconds = settings.seekForwardSeconds) }
                    }
                }
            }

            // 下部オプション
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                BottomOption(tr("詳細", "Details"), Icons.Outlined.Info, panel == NowPlayingPanel.Details) { toggle(NowPlayingPanel.Details) }
                BottomOption(tr("コメント", "Comments"), Icons.AutoMirrored.Outlined.Comment, panel == NowPlayingPanel.Comments) { toggle(NowPlayingPanel.Comments) }
                BottomOption(tr("再生デバイス", "Output device"), Icons.Default.Speaker, false) {
                    onOutputDevice?.invoke() ?: onMessage(tr("この環境では再生デバイスを選べません", "Can't choose an output device here"))
                }
                BottomOption(tr("歌詞", "Lyrics"), Icons.Default.Lyrics, panel == NowPlayingPanel.Lyrics) { toggle(NowPlayingPanel.Lyrics) }
                BottomOption(tr("再生キュー", "Queue"), Icons.AutoMirrored.Filled.QueueMusic, panel == NowPlayingPanel.Queue) { toggle(NowPlayingPanel.Queue) }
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
        LaunchedEffect(song.videoId) { lyricsState = runCatchingCancellable { loadLyrics(song) } }
    }
    SelectionContainer {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
            DetailsHeader(tr("曲", "Song"))
            InfoLine(tr("タイトル", "Title"), song.title)
            InfoLine(tr("アーティスト", "Artist"), song.artists.ifBlank { tr("不明", "Unknown") })
            song.album?.let { InfoLine(tr("アルバム", "Album"), it) }
            song.durationText?.let { InfoLine(tr("長さ", "Length"), it) }
            val smb = SmbSongs.parse(song.videoId)
            if (smb != null) InfoLine(tr("場所（共有フォルダ）", "Location (shared folder)"), smb.second.replace('/', '\\')) else InfoLine(tr("動画ID", "Video ID"), song.videoId)

            DetailsHeader(tr("音質", "Audio quality"))
            if (details != null) InfoLine(tr("再生元", "Playing from"), if (smb != null) tr("共有フォルダ（SMB）", "Shared folder (SMB)") else if (details.offline) tr("ダウンロードした曲", "Downloaded song") else tr("ストリーミング", "Streaming"))
            if (smb != null) {
                details?.sampleRateHz?.let { InfoLine(tr("サンプルレート", "Sample rate"), formatSampleRate(it)) }
                details?.channelCount?.let { InfoLine(tr("音源のチャンネル", "Source channels"), channelLabel(it)) }
            } else if (stream == null) {
                InfoLine(tr("音源", "Audio"), tr("読み込み中…", "Loading…"))
            } else {
                stream.sourceLabel?.let { InfoLine(tr("取得元", "Source"), it) }
                stream.sourceVideoId?.let { InfoLine(tr("使った動画", "Video used"), tr("$it（同じ曲の別の版）", "$it (another version of the same song)")) }
                InfoLine(tr("音質の設定", "Quality setting"), StreamQuality.entries.firstOrNull { it.name == stream.quality }?.label ?: tr("不明", "Unknown"))
                InfoLine(tr("形式", "Format"), formatName(stream.mimeType, stream.codecs))
                stream.bitrate?.let { InfoLine(tr("ビットレート", "Bitrate"), "${(it + 500) / 1000} kbps") }
                (details.sampleRateHz ?: stream.sampleRate)?.let { InfoLine(tr("サンプルレート", "Sample rate"), formatSampleRate(it)) }
                details.channelCount?.let { InfoLine(tr("音源のチャンネル", "Source channels"), channelLabel(it)) }
                InfoLine(tr("itag / クライアント", "itag / client"), listOfNotNull(stream.itag?.toString(), stream.clientName).joinToString(" / ").ifBlank { tr("不明", "Unknown") })
            }

            DetailsHeader(tr("音量の正規化", "Volume normalization"))
            InfoLine(
                tr("曲の音量（基準との差）", "Song loudness (vs. reference)"),
                when {
                    smb != null -> tr("情報なし（共有フォルダの曲）", "No data (shared folder song)")
                    stream == null -> tr("読み込み中…", "Loading…")
                    stream.loudnessDb == null -> tr("情報なし", "No data")
                    else -> signedDb(stream.loudnessDb)
                },
            )
            InfoLine(
                tr("調整した量", "Adjustment"),
                when {
                    !settings.normalizeVolume -> tr("オフ（調整していません）", "Off (not adjusted)")
                    smb != null -> tr("調整していません（音量の情報なし）", "Not adjusted (no loudness data)")
                    stream == null -> tr("読み込み中…", "Loading…")
                    details.gainDb == null -> tr("調整していません（音量の情報なし）", "Not adjusted (no loudness data)")
                    details.gainLimited -> tr("${signedDb(details.gainDb)}（上限で打ち切り）", "${signedDb(details.gainDb)} (capped at the limit)")
                    else -> signedDb(details.gainDb)
                },
            )
            InfoLine(
                tr("音量の一定化（1曲の中）", "Steady volume (within a song)"),
                when {
                    !settings.stableVolume -> tr("オフ", "Off")
                    details?.stableGainDb == null -> tr("オン", "On")
                    else -> tr("オン（今 ${signedDb(details.stableGainDb)}）", "On (now ${signedDb(details.stableGainDb)})")
                },
            )

            if (loadLyrics != null) {
                DetailsHeader(tr("歌詞", "Lyrics"))
                val result = lyricsState
                val lyrics = result?.getOrNull()
                when {
                    result == null -> InfoLine(tr("取得元", "Source"), tr("読み込み中…", "Loading…"))
                    result.isFailure -> InfoLine(tr("取得元", "Source"), tr("読み込めませんでした", "Couldn't load"))
                    lyrics == null || lyrics.isBlank ->
                        InfoLine(tr("取得元", "Source"), tr("見つかりませんでした（設定の「歌詞の取得元」で有効なものを探しました）", "Not found (searched the sources enabled in \"Lyrics sources\")"))
                    else -> {
                        lyrics.details.forEach { (label, value) -> InfoLine(label, value) }
                        InfoLine(tr("種類", "Type"), if (lyrics.synced) tr("同期歌詞（再生位置に合わせて表示）", "Synced lyrics (follow playback)") else tr("歌詞のみ（再生位置には合わせられません）", "Plain lyrics (can't follow playback)"))
                        InfoLine(tr("行数", "Lines"), tr("${lyrics.lines.count { it.text.isNotBlank() }} 行", "${lyrics.lines.count { it.text.isNotBlank() }} lines"))
                    }
                }
            }

            DetailsHeader(tr("出力", "Output"))
            InfoLine(tr("ステレオ／モノラル", "Stereo / mono"), if (settings.mono) tr("モノラル", "Mono") else tr("ステレオ", "Stereo"))
            InfoLine(tr("バランス", "Balance"), balanceLabel(settings.balance))
            InfoLine(
                tr("イコライザー", "Equalizer"),
                when {
                    equalizer == null -> tr("この端末では使えません", "Not available on this device")
                    !settings.equalizerEnabled -> tr("オフ", "Off")
                    else -> equalizer.presetNames.getOrNull(settings.equalizerPreset)?.let { tr("オン（$it）", "On ($it)") } ?: tr("オン（カスタム）", "On (custom)")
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
    return listOfNotNull(codec, container?.let { tr("（$it）", " ($it)") }).joinToString("").ifBlank { tr("不明", "Unknown") }
}

private fun formatSampleRate(hz: Int): String =
    if (hz % 1000 == 0) "${hz / 1000} kHz" else "${(hz / 100) / 10.0} kHz"

private fun channelLabel(count: Int): String = when (count) {
    1 -> tr("モノラル（1ch）", "Mono (1ch)")
    2 -> tr("ステレオ（2ch）", "Stereo (2ch)")
    else -> "${count}ch"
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
            contentDescription = if (state.repeatOne) tr("1曲リピート（オン）", "Repeat one (on)") else tr("1曲リピート（オフ）", "Repeat one (off)"),
            tint = if (state.repeatOne) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SeekBar(state: PlayerState, controller: PlayerController) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val duration = state.durationMs.coerceAtLeast(1)
    val value = dragging ?: (state.positionMs.toFloat() / duration).coerceIn(0f, 1f)
    ValueSlider(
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
    val duplicateCount = remember(state.queue, state.currentIndex) {
        duplicateIndices(state.queue.map { it.videoId }, state.currentIndex).size
    }
    if (confirmClear) {
        ConfirmDialog(
            title = tr("キューをすべて削除しますか？", "Clear the whole queue?"),
            text = tr("再生中の曲以外の${state.queue.size - 1}曲をキューから削除します。", "This removes ${state.queue.size - 1} songs from the queue, keeping the one that's playing."),
            confirmLabel = tr("削除", "Delete"),
            onConfirm = {
                controller.clearQueue()
                onMessage(tr("キューを削除しました", "Queue cleared"))
            },
            onDismiss = { confirmClear = false },
        )
    }

    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                tr("${state.queue.size}曲", "${state.queue.size} songs"),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                // 英語の「328 songs」が2行に折り返さないようにする
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.weight(1f))
            EndActionMenu(state.endAction, controller::setEndAction)
            RepeatButton(state, controller)
            IconButton(onClick = { controller.shuffleQueue(); onMessage(tr("キューをシャッフルしました", "Queue shuffled")) }) {
                Icon(Icons.Default.Shuffle, contentDescription = tr("すべてシャッフル", "Shuffle all"))
            }
            IconButton(
                onClick = {
                    controller.removeDuplicates()
                    onMessage(tr("重複している${duplicateCount}曲を削除しました", "Removed ${duplicateCount} duplicate songs"))
                },
                enabled = duplicateCount > 0,
            ) {
                Icon(Icons.Default.FilterNone, contentDescription = tr("重複を削除", "Remove duplicates"))
            }
            IconButton(onClick = { confirmClear = true }, enabled = state.queue.size > 1) {
                Icon(Icons.Default.DeleteSweep, contentDescription = tr("キューをすべて削除", "Clear queue"))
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
                            DragHandle(
                                onDragStarted = { dragFrom = index },
                                onDragStopped = {
                                    val from = dragFrom
                                    val to = entries.indexOfFirst { it.key == entry.key }
                                    dragFrom = null
                                    if (from != null && to >= 0 && from != to) controller.moveQueueItem(from, to)
                                },
                                modifier = Modifier.padding(8.dp),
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
                                    Icon(Icons.Default.Close, contentDescription = tr("キューから削除", "Remove from queue"), tint = MaterialTheme.colorScheme.onSurfaceVariant)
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

/** キューの最後の曲が終わったときの動作を選ぶ。キューの上にいつも表示しておき、押すとメニューが開く。 */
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
                tr("キューの最後まで再生したら", "When the queue ends"),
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
    EndAction.Stop -> tr("停止", "Stop")
    EndAction.RepeatQueue -> tr("繰り返す", "Repeat")
    EndAction.Autoplay -> tr("似た曲を再生", "Play similar")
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
