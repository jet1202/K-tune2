package com.ktune.shared.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** スリープタイマーの設定。 */
sealed interface SleepTimerMode {
    /** [deadline] になったら止める。 */
    data class After(val deadline: TimeMark) : SleepTimerMode

    /** 今の曲が終わったら止める。 */
    data object EndOfSong : SleepTimerMode
}

/**
 * スリープタイマー。画面からは時間を決めるだけで、実際に再生を止めるのは再生側（Android では MusicService）。
 * 画面を閉じても動き続けるよう、アプリ全体で1つだけ持つ。
 */
class SleepTimer(private val timeSource: TimeSource = TimeSource.Monotonic) {
    private val _mode = MutableStateFlow<SleepTimerMode?>(null)
    val mode: StateFlow<SleepTimerMode?> = _mode.asStateFlow()

    fun start(duration: Duration) {
        _mode.value = SleepTimerMode.After(timeSource.markNow() + duration)
    }

    fun startEndOfSong() {
        _mode.value = SleepTimerMode.EndOfSong
    }

    /** 残り時間を延ばす。時間で止めるタイマーでなければ、今から [duration] 後にする。 */
    fun extend(duration: Duration) {
        val current = _mode.value
        _mode.value = SleepTimerMode.After(
            if (current is SleepTimerMode.After) current.deadline + duration else timeSource.markNow() + duration,
        )
    }

    fun cancel() {
        _mode.value = null
    }

    /** 時間で止めるタイマーの残り時間（0未満にはしない）。それ以外は null。 */
    fun remaining(mode: SleepTimerMode? = _mode.value): Duration? =
        (mode as? SleepTimerMode.After)?.let { (-it.deadline.elapsedNow()).coerceAtLeast(Duration.ZERO) }

    /** 再生側が止めたら呼ぶ。そのあいだに設定し直されていたら何もしない。 */
    fun finished(mode: SleepTimerMode) {
        _mode.compareAndSet(mode, null)
    }

    companion object {
        /** 画面に出す選択肢（分）。 */
        val PRESETS: List<Duration> = listOf(5, 10, 15, 30, 45, 60, 90, 120).map { it.minutes }

        /** 止める前に音を小さくしていく時間。 */
        val FADE_OUT: Duration = Duration.parse("15s")
    }
}

/** 残り時間を「1:05:09」「12:34」の形にする。 */
fun formatRemaining(d: Duration): String {
    val total = d.inWholeSeconds + if (d.inWholeMilliseconds % 1000 > 0) 1 else 0
    val h = total / 3600
    val m = total % 3600 / 60
    val s = total % 60
    return if (h > 0) "$h:${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}" else "$m:${s.toString().padStart(2, '0')}"
}
