package com.ktune.desktop.playback

import com.ktune.desktop.download.DesktopDownloads
import com.ktune.desktop.smb.SmbByteSource
import com.ktune.desktop.smb.SmbShares
import com.ktune.shared.model.ResolvedStream
import com.ktune.shared.model.Song
import com.ktune.shared.model.SongText
import com.ktune.shared.network.SmbSongs
import com.ktune.shared.player.EndAction
import com.ktune.shared.player.Normalization
import com.ktune.shared.player.PlaybackDetails
import com.ktune.shared.player.PlayerController
import com.ktune.shared.player.PlayerState
import com.ktune.shared.player.duplicateIndices
import com.ktune.shared.settings.AppSettings
import com.ktune.shared.storage.KeyValueStore
import com.ktune.shared.util.runCatchingCancellable
import com.ktune.shared.youtube.YouTubeMusic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.swing.Swing

/**
 * PC 版の [PlayerController]。再生キューを自分で持ち、音は [AudioEngine] で鳴らす。
 * 動きは Android 版（Media3）に合わせている：
 * 前の曲は再生位置が3秒を過ぎていれば曲の頭へ戻る、キューの最後で「似た曲を続けて再生」なら似た曲を足す、など。
 * 状態の変更はすべて画面のスレッド（Swing）で行う。
 */
class DesktopPlayerController(
    private val youTube: YouTubeMusic,
    private val settings: AppSettings,
    private val downloads: DesktopDownloads,
    private val smbShares: SmbShares,
    private val prefs: KeyValueStore,
) : PlayerController, AudioEngine.Listener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Swing)
    private val engine = AudioEngine(this)

    private val _state = MutableStateFlow(PlayerState(endAction = settings.state.value.endAction))
    override val state: StateFlow<PlayerState> = _state.asStateFlow()

    /** 再生中の曲の音声の情報（「詳細」に出す）。 */
    val details = MutableStateFlow<PlaybackDetails?>(null)

    private var queue: List<Song> = emptyList()
    private var index = -1
    private var repeatOne = false
    private var lastError: String? = null
    private var token = 0L
    /** 再生中だけ動かす、再生位置などを定期的に更新する処理。 */
    private var ticker: Job? = null
    private var autoplayFor: String? = null
    /** 最後の曲を再生し終えて止まっている。 */
    private var ended = false
    /** 今の曲の読み込みか再生に失敗して止まっている（再生ボタンで読み込み直す）。 */
    private var failed = false

    /** 出力先の名前。null なら OS の標準。 */
    var outputDevice: String? = prefs.getString(KEY_DEVICE)
        set(value) {
            field = value
            prefs.putString(KEY_DEVICE, value)
            engine.setDevice(value)
        }

    init {
        engine.setDevice(outputDevice)
        scope.launch {
            settings.state.collect { s ->
                engine.gain.enabled = s.normalizeVolume
                engine.gain.stable = s.stableVolume
                engine.gain.stableAmount = s.stableVolumeStrength
                engine.mixer.mono = s.mono
                engine.mixer.balance = s.balance
                engine.equalizer.set(s.equalizerEnabled, s.equalizerLevels)
                updateDetailsGain()
                refresh()
            }
        }
    }

    // ---------- 操作 ----------

    override fun playQueue(songs: List<Song>, startIndex: Int, shuffle: Boolean) {
        if (songs.isEmpty()) return
        lastError = null
        queue = if (shuffle) songs.shuffled() else songs
        startAt(if (shuffle) 0 else startIndex.coerceIn(songs.indices), play = true)
    }

    override fun playNext(songs: List<Song>) {
        if (songs.isEmpty()) return
        if (queue.isEmpty()) {
            queue = songs
            startAt(0, play = true)
        } else {
            queue = queue.toMutableList().apply { addAll(index + 1, songs) }
            changedQueue()
        }
    }

    override fun addToQueue(songs: List<Song>) {
        if (songs.isEmpty()) return
        val wasEmpty = queue.isEmpty()
        queue = queue + songs
        if (wasEmpty) startAt(0, play = true) else changedQueue()
    }

    override fun togglePlayPause() {
        if (index !in queue.indices) return
        when {
            ended -> startAt(index, play = true)
            engine.isPlaying -> engine.pause()
            failed -> startAt(index, play = true, startMs = _state.value.positionMs)
            else -> engine.play()
        }
    }

    override fun next() {
        when {
            index + 1 < queue.size -> startAt(index + 1, play = true)
            repeatAll() && queue.isNotEmpty() -> startAt(0, play = true)
        }
    }

    override fun previous() {
        if (index !in queue.indices) return
        when {
            engine.positionMs > MAX_SEEK_TO_PREVIOUS_MS -> seekTo(0)
            index > 0 -> startAt(index - 1, play = true)
            repeatAll() -> startAt(queue.lastIndex, play = true)
            else -> seekTo(0)
        }
    }

    override fun seekTo(positionMs: Long) {
        if (index !in queue.indices) return
        if (ended) {
            startAt(index, play = false, startMs = positionMs)
            return
        }
        engine.seekTo(positionMs)
        _state.update { it.copy(positionMs = positionMs) }
    }

    override fun skipToIndex(index: Int) {
        if (index in queue.indices) startAt(index, play = true)
    }

    override fun moveQueueItem(from: Int, to: Int) {
        if (from !in queue.indices || to !in queue.indices || from == to) return
        val list = queue.toMutableList()
        list.add(to, list.removeAt(from))
        index = when (index) {
            from -> to
            in minOf(from, to)..maxOf(from, to) -> if (from < to) index - 1 else index + 1
            else -> index
        }
        queue = list
        changedQueue()
    }

    override fun removeQueueItem(index: Int) {
        if (index !in queue.indices || index == this.index) return
        queue = queue.toMutableList().apply { removeAt(index) }
        if (index < this.index) this.index--
        changedQueue()
    }

    override fun clearQueue() {
        if (index !in queue.indices) return
        queue = listOf(queue[index])
        index = 0
        changedQueue()
    }

    override fun shuffleQueue() {
        if (queue.size < 2 || index !in queue.indices) return
        val current = queue[index]
        queue = listOf(current) + queue.filterIndexed { i, _ -> i != index }.shuffled()
        index = 0
        changedQueue()
    }

    override fun removeDuplicates() {
        val remove = duplicateIndices(queue.map { it.videoId }, index).toHashSet()
        if (remove.isEmpty()) return
        index -= remove.count { it < index }
        queue = queue.filterIndexed { i, _ -> i !in remove }
        changedQueue()
    }

    override fun setRepeatOne(enabled: Boolean) {
        repeatOne = enabled
        refresh()
    }

    override fun setEndAction(action: EndAction) {
        settings.setEndAction(action)
        refresh()
        maybeExtend()
    }

    override fun clearError() {
        lastError = null
        refresh()
    }

    fun release() {
        engine.shutdown()
    }

    // ---------- 曲の読み込み ----------

    private fun startAt(newIndex: Int, play: Boolean, startMs: Long = 0) {
        index = newIndex
        ended = false
        failed = false
        val song = queue[newIndex]
        val myToken = ++token
        details.value = PlaybackDetails(song.videoId, offline = downloads.isDownloaded(song.videoId))
        var stream: ResolvedStream? = null
        engine.load(
            TrackRequest(
                token = myToken,
                startMs = startMs,
                playWhenReady = play,
                gainDb = { Normalization.of(true, stream?.loudnessDb).gainDb },
                open = {
                    openSource(song) { resolved ->
                        stream = resolved
                        scope.launch { if (myToken == token) onStream(song.videoId, resolved) }
                    }
                },
            ),
        )
        _state.update { it.copy(positionMs = startMs, durationMs = song.durationMs()) }
        changedQueue()
        preloadNext()
    }

    /** 曲の音声を開く（再生用とは別のスレッドで呼ばれる）。 */
    private fun openSource(song: Song, onStream: (ResolvedStream) -> Unit): ByteSource {
        val id = song.videoId
        SmbSongs.parse(id)?.let { (serverId, path) ->
            return SmbByteSource(smbShares.openFile(serverId, path))
        }
        if (downloads.isDownloaded(id)) {
            downloads.storedStream(id)?.let(onStream)
            return FileByteSource(downloads.fileOf(id))
        }
        youTube.rememberSong(song)
        val stream = runBlocking { youTube.resolveStream(id) }
        onStream(stream)
        return HttpByteSource(stream) {
            youTube.invalidateStream(id)
            youTube.resolveStream(id).also(onStream)
        }
    }

    private fun onStream(videoId: String, stream: ResolvedStream) {
        details.update { d ->
            (d?.takeIf { it.videoId == videoId } ?: PlaybackDetails(videoId)).copy(stream = stream)
        }
        updateDetailsGain()
    }

    private fun updateDetailsGain() {
        val d = details.value ?: return
        val result = Normalization.of(settings.state.value.normalizeVolume, d.stream?.loudnessDb)
        details.value = d.copy(gainDb = result.gainDb, gainLimited = result.limited)
    }

    /** 次の曲の再生URLを先に取得しておく。曲送りがすぐ終わる。 */
    private fun preloadNext() {
        val next = queue.getOrNull(index + 1) ?: return
        val id = next.videoId
        if (!downloads.isDownloaded(id) && !SmbSongs.isSmb(id)) {
            youTube.rememberSong(next)
            youTube.preload(id)
        }
    }

    // ---------- 再生部分からの知らせ（再生用のスレッドから届く） ----------

    override fun onStateChanged(token: Long) {
        scope.launch { if (token == this@DesktopPlayerController.token) refresh() }
    }

    override fun onFormat(token: Long, channels: Int, sampleRate: Int) {
        scope.launch {
            if (token != this@DesktopPlayerController.token) return@launch
            details.update { it?.copy(channelCount = channels, sampleRateHz = sampleRate) }
            refresh()
        }
    }

    override fun onEnded(token: Long) {
        scope.launch {
            if (token != this@DesktopPlayerController.token) return@launch
            when {
                repeatOne -> startAt(index, play = true)
                index + 1 < queue.size -> startAt(index + 1, play = true)
                repeatAll() -> startAt(0, play = true)
                settings.state.value.endAction == EndAction.Autoplay -> {
                    ended = true
                    autoplayFor = null
                    refresh()
                    maybeExtend(playWhenAdded = true)
                }
                else -> {
                    ended = true
                    refresh()
                }
            }
        }
    }

    override fun onError(token: Long, error: Throwable) {
        scope.launch {
            if (token != this@DesktopPlayerController.token) return@launch
            failed = true
            lastError = "再生できませんでした: ${error.cause?.message ?: error.message ?: error.javaClass.simpleName}"
            refresh()
        }
    }

    // ---------- 似た曲を続けて再生 ----------

    /**
     * キューの最後の曲になったら、その曲のラジオから似た曲をキューに足す（Android 版と同じ）。
     * [playWhenAdded] なら、足したあとに次の曲を再生する（最後の曲を再生し終えていたとき）。
     */
    private fun maybeExtend(playWhenAdded: Boolean = false) {
        if (settings.state.value.endAction != EndAction.Autoplay || repeatOne) return
        if (queue.isEmpty() || index != queue.lastIndex) return
        val seed = queue[index].videoId.takeUnless { SmbSongs.isSmb(it) } ?: return
        if (autoplayFor == seed) return
        autoplayFor = seed
        scope.launch {
            val radio = runCatchingCancellable { youTube.radio(seed) }.getOrNull() ?: run { autoplayFor = null; return@launch }
            val queued = queue.mapTo(HashSet()) { it.videoId }
            val songs = radio.filterNot { it.videoId in queued }
            if (songs.isEmpty()) return@launch
            queue = queue + songs
            if (ended || playWhenAdded) startAt(index + 1, play = true) else changedQueue()
        }
    }

    // ---------- 状態 ----------

    private fun repeatAll() = !repeatOne && settings.state.value.endAction == EndAction.RepeatQueue

    private fun changedQueue() {
        refresh()
        maybeExtend()
    }

    private fun refresh() {
        val current = queue.getOrNull(index)
        val playing = engine.isPlaying && !ended
        _state.value = PlayerState(
            current = current,
            isPlaying = playing,
            isBuffering = engine.isBuffering,
            positionMs = if (ended) engine.durationMs.takeIf { it > 0 } ?: _state.value.positionMs else engine.positionMs,
            durationMs = engine.durationMs.takeIf { it > 0 } ?: current?.durationMs() ?: 0,
            hasNext = index + 1 < queue.size || (repeatAll() && queue.isNotEmpty()),
            hasPrevious = index > 0 || (repeatAll() && queue.isNotEmpty()),
            queue = queue,
            currentIndex = index,
            repeatOne = repeatOne,
            endAction = settings.state.value.endAction,
            error = lastError,
        )
        updateTicker(playing)
    }

    /**
     * 再生中だけ、0.5秒ごとに再生位置と「音量を一定にする」の量を更新する。
     * 値が変わらなければ状態を作り直さない（画面の描き直しを減らす）。
     */
    private fun updateTicker(playing: Boolean) {
        if (playing) {
            if (ticker?.isActive != true) {
                ticker = scope.launch {
                    while (isActive) {
                        tick()
                        delay(TICK_MS)
                    }
                }
            }
        } else {
            ticker?.cancel()
            ticker = null
            publishStableGain()
        }
    }

    private fun tick() {
        val position = engine.positionMs
        val duration = engine.durationMs
        val buffering = engine.isBuffering
        _state.update {
            val newDuration = duration.takeIf { d -> d > 0 } ?: it.durationMs
            if (it.positionMs == position && it.durationMs == newDuration && it.isBuffering == buffering) it
            else it.copy(positionMs = position, durationMs = newDuration, isBuffering = buffering)
        }
        publishStableGain()
    }

    /** 「音量を一定にする」で今かけている量を「詳細」に出す（オフなら消す）。 */
    private fun publishStableGain() {
        val now = engine.gain.stableGainDb?.toDouble()
        details.update { d -> if (d == null || d.stableGainDb == now) d else d.copy(stableGainDb = now) }
    }

    private companion object {
        const val KEY_DEVICE = "output_device"
        const val TICK_MS = 500L

        /** これより後ろで「前の曲」を押したら、曲の頭に戻る（Media3 と同じ）。 */
        const val MAX_SEEK_TO_PREVIOUS_MS = 3000L
    }
}

/** 曲の長さ（"3:45" などから）。分からなければ 0。 */
private fun Song.durationMs(): Long = SongText.parseDurationSec(durationText)?.let { it * 1000L } ?: 0L
