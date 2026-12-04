package com.ktune.shared.player

import com.ktune.shared.model.Song
import kotlinx.coroutines.flow.StateFlow

data class PlayerState(
    val current: Song? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
    val shuffle: Boolean = false,
    val queue: List<Song> = emptyList(),
    val currentIndex: Int = -1,
    val error: String? = null,
)

/** 共通UIから使う再生操作。Androidでは Media3 の MediaController で実装する。 */
interface PlayerController {
    val state: StateFlow<PlayerState>

    fun playQueue(songs: List<Song>, startIndex: Int = 0, shuffle: Boolean = false)
    fun addToQueue(songs: List<Song>)
    fun togglePlayPause()
    fun next()
    fun previous()
    fun seekTo(positionMs: Long)
    fun skipToIndex(index: Int)
    fun setShuffle(enabled: Boolean)
    fun clearError()
}
