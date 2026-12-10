package com.ktune.android.playback

import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.ktune.shared.player.SleepTimer
import com.ktune.shared.player.SleepTimerMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/**
 * [SleepTimer] の設定に合わせて再生を止める。画面を閉じても止まるよう、MusicService の中で動かす。
 * - 時間で止める：最後の [SleepTimer.FADE_OUT] のあいだ音を少しずつ小さくしてから一時停止し、音量を戻す
 * - 曲の終わりで止める：Media3 の「曲の終わりで一時停止」を使う
 */
class SleepTimerEnforcer(
    private val player: ExoPlayer,
    private val timer: SleepTimer,
    private val scope: CoroutineScope,
) : Player.Listener {
    private var job: Job? = null

    fun start() {
        scope.launch { timer.mode.collect(::apply) }
    }

    private fun apply(mode: SleepTimerMode?) {
        job?.cancel()
        job = null
        player.volume = 1f
        player.pauseAtEndOfMediaItems = mode == SleepTimerMode.EndOfSong
        if (mode !is SleepTimerMode.After) return
        job = scope.launch {
            val fade = SleepTimer.FADE_OUT
            val untilFade = (timer.remaining(mode) ?: return@launch) - fade
            if (untilFade.isPositive()) delay(untilFade)
            // 残り時間に合わせて音を小さくする（途中で延ばされたら、この処理ごと取り消される）
            while (true) {
                val left = timer.remaining(mode) ?: return@launch
                if (!left.isPositive()) break
                player.volume = (left / fade).toFloat().coerceIn(0f, 1f)
                delay(200.milliseconds)
            }
            player.pause()
            player.volume = 1f
            timer.finished(mode)
        }
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        // 曲の終わりで一時停止したら、タイマーは終わり（次に再生すると次の曲から続く）
        if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
            val mode = timer.mode.value
            if (mode == SleepTimerMode.EndOfSong) timer.finished(mode)
        }
    }
}
