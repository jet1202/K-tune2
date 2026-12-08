package com.ktune.android.playback

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.ktune.shared.i18n.tr
import com.ktune.shared.model.Song
import com.ktune.shared.model.SongText
import com.ktune.shared.player.EndAction
import com.ktune.shared.player.PlayerController
import com.ktune.shared.player.PlayerState
import com.ktune.shared.player.duplicateIndices
import com.ktune.shared.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 共通UIの [PlayerController] を、MusicService につながる MediaController で実装する。
 * 「キューの最後まで再生したら」の設定は [AppSettings] に保存し、似た曲の自動追加は MusicService が行う。
 */
class AndroidPlayerController(context: Context, private val settings: AppSettings) : PlayerController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(PlayerState(endAction = settings.state.value.endAction))
    override val state: StateFlow<PlayerState> = _state.asStateFlow()

    private var controller: MediaController? = null
    private var progressJob: Job? = null
    private val pending = mutableListOf<MediaController.() -> Unit>()
    private var lastError: String? = null

    /** 再生キュー。曲の数が多いと作るのに時間がかかるので、キューが変わったときだけ作り直す。 */
    private var queue: List<Song> = emptyList()
    private var queueChanged = true

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (events.contains(Player.EVENT_TIMELINE_CHANGED)) queueChanged = true
            refresh()
        }

        override fun onPlayerError(error: PlaybackException) {
            lastError = tr("再生できませんでした: ${error.cause?.message ?: error.message ?: error.errorCodeName}", "Couldn't play: ${error.cause?.message ?: error.message ?: error.errorCodeName}", "تعذّر التشغيل: ${error.cause?.message ?: error.message ?: error.errorCodeName}", "Ne eblis ludi: ${error.cause?.message ?: error.message ?: error.errorCodeName}")
            refresh()
        }
    }

    init {
        val token = SessionToken(context, ComponentName(context, MusicService::class.java))
        scope.launch {
            val c = MediaController.Builder(context, token).buildAsync().await()
            c.addListener(listener)
            controller = c
            queueChanged = true
            applyRepeatMode(c, repeatOne = c.repeatMode == Player.REPEAT_MODE_ONE)
            pending.forEach { it(c) }
            pending.clear()
            refresh()
        }
        scope.launch { settings.state.collect { refresh() } }
    }

    private fun withController(action: MediaController.() -> Unit) {
        controller?.action() ?: pending.add(action)
    }

    override fun playQueue(songs: List<Song>, startIndex: Int, shuffle: Boolean) {
        if (songs.isEmpty()) return
        lastError = null
        val ordered = if (shuffle) songs.shuffled() else songs
        val start = if (shuffle) 0 else startIndex.coerceIn(songs.indices)
        withController {
            shuffleModeEnabled = false
            setMediaItems(ordered.map { it.toMediaItem() }, start, 0L)
            prepare()
            play()
        }
    }

    override fun playNext(songs: List<Song>) {
        if (songs.isEmpty()) return
        withController {
            if (mediaItemCount == 0) {
                setMediaItems(songs.map { it.toMediaItem() })
                prepare()
                play()
            } else {
                addMediaItems(currentMediaItemIndex + 1, songs.map { it.toMediaItem() })
            }
        }
    }

    override fun addToQueue(songs: List<Song>) {
        if (songs.isEmpty()) return
        withController {
            val wasEmpty = mediaItemCount == 0
            addMediaItems(songs.map { it.toMediaItem() })
            if (wasEmpty) {
                prepare()
                play()
            }
        }
    }

    override fun togglePlayPause() = withController {
        if (playbackState == Player.STATE_IDLE) prepare()
        if (playbackState == Player.STATE_ENDED) seekTo(currentMediaItemIndex, 0L)
        if (isPlaying) pause() else play()
    }

    override fun next() = withController { seekToNextMediaItem() }

    override fun previous() = withController { seekToPrevious() }

    override fun seekTo(positionMs: Long) = withController { seekTo(positionMs) }

    override fun skipToIndex(index: Int) = withController {
        if (index in 0 until mediaItemCount) {
            // 前回のキューを戻した直後は、まだ再生の準備をしていない
            if (playbackState == Player.STATE_IDLE) prepare()
            seekTo(index, 0L)
            play()
        }
    }

    override fun moveQueueItem(from: Int, to: Int) = withController {
        if (from in 0 until mediaItemCount && to in 0 until mediaItemCount && from != to) moveMediaItem(from, to)
    }

    override fun removeQueueItem(index: Int) = withController {
        if (index in 0 until mediaItemCount && index != currentMediaItemIndex) removeMediaItem(index)
    }

    override fun clearQueue() = withController {
        val current = currentMediaItemIndex
        if (mediaItemCount == 0) return@withController
        // 再生中の曲だけを残す
        if (current + 1 < mediaItemCount) removeMediaItems(current + 1, mediaItemCount)
        if (current > 0) removeMediaItems(0, current)
    }

    override fun shuffleQueue() = withController {
        val count = mediaItemCount
        if (count < 2) return@withController
        val current = currentMediaItemIndex
        // 再生中の曲を先頭に移し、残りを並べ替えて入れ直す（再生は止めない）
        if (current != 0) moveMediaItem(current, 0)
        val rest = (1 until count).map { getMediaItemAt(it) }.shuffled()
        removeMediaItems(1, count)
        addMediaItems(rest)
    }

    override fun removeDuplicates() = withController {
        val ids = (0 until mediaItemCount).map { getMediaItemAt(it).mediaId }
        // 後ろから消すと、まだ消していない位置がずれない
        duplicateIndices(ids, currentMediaItemIndex).asReversed().forEach(::removeMediaItem)
    }

    override fun setRepeatOne(enabled: Boolean) = withController { applyRepeatMode(this, enabled) }

    override fun setEndAction(action: EndAction) {
        settings.setEndAction(action)
        withController { applyRepeatMode(this, repeatOne = repeatMode == Player.REPEAT_MODE_ONE) }
    }

    /** 1曲リピートと「キューを繰り返す」を、Media3 のリピートモードに対応させる。 */
    private fun applyRepeatMode(c: MediaController, repeatOne: Boolean) {
        c.repeatMode = when {
            repeatOne -> Player.REPEAT_MODE_ONE
            settings.state.value.endAction == EndAction.RepeatQueue -> Player.REPEAT_MODE_ALL
            else -> Player.REPEAT_MODE_OFF
        }
    }

    override fun clearError() {
        lastError = null
        refresh()
    }

    private fun refresh() {
        val c = controller ?: run {
            _state.value = _state.value.copy(endAction = settings.state.value.endAction)
            return
        }
        if (queueChanged) {
            queue = (0 until c.mediaItemCount).map { c.getMediaItemAt(it).toSong() }
            queueChanged = false
        }
        val current = c.currentMediaItem?.toSong()
        _state.value = PlayerState(
            current = current,
            isPlaying = c.isPlaying,
            isBuffering = c.playbackState == Player.STATE_BUFFERING,
            positionMs = c.currentPosition.coerceAtLeast(0),
            // 前回のキューを戻した直後など、まだ読み込んでいない曲は一覧の長さを出す
            durationMs = c.duration.takeIf { it > 0 }
                ?: SongText.parseDurationSec(current?.durationText)?.let { it * 1000L } ?: 0,
            hasNext = c.hasNextMediaItem(),
            hasPrevious = c.hasPreviousMediaItem(),
            queue = queue,
            currentIndex = c.currentMediaItemIndex,
            repeatOne = c.repeatMode == Player.REPEAT_MODE_ONE,
            endAction = settings.state.value.endAction,
            error = lastError,
        )
        updateProgressPolling(c.isPlaying)
    }

    /** 再生中だけ、0.5秒ごとに再生位置を更新する。 */
    private fun updateProgressPolling(playing: Boolean) {
        if (playing && progressJob?.isActive != true) {
            progressJob = scope.launch {
                while (isActive) {
                    controller?.let { c ->
                        _state.value = _state.value.copy(
                            positionMs = c.currentPosition.coerceAtLeast(0),
                            durationMs = c.duration.takeIf { it > 0 } ?: _state.value.durationMs,
                        )
                    }
                    delay(500)
                }
            }
        } else if (!playing) {
            progressJob?.cancel()
            progressJob = null
        }
    }

    fun release() {
        controller?.removeListener(listener)
        controller?.release()
        controller = null
        scope.cancel()
    }
}
