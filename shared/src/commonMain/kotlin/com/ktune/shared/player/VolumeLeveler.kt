package com.ktune.shared.player

import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow

/**
 * 1曲の中の音量の変化を小さくする（「音量を一定にする」）。
 * 今の音の大きさ（直近 0.4 秒くらいの平均）を測り、[TARGET_DB] に近づける倍率を少しずつ動かす。
 * 小さい所は持ち上げ、大きい所は抑える。ただし差を全部は埋めず（[STRENGTH]）、曲の抑揚は残す。
 * 無音に近い所（曲間・フェードアウト）では倍率を動かさないので、無音を持ち上げてノイズが目立つことはない。
 *
 * 音の割れを防ぐ処理（リミッター）は含まないので、呼び出す側で倍率をかけたあとに抑えること。
 */
class VolumeLeveler {
    private var sampleRate = 44_100

    // 低音に引っぱられないよう、測るときだけ低い音を削る（1次のハイパスフィルター）
    private var hpCoef = 0f
    private var hpPrevIn = 0f
    private var hpPrevOut = 0f

    private var power = 0f
    /** 速く反応する大きさ。無音になったことをすぐに知るため。 */
    private var fastPower = 0f
    private var frames = 0L
    private var detectCoef = 0f
    private var warmupCoef = 0f
    private var warmupFrames = 0L
    private var downCoef = 0f
    private var upCoef = 0f

    private var gainDb = 0f
    private var gainLinear = 1f
    private var step = 0f
    private var counter = 0

    /** 効かせる強さ。1 が最大（[STRENGTH] のぶんだけ差を埋める）。設定のスライダーで変える。 */
    var amount: Float = DEFAULT_AMOUNT
        set(value) { field = value.coerceIn(0f, MAX_AMOUNT) }

    /** 今かけている量（dB）。表示用。 */
    val currentGainDb: Float get() = gainDb

    init {
        configure(sampleRate)
    }

    fun configure(sampleRate: Int) {
        this.sampleRate = sampleRate.coerceAtLeast(1)
        val fs = this.sampleRate.toFloat()
        val rc = 1f / (2f * PI_F * HIGH_PASS_HZ)
        hpCoef = rc / (rc + 1f / fs)
        detectCoef = coef(DETECT_SECONDS, 1)
        warmupCoef = coef(WARMUP_DETECT_SECONDS, 1)
        warmupFrames = (WARMUP_SECONDS * fs).toLong()
        downCoef = coef(DOWN_SECONDS, BLOCK)
        upCoef = coef(UP_SECONDS, BLOCK)
        reset()
    }

    /** 曲の頭で呼ぶ。前の曲の大きさを引きずらないよう、測り直す。 */
    fun reset() {
        hpPrevIn = 0f
        hpPrevOut = 0f
        power = 0f
        fastPower = 0f
        frames = 0
        gainDb = 0f
        gainLinear = 1f
        step = 0f
        counter = 0
    }

    /**
     * 1フレーム分の音（全チャンネルの平均。-1〜1）を渡すと、そのフレームにかける倍率を返す。
     */
    fun next(sample: Float): Float {
        val y = hpCoef * (hpPrevOut + sample - hpPrevIn)
        hpPrevIn = sample
        hpPrevOut = y
        // 曲の出だしは速く測って、すぐに今の大きさをつかむ
        val a = if (frames < warmupFrames) warmupCoef else detectCoef
        power += (y * y - power) * a
        fastPower += (y * y - fastPower) * warmupCoef
        frames++
        gainLinear += step
        if (++counter >= BLOCK) {
            counter = 0
            updateTarget()
        }
        return gainLinear
    }

    private fun updateTarget() {
        val level = 10f * log10(power + 1e-12f)
        val fastLevel = 10f * log10(fastPower + 1e-12f)
        // 無音になった直後は、ゆっくり測った値がまだ下がりきっていないので、速い方でも確かめる
        if (level > GATE_DB && fastLevel > GATE_DB) {
            val desired = ((TARGET_DB - level) * STRENGTH * amount).coerceIn(-MAX_CUT_DB, MAX_BOOST_DB)
            // 大きくなったら早めに下げ、小さくなったらゆっくり上げる
            val c = if (desired < gainDb) downCoef else upCoef
            gainDb += (desired - gainDb) * c
        }
        val target = 10f.pow(gainDb / 20f)
        // 次のブロックのあいだに、なめらかに目標の倍率へ移る
        step = (target - gainLinear) / BLOCK
    }

    private fun coef(seconds: Float, everyFrames: Int): Float =
        (1.0 - exp(-everyFrames / (seconds * sampleRate).toDouble())).toFloat()

    companion object {
        /** 目標の大きさ（ハイパス後の平均の大きさ、dBFS）。正規化した曲のふだんの大きさくらい。 */
        const val TARGET_DB = -19f
        /** 目標との差のうち、どれだけ埋めるか。1 にすると抑揚がなくなる。 */
        const val STRENGTH = 0.6f
        const val MAX_BOOST_DB = 10f
        const val MAX_CUT_DB = 10f
        /** 強さの上限（150%）。 */
        const val MAX_AMOUNT = 1f
        /** 設定を変えていないときの強さ。 */
        const val DEFAULT_AMOUNT = 0.7f
        /** これより小さい音は無音とみなし、倍率を動かさない。 */
        const val GATE_DB = -45f

        private const val HIGH_PASS_HZ = 150f
        private const val DETECT_SECONDS = 0.4f
        private const val WARMUP_DETECT_SECONDS = 0.05f
        private const val WARMUP_SECONDS = 0.3f
        private const val DOWN_SECONDS = 0.6f
        private const val UP_SECONDS = 2.5f
        /** 倍率の目標を計算し直す間隔（フレーム数）。 */
        private const val BLOCK = 64
        private const val PI_F = 3.1415927f
    }
}
