package com.ktune.android.playback

import android.content.ComponentName
import android.content.Context
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.ktune.shared.model.Song
import com.ktune.shared.player.PlayerController
import com.ktune.shared.player.PlayerState
import com.ktune.shared.youtube.thumbnailUrl as sizedThumbnailUrl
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
import kotlin.random.Random

/** 共通UIの [PlayerController] を、MusicService につながる MediaController で実装する。 */
class AndroidPlayerController(context: Context) : PlayerController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = _state.asStateFlow()

    private var controller: MediaController? = null
    private var progressJob: Job? = null
    private var pending: (MediaController.() -> Unit)? = null
    private var lastError: String? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = refresh()

        override fun onPlayerError(error: PlaybackException) {
            lastError = "再生できませんでした: ${error.cause?.message ?: error.message ?: error.errorCodeName}"
            refresh()
        }
    }

    init {
        val token = SessionToken(context, ComponentName(context, MusicService::class.java))
        scope.launch {
            val c = MediaController.Builder(context, token).buildAsync().await()
            c.addListener(listener)
            controller = c
            pending?.invoke(c)
            pending = null
            refresh()
        }
    }

    private fun withController(action: MediaController.() -> Unit) {
        controller?.action() ?: run { pending = action }
    }

    override fun playQueue(songs: List<Song>, startIndex: Int, shuffle: Boolean) {
        if (songs.isEmpty()) return
        lastError = null
        withController {
            val start = if (shuffle) Random.nextInt(songs.size) else startIndex.coerceIn(songs.indices)
            shuffleModeEnabled = shuffle
            setMediaItems(songs.map { it.toMediaItem() }, start, 0L)
            prepare()
            play()
        }
    }

    override fun addToQueue(songs: List<Song>) {
        if (songs.isEmpty()) return
        withController { addMediaItems(songs.map { it.toMediaItem() }) }
    }

    override fun togglePlayPause() = withController {
        if (playbackState == Player.STATE_IDLE) prepare()
        if (isPlaying) pause() else play()
    }

    override fun next() = withController { seekToNextMediaItem() }

    override fun previous() = withController { seekToPrevious() }

    override fun seekTo(positionMs: Long) = withController { seekTo(positionMs) }

    override fun skipToIndex(index: Int) = withController {
        if (index in 0 until mediaItemCount) {
            seekTo(index, 0L)
            play()
        }
    }

    override fun setShuffle(enabled: Boolean) = withController { shuffleModeEnabled = enabled }

    override fun clearError() {
        lastError = null
        refresh()
    }

    private fun refresh() {
        val c = controller ?: return
        val queue = (0 until c.mediaItemCount).map { c.getMediaItemAt(it).toSong() }
        _state.value = PlayerState(
            current = c.currentMediaItem?.toSong(),
            isPlaying = c.isPlaying,
            isBuffering = c.playbackState == Player.STATE_BUFFERING,
            positionMs = c.currentPosition.coerceAtLeast(0),
            durationMs = c.duration.takeIf { it > 0 } ?: 0,
            hasNext = c.hasNextMediaItem(),
            hasPrevious = c.hasPreviousMediaItem(),
            shuffle = c.shuffleModeEnabled,
            queue = queue,
            currentIndex = c.currentMediaItemIndex,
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

private const val EXTRA_DURATION = "ktune.duration"

private fun Song.toMediaItem(): MediaItem =
    MediaItem.Builder()
        .setMediaId(videoId)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artists)
                .setAlbumTitle(album)
                .setArtworkUri(sizedThumbnailUrl(thumbnailUrl, 544)?.toUri())
                .setExtras(android.os.Bundle().apply { putString(EXTRA_DURATION, durationText) })
                .build(),
        )
        .build()
        .withPlaybackUri()

private fun MediaItem.toSong(): Song =
    Song(
        videoId = mediaId,
        title = mediaMetadata.title?.toString().orEmpty(),
        artists = mediaMetadata.artist?.toString().orEmpty(),
        album = mediaMetadata.albumTitle?.toString(),
        durationText = mediaMetadata.extras?.getString(EXTRA_DURATION),
        thumbnailUrl = mediaMetadata.artworkUri?.toString(),
    )
