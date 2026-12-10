package com.ktune.shared

import com.ktune.shared.player.SleepTimer
import com.ktune.shared.player.SleepTimerMode
import com.ktune.shared.player.formatRemaining
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

class SleepTimerTest {
    @Test
    fun remainingCountsDownAndStopsAtZero() {
        val clock = TestTimeSource()
        val timer = SleepTimer(clock)
        timer.start(10.minutes)
        assertEquals(10.minutes, timer.remaining())
        clock += 4.minutes
        assertEquals(6.minutes, timer.remaining())
        clock += 7.minutes
        assertEquals(Duration.ZERO, timer.remaining())
    }

    @Test
    fun extendAddsToDeadline() {
        val clock = TestTimeSource()
        val timer = SleepTimer(clock)
        timer.start(10.minutes)
        clock += 8.minutes
        timer.extend(5.minutes)
        assertEquals(7.minutes, timer.remaining())
        // 曲の終わりで止める設定から延長すると、今から数える
        timer.startEndOfSong()
        timer.extend(5.minutes)
        assertEquals(5.minutes, timer.remaining())
    }

    @Test
    fun finishedIgnoresStaleMode() {
        val clock = TestTimeSource()
        val timer = SleepTimer(clock)
        timer.start(1.minutes)
        val old = timer.mode.value!!
        timer.start(30.minutes)
        timer.finished(old)
        assertEquals(30.minutes, timer.remaining())
        timer.finished(timer.mode.value!!)
        assertNull(timer.mode.value)
    }

    @Test
    fun endOfSongHasNoRemaining() {
        val timer = SleepTimer(TestTimeSource())
        timer.startEndOfSong()
        assertEquals(SleepTimerMode.EndOfSong, timer.mode.value)
        assertNull(timer.remaining())
        timer.cancel()
        assertNull(timer.mode.value)
    }

    @Test
    fun formatsRemaining() {
        assertEquals("12:34", formatRemaining(12.minutes + 34.seconds))
        assertEquals("1:05:09", formatRemaining(65.minutes + 9.seconds))
        // 端数は切り上げる（0:00 になるのは本当に0のときだけ）
        assertEquals("0:01", formatRemaining(200.milliseconds))
        assertEquals("0:00", formatRemaining(Duration.ZERO))
    }
}
