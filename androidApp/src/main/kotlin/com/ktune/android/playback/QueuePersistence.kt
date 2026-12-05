package com.ktune.android.playback

import androidx.media3.common.Player
import com.ktune.shared.player.QueueStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * アプリを落としても再生キューが残るよう、キューと再生位置を [store] に保存し、起動したときに戻す。
 * キューが変わったとき・曲が変わったとき・止めたとき・再生中は数秒ごとに書く。
 */
class QueuePersistence(
    private val player: Player,
    private val store: QueueStore,
    private val scope: CoroutineScope,
) : Player.Listener {
    private var job: Job? = null

    /** 保存したキューを入れる（再生はしない。再生ボタンで続きから始まる）。 */
    fun restore() {
        val saved = store.load() ?: return
        if (player.mediaItemCount > 0) return
        player.setMediaItems(saved.songs.map { it.toMediaItem() }, saved.index, saved.positionMs)
        if (saved.repeatOne) player.repeatMode = Player.REPEAT_MODE_ONE
    }

    override fun onEvents(player: Player, events: Player.Events) {
        if (events.contains(Player.EVENT_TIMELINE_CHANGED)) saveSongs()
        if (events.containsAny(
                Player.EVENT_TIMELINE_CHANGED,
                Player.EVENT_MEDIA_ITEM_TRANSITION,
                Player.EVENT_POSITION_DISCONTINUITY,
                Player.EVENT_IS_PLAYING_CHANGED,
                Player.EVENT_REPEAT_MODE_CHANGED,
            )
        ) savePosition()
        if (events.contains(Player.EVENT_IS_PLAYING_CHANGED)) updatePeriodicSave()
    }

    /** 今の状態をすぐ書く（サービスを止めるときなど）。 */
    fun saveNow() {
        saveSongs()
        savePosition()
    }

    private fun saveSongs() {
        store.saveSongs((0 until player.mediaItemCount).map { player.getMediaItemAt(it).toSong() })
    }

    private fun savePosition() {
        if (player.mediaItemCount == 0) return
        val position = if (player.playbackState == Player.STATE_ENDED) 0L else player.currentPosition
        store.savePosition(player.currentMediaItemIndex, position, player.repeatMode == Player.REPEAT_MODE_ONE)
    }

    /** 再生中だけ、5秒ごとに再生位置を書く（アプリが強制終了されても、だいたいの位置から続けられる）。 */
    private fun updatePeriodicSave() {
        if (player.isPlaying && job?.isActive != true) {
            job = scope.launch {
                while (isActive) {
                    delay(5_000)
                    savePosition()
                }
            }
        } else if (!player.isPlaying) {
            job?.cancel()
            job = null
        }
    }
}
