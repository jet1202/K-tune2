package com.ktune.shared.player

import kotlin.math.abs
import kotlin.math.pow

/**
 * 正規化の量を決める。大きい曲は下げ、小さい曲は [MAX_BOOST_DB] まで持ち上げる。
 * @param gainDb 実際に上げ下げする量。正規化しないときは null
 * @param limited 持ち上げる量が上限で打ち切られた
 */
data class Normalization(val gainDb: Double?, val limited: Boolean = false) {
    companion object {
        /** 小さい曲を持ち上げる上限。上げすぎると、抑える処理で音が平たくなる。 */
        const val MAX_BOOST_DB = 6.0

        fun of(enabled: Boolean, loudnessDb: Double?): Normalization {
            if (!enabled || loudnessDb == null) return Normalization(null)
            val wanted = -loudnessDb
            return Normalization(wanted.coerceAtMost(MAX_BOOST_DB), limited = wanted > MAX_BOOST_DB)
        }
    }
}

/**
 * 音量の正規化と「音量を一定にする」を、音声データそのものにかける（Android・PC 共通）。
 * 曲ごとの量は [startItem] で切り替えるので、出だしから正規化された音になる。
 * 持ち上げるときは、音が割れないように大きすぎる所だけを抑える（リミッター）。
 *
 * 音は 16bit の大きさ（-32768〜32767）の Float で、チャンネルごとに交互に並べて渡す。
 * 再生用のスレッド1つから使う（設定の値だけは、ほかのスレッドから書いてよい）。
 */
class GainStage {
    /** 設定で正規化がオンか。途中で切り替えたら、なめらかに移る。 */
    @kotlin.concurrent.Volatile var enabled: Boolean = true

    /** 設定で「音量を一定にする」がオンか。途中で切り替えたら、なめらかに移る。 */
    @kotlin.concurrent.Volatile var stable: Boolean = false

    /** 「音量を一定にする」の強さ（1 が 100%）。 */
    @kotlin.concurrent.Volatile var stableAmount: Float = VolumeLeveler.DEFAULT_AMOUNT

    private val leveler = VolumeLeveler()
    private var levelerOn = false
    /** 一定化をどれだけ効かせるか（0〜1）。オン・オフの切り替えをなめらかにする。 */
    private var stableMix = 0f
    /** 最後に一定化でかけた倍率。オフにしたとき、ここから元に戻す。 */
    private var lastLevel = 1f

    /** 今、一定化でかけている量（dB）。オフなら null。表示用。 */
    val stableGainDb: Float? get() = if (stable) leveler.currentGainDb * stableMix else null

    /** 今の曲の正規化の量（dB）。null なら正規化しない。 */
    private var itemGainDb: Double? = null

    private var currentGain = 1f
    private var envelope = 1f
    private var channelCount = 2

    /** 音声の形式が決まったとき（変わったとき）に呼ぶ。 */
    fun configure(sampleRate: Int, channelCount: Int) {
        this.channelCount = channelCount
        leveler.configure(sampleRate)
    }

    /** 曲の切れ目で呼ぶ。次に届く音から、すぐにこの量になる。 */
    fun startItem(gainDb: Double?) {
        itemGainDb = gainDb
        currentGain = targetGain()
        envelope = 1f
        leveler.reset()
    }

    private fun targetGain(): Float {
        val db = itemGainDb?.takeIf { enabled } ?: return 1f
        return 10.0.pow(db / 20).toFloat()
    }

    /** [samples] の先頭から [frames] フレーム分を、その場で書き換える。 */
    fun process(samples: FloatArray, frames: Int) {
        val target = targetGain()
        val stableOn = stable
        leveler.amount = stableAmount
        if (stableOn && !levelerOn) leveler.reset()
        levelerOn = stableOn
        // 何もしなくてよいときはそのまま通す
        if (target == 1f && currentGain == 1f && envelope == 1f && !stableOn && stableMix == 0f) return
        val channels = channelCount
        val stableTarget = if (stableOn) 1f else 0f
        for (f in 0 until frames) {
            val base = f * channels
            // 設定の切り替えでは、プツッと鳴らないよう少しずつ近づける
            currentGain += (target - currentGain) * RAMP
            if (abs(target - currentGain) < 1e-4f) currentGain = target
            var sum = 0f
            for (c in 0 until channels) {
                val v = samples[base + c] * currentGain
                samples[base + c] = v
                sum += v
            }
            // 音量の一定化。測るのは正規化したあとの音
            stableMix += (stableTarget - stableMix) * RAMP
            if (abs(stableMix - stableTarget) < 1e-4f) stableMix = stableTarget
            val level = if (stableMix > 0f) {
                val g = if (stableOn) leveler.next(sum / channels / 32768f).also { lastLevel = it } else lastLevel
                1f + (g - 1f) * stableMix
            } else 1f
            var peak = 0f
            for (c in 0 until channels) {
                val v = samples[base + c] * level
                samples[base + c] = v
                peak = maxOf(peak, abs(v))
            }
            // 上限を超えそうなら即座に下げ、あとはゆっくり戻す（戻す途中でも上限は超えない）
            val needed = if (peak > CEILING) CEILING / peak else 1f
            envelope = minOf(needed, envelope + (1f - envelope) * RELEASE)
            for (c in 0 until channels) samples[base + c] *= envelope
        }
    }

    private companion object {
        const val CEILING = 32767f * 0.97f
        const val RELEASE = 0.0005f
        const val RAMP = 0.002f
    }
}

/**
 * 左右の音の処理。モノラル（左右を混ぜる）と、左右のバランスを行う（Android・PC 共通）。
 * 2チャンネルの音だけが対象。
 */
class ChannelMixer {
    @kotlin.concurrent.Volatile var mono: Boolean = false

    /** -1 で左だけ、0 で中央、1 で右だけ。 */
    @kotlin.concurrent.Volatile var balance: Float = 0f

    /** 何もしなくてよいか。 */
    val isIdentity: Boolean get() = !mono && balance == 0f

    /** 交互に並んだ左右の音（[frames] フレーム分）を、その場で書き換える。 */
    fun process(samples: FloatArray, frames: Int) {
        val mono = mono
        val balance = balance.coerceIn(-1f, 1f)
        if (!mono && balance == 0f) return
        // バランスは、反対側の音を小さくして表す
        val leftGain = if (balance > 0) 1f - balance else 1f
        val rightGain = if (balance < 0) 1f + balance else 1f
        for (f in 0 until frames) {
            var left = samples[2 * f]
            var right = samples[2 * f + 1]
            if (mono) {
                left = (left + right) / 2
                right = left
            }
            samples[2 * f] = left * leftGain
            samples[2 * f + 1] = right * rightGain
        }
    }
}
