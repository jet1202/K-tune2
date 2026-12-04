package com.ktune.shared

import com.ktune.shared.player.VolumeLeveler
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VolumeLevelerTest {
    private val rate = 44_100

    /** 1kHz の正弦波を [seconds] 秒流し、最後の倍率（dB）を返す。 */
    private fun VolumeLeveler.feed(amplitude: Float, seconds: Double): Double {
        var g = 1f
        val n = (rate * seconds).toInt()
        for (i in 0 until n) g = next(amplitude * sin(2 * PI * 1000 * i / rate).toFloat())
        return 20 * log10(g.toDouble())
    }

    private fun db(amplitude: Float): Double = 20 * log10(amplitude / kotlin.math.sqrt(2.0))

    @Test
    fun quietPartIsRaised() {
        val l = VolumeLeveler().apply { configure(rate); amount = 1f }
        val level = db(0.03f) // 約 -33.5 dBFS
        val g = l.feed(0.03f, 15.0)
        val expected = ((VolumeLeveler.TARGET_DB - level) * VolumeLeveler.STRENGTH).coerceAtMost(VolumeLeveler.MAX_BOOST_DB.toDouble())
        assertEquals(expected, g, 0.5)
        assertTrue(g > 5)
    }

    @Test
    fun loudPartIsLowered() {
        val l = VolumeLeveler().apply { configure(rate); amount = 1f }
        val g = l.feed(0.9f, 5.0) // 約 -3.9 dBFS
        assertTrue(g < -5, "loud gain=$g")
    }

    @Test
    fun loweringIsFasterThanRaising() {
        val down = VolumeLeveler().apply { configure(rate); amount = 1f }.feed(0.9f, 0.6)
        val up = VolumeLeveler().apply { configure(rate); amount = 1f }.feed(0.03f, 0.6)
        // どちらも目標は 7〜10 dB くらい離れているが、下げる方が早く進む
        assertTrue(-down > up, "down=$down up=$up")
    }

    @Test
    fun silenceDoesNotChangeGain() {
        val l = VolumeLeveler().apply { configure(rate); amount = 1f }
        val before = l.feed(0.3f, 5.0)
        val after = l.feed(0f, 10.0)
        assertEquals(before, after, 0.3)
    }

    @Test
    fun amountScalesTheEffect() {
        val full = VolumeLeveler().apply { configure(rate); amount = 1f }.feed(0.03f, 15.0)
        val half = VolumeLeveler().apply { configure(rate); amount = 0.5f }.feed(0.03f, 15.0)
        assertEquals(full / 2, half, 0.5)
        // 最大は 100%。それより大きくしても変わらない
        val over = VolumeLeveler().apply { configure(rate); amount = 1.5f }.feed(0.03f, 15.0)
        assertEquals(full, over, 0.01)
        assertEquals(0.7f, VolumeLeveler().amount)
    }

    @Test
    fun resetStartsFromUnity() {
        val l = VolumeLeveler().apply { configure(rate); amount = 1f }
        l.feed(0.9f, 3.0)
        l.reset()
        assertEquals(1f, l.next(0f))
        assertEquals(0f, l.currentGainDb)
    }
}
