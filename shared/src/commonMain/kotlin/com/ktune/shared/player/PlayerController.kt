package com.ktune.shared.player

import com.ktune.shared.i18n.Tr
import com.ktune.shared.i18n.tr
import com.ktune.shared.model.Song
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

/** キューの最後の曲が終わったときの動作。 */
@Serializable
enum class EndAction(private val labelTr: Tr) {
    Stop(Tr("停止する", "Stop", "إيقاف", "Haltigi")),
    RepeatQueue(Tr("キューを繰り返す", "Repeat the queue", "تكرار قائمة التشغيل", "Ripeti la vicon")),
    Autoplay(Tr("似た曲を続けて再生", "Keep playing similar songs", "مواصلة تشغيل أغانٍ مشابهة", "Daŭre ludi similajn kantojn")),
    ;

    val label: String get() = labelTr.text
}

data class PlayerState(
    val current: Song? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
    val queue: List<Song> = emptyList(),
    val currentIndex: Int = -1,
    val repeatOne: Boolean = false,
    val endAction: EndAction = EndAction.Autoplay,
    val error: String? = null,
)

/** 共通UIから使う再生操作。Androidでは Media3 の MediaController で実装する。 */
interface PlayerController {
    val state: StateFlow<PlayerState>

    /** キューを入れ替えて再生する。[shuffle] なら曲順を並べ替えてから入れる。 */
    fun playQueue(songs: List<Song>, startIndex: Int = 0, shuffle: Boolean = false)

    /** 今の曲の次に入れる。 */
    fun playNext(songs: List<Song>)

    /** キューの最後に入れる。 */
    fun addToQueue(songs: List<Song>)

    fun togglePlayPause()
    fun next()
    fun previous()
    fun seekTo(positionMs: Long)
    fun skipToIndex(index: Int)

    fun moveQueueItem(from: Int, to: Int)
    fun removeQueueItem(index: Int)

    /** 再生中の曲以外をキューから消す。 */
    fun clearQueue()

    /** 再生中の曲を先頭にして、残りの曲順を並べ替える。 */
    fun shuffleQueue()

    /** 同じ曲が何回も入っていたら、1つだけ残して消す（再生中の曲は残す）。 */
    fun removeDuplicates()

    fun setRepeatOne(enabled: Boolean)
    fun setEndAction(action: EndAction)
    fun clearError()
}
