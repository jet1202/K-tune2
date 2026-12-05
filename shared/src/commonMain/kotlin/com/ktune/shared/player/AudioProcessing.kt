package com.ktune.shared.player

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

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

/**
 * アプリ内のイコライザー（PC 用。Android は端末のイコライザーを使う）。
 * 各バンドはピーキングフィルター（中心周波数のまわりだけを上げ下げする）。
 * バンドとプリセットは、Android の標準のイコライザーと同じ。
 */
class SoftwareEqualizer {
    private var sampleRate = 48_000
    private var channelCount = 2
    private var levels = IntArray(BAND_FREQUENCIES.size)
    private var enabled = false
    private var filters: List<Biquad> = emptyList()
    private var dirty = true

    fun configure(sampleRate: Int, channelCount: Int) {
        if (this.sampleRate != sampleRate || this.channelCount != channelCount) dirty = true
        this.sampleRate = sampleRate
        this.channelCount = channelCount
    }

    /** 設定を反映する。[levelsMillibel] はバンドごとの強さ（ミリベル）。 */
    fun set(enabled: Boolean, levelsMillibel: List<Int>) {
        val next = IntArray(BAND_FREQUENCIES.size) { levelsMillibel.getOrElse(it) { 0 } }
        if (enabled != this.enabled || !next.contentEquals(levels)) {
            this.enabled = enabled
            levels = next
            dirty = true
        }
    }

    fun reset() = filters.forEach { it.reset() }

    fun process(samples: FloatArray, frames: Int) {
        if (dirty) rebuild()
        if (filters.isEmpty()) return
        for (filter in filters) filter.process(samples, frames, channelCount)
    }

    private fun rebuild() {
        dirty = false
        val old = filters
        filters = if (!enabled) emptyList() else BAND_FREQUENCIES.indices.mapNotNull { i ->
            if (levels[i] == 0) null else Biquad.peaking(sampleRate, BAND_FREQUENCIES[i].toDouble(), levels[i] / 100.0, Q, channelCount)
        }
        // 係数だけが変わったときは、前の状態を引き継いでプツッと鳴らないようにする
        if (old.size == filters.size) filters.zip(old).forEach { (n, o) -> n.copyStateFrom(o) }
    }

    companion object {
        /** 各バンドの中心周波数（Hz）。 */
        val BAND_FREQUENCIES = listOf(60, 230, 910, 3600, 14000)
        val LEVEL_RANGE = -1500..1500
        private const val Q = 0.9

        /** プリセット（名前と、バンドごとの強さ（dB））。 */
        val PRESETS: List<Pair<String, List<Int>>> = listOf(
            "ノーマル" to listOf(3, 0, 0, 0, 3),
            "クラシック" to listOf(5, 3, -2, 4, 4),
            "ダンス" to listOf(6, 0, 2, 4, 1),
            "フラット" to listOf(0, 0, 0, 0, 0),
            "フォーク" to listOf(3, 0, 0, 2, -1),
            "ヘヴィメタル" to listOf(4, 1, 9, 3, 0),
            "ヒップホップ" to listOf(5, 3, 0, 1, 3),
            "ジャズ" to listOf(4, 2, -2, 2, 5),
            "ポップ" to listOf(-1, 2, 5, 1, -2),
            "ロック" to listOf(5, 3, -1, 3, 5),
        )
    }
}

/** 2次の IIR フィルター（チャンネルごとに状態を持つ）。 */
private class Biquad(
    private val b0: Double, private val b1: Double, private val b2: Double,
    private val a1: Double, private val a2: Double,
    channels: Int,
) {
    private var x1 = DoubleArray(channels)
    private var x2 = DoubleArray(channels)
    private var y1 = DoubleArray(channels)
    private var y2 = DoubleArray(channels)

    fun reset() {
        x1.fill(0.0); x2.fill(0.0); y1.fill(0.0); y2.fill(0.0)
    }

    fun copyStateFrom(other: Biquad) {
        if (other.x1.size != x1.size) return
        x1 = other.x1.copyOf(); x2 = other.x2.copyOf(); y1 = other.y1.copyOf(); y2 = other.y2.copyOf()
    }

    fun process(samples: FloatArray, frames: Int, channels: Int) {
        for (c in 0 until channels) {
            var px1 = x1[c]; var px2 = x2[c]; var py1 = y1[c]; var py2 = y2[c]
            var i = c
            repeat(frames) {
                val x = samples[i].toDouble()
                val y = b0 * x + b1 * px1 + b2 * px2 - a1 * py1 - a2 * py2
                px2 = px1; px1 = x; py2 = py1; py1 = y
                samples[i] = y.toFloat()
                i += channels
            }
            x1[c] = px1; x2[c] = px2; y1[c] = py1; y2[c] = py2
        }
    }

    companion object {
        /** RBJ の Audio EQ Cookbook のピーキングフィルター。 */
        fun peaking(sampleRate: Int, freq: Double, gainDb: Double, q: Double, channels: Int): Biquad {
            val f = freq.coerceAtMost(sampleRate * 0.45)
            val a = 10.0.pow(gainDb / 40)
            val w0 = 2 * PI * f / sampleRate
            val alpha = sin(w0) / (2 * q)
            val cosW = cos(w0)
            val a0 = 1 + alpha / a
            return Biquad(
                b0 = (1 + alpha * a) / a0,
                b1 = -2 * cosW / a0,
                b2 = (1 - alpha * a) / a0,
                a1 = -2 * cosW / a0,
                a2 = (1 - alpha / a) / a0,
                channels = channels,
            )
        }
    }
}
