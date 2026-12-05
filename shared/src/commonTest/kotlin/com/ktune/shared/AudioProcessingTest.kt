package com.ktune.shared

import com.ktune.shared.player.ChannelMixer
import com.ktune.shared.player.GainStage
import com.ktune.shared.player.Normalization
import com.ktune.shared.player.SoftwareEqualizer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AudioProcessingTest {
    private val rate = 48_000

    /** 左右とも同じ正弦波（16bit の大きさ）。 */
    private fun sine(freq: Double, amplitude: Float, seconds: Double = 1.0): FloatArray {
        val frames = (rate * seconds).toInt()
        return FloatArray(frames * 2) { i -> (amplitude * sin(2 * PI * freq * (i / 2) / rate)).toFloat() }
    }

    /** 後半（落ち着いた所）の最大の振幅。 */
    private fun peakOfSecondHalf(samples: FloatArray): Float =
        samples.copyOfRange(samples.size / 2, samples.size).maxOf { abs(it) }

    private fun db(ratio: Float) = 20 * log10(ratio)

    @Test
    fun equalizerBoostsOnlyAroundTheBand() {
        val eq = SoftwareEqualizer().apply {
            configure(rate, 2)
            set(enabled = true, levelsMillibel = listOf(0, 0, 600, 0, 0)) // 910Hz を +6dB
        }
        val center = sine(910.0, 10_000f).also { eq.process(it, it.size / 2) }
        assertEquals(6f, db(peakOfSecondHalf(center) / 10_000f), 0.5f)

        eq.reset()
        val far = sine(14_000.0, 10_000f).also { eq.process(it, it.size / 2) }
        assertTrue(abs(db(peakOfSecondHalf(far) / 10_000f)) < 1f)
    }

    @Test
    fun disabledOrFlatEqualizerLeavesSoundAsIs() {
        val input = sine(440.0, 8_000f, seconds = 0.1)
        val off = input.copyOf().also { s ->
            SoftwareEqualizer().apply { configure(rate, 2); set(false, listOf(1200, 0, 0, 0, 0)) }.process(s, s.size / 2)
        }
        assertContentEquals(input, off)
        val flat = input.copyOf().also { s ->
            SoftwareEqualizer().apply { configure(rate, 2); set(true, listOf(0, 0, 0, 0, 0)) }.process(s, s.size / 2)
        }
        assertContentEquals(input, flat)
    }

    @Test
    fun presetsMatchBandCount() {
        SoftwareEqualizer.PRESETS.forEach { (name, levels) -> assertEquals(SoftwareEqualizer.BAND_FREQUENCIES.size, levels.size, name) }
    }

    @Test
    fun channelMixerMonoAndBalance() {
        val mixer = ChannelMixer()
        val samples = floatArrayOf(1000f, 0f, 0f, 2000f)
        mixer.process(samples, 2)
        assertContentEquals(floatArrayOf(1000f, 0f, 0f, 2000f), samples) // 何もしない

        mixer.mono = true
        mixer.process(samples, 2)
        assertContentEquals(floatArrayOf(500f, 500f, 1000f, 1000f), samples)

        mixer.mono = false
        mixer.balance = 0.5f // 右寄り：左を半分に
        val s2 = floatArrayOf(1000f, 1000f)
        mixer.process(s2, 1)
        assertContentEquals(floatArrayOf(500f, 1000f), s2)
    }

    @Test
    fun gainStageAppliesNormalizationAndLimits() {
        val stage = GainStage().apply { configure(rate, 2) }
        stage.startItem(Normalization.of(true, loudnessDb = 6.0).gainDb) // 大きい曲 → -6dB
        val quiet = sine(440.0, 10_000f).also { stage.process(it, it.size / 2) }
        assertEquals(-6f, db(peakOfSecondHalf(quiet) / 10_000f), 0.3f)

        // 持ち上げても、上限（-0.26dBFS）を超えない
        stage.startItem(Normalization.of(true, loudnessDb = -10.0).gainDb)
        val loud = sine(440.0, 30_000f).also { stage.process(it, it.size / 2) }
        assertTrue(loud.maxOf { abs(it) } <= 32767f * 0.97f + 1f)
    }

    @Test
    fun normalizationCapsBoost() {
        assertEquals(Normalization(-3.0), Normalization.of(true, 3.0))
        assertEquals(Normalization(6.0, limited = true), Normalization.of(true, -9.0))
        assertEquals(Normalization(null), Normalization.of(false, 3.0))
    }
}
