package com.ktune.android.playback

import android.content.Context
import android.os.Handler
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Timeline
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.MediaSource
import com.ktune.shared.player.VolumeLeveler
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.pow

/**
 * 音量の正規化を、音声データそのものにかける。
 * 曲ごとの量は、その曲の最初の音が来る前に切り替えるので、出だしから正規化された音になる。
 * 「音量を一定にする」がオンなら、1曲の中の音量の変化も小さくする（[VolumeLeveler]）。
 * 持ち上げるときは、音が割れないように大きすぎる所だけを抑える（リミッター）。
 * 16bit の音声だけが対象で、それ以外はそのまま通す。
 */
@UnstableApi
class GainAudioProcessor : BaseAudioProcessor() {
    /** 設定で正規化がオンか。途中で切り替えたら、なめらかに移る。 */
    @Volatile var enabled: Boolean = true

    /** 設定で「音量を一定にする」がオンか。途中で切り替えたら、なめらかに移る。 */
    @Volatile var stable: Boolean = false

    /** 「音量を一定にする」の強さ（1 が 100%）。 */
    @Volatile var stableAmount: Float = VolumeLeveler.DEFAULT_AMOUNT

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
    private var scratch = ByteArray(0)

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

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) return AudioFormat.NOT_SET
        channelCount = inputAudioFormat.channelCount
        leveler.configure(inputAudioFormat.sampleRate)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        // 入力と出力が同じバッファのことがあるので、先に取り出しておく
        if (scratch.size < size) scratch = ByteArray(size)
        inputBuffer.get(scratch, 0, size)
        val output = replaceOutputBuffer(size)
        val target = targetGain()
        val stableOn = stable
        leveler.amount = stableAmount
        if (stableOn && !levelerOn) leveler.reset()
        levelerOn = stableOn
        if (target == 1f && currentGain == 1f && envelope == 1f && !stableOn && stableMix == 0f) {
            output.put(scratch, 0, size)
            output.flip()
            return
        }
        val src = ByteBuffer.wrap(scratch, 0, size).order(ByteOrder.nativeOrder())
        val frameBytes = 2 * channelCount
        val frame = FloatArray(channelCount)
        while (src.remaining() >= frameBytes) {
            // 設定の切り替えでは、プツッと鳴らないよう少しずつ近づける
            currentGain += (target - currentGain) * RAMP
            if (abs(target - currentGain) < 1e-4f) currentGain = target
            var sum = 0f
            for (c in 0 until channelCount) {
                val v = src.short * currentGain
                frame[c] = v
                sum += v
            }
            // 音量の一定化。測るのは正規化したあとの音
            stableMix += ((if (stableOn) 1f else 0f) - stableMix) * RAMP
            if (abs(stableMix - (if (stableOn) 1f else 0f)) < 1e-4f) stableMix = if (stableOn) 1f else 0f
            val level = if (stableMix > 0f) {
                val g = if (stableOn) leveler.next(sum / channelCount / 32768f).also { lastLevel = it } else lastLevel
                1f + (g - 1f) * stableMix
            } else 1f
            var peak = 0f
            for (c in 0 until channelCount) {
                val v = frame[c] * level
                frame[c] = v
                peak = maxOf(peak, abs(v))
            }
            // 上限を超えそうなら即座に下げ、あとはゆっくり戻す
            val needed = if (peak > CEILING) CEILING / peak else 1f
            envelope = if (needed < envelope) needed else envelope + (1f - envelope) * RELEASE
            for (c in 0 until channelCount) {
                output.putShort((frame[c] * envelope).toInt().coerceIn(-32768, 32767).toShort())
            }
        }
        output.flip()
    }

    private companion object {
        const val CEILING = 32767f * 0.97f
        const val RELEASE = 0.0005f
        const val RAMP = 0.002f
    }
}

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
 * 音声の再生を受け持つ部分。次の曲の音を流し始める直前に、その曲の正規化の量へ切り替える。
 * 量は [loudnessOf]（曲の大きさ。再生の準備のときに取得済み）から決める。
 */
@UnstableApi
class NormalizingAudioRenderer(
    context: Context,
    codecAdapterFactory: MediaCodecAdapter.Factory,
    mediaCodecSelector: MediaCodecSelector,
    enableDecoderFallback: Boolean,
    eventHandler: Handler?,
    eventListener: AudioRendererEventListener?,
    audioSink: AudioSink,
    private val gain: GainAudioProcessor,
    private val loudnessOf: (videoId: String) -> Double?,
) : MediaCodecAudioRenderer(context, codecAdapterFactory, mediaCodecSelector, enableDecoderFallback, eventHandler, eventListener, audioSink) {

    /** 読み込み済みで、まだ音を流し始めていない曲の量。順番に使う。 */
    private val pending = ArrayDeque<Double?>()
    private var hasOutputStream = false

    override fun onStreamChanged(
        formats: Array<out Format>,
        startPositionUs: Long,
        offsetUs: Long,
        mediaPeriodId: MediaSource.MediaPeriodId,
    ) {
        val gainDb = gainFor(mediaPeriodId)
        if (!hasOutputStream) {
            // 最初の曲はすぐに使われる
            hasOutputStream = true
            gain.startItem(gainDb)
        } else {
            // 前の曲の音を出し切ったところで onProcessedStreamChange が呼ばれる
            pending.addLast(gainDb)
        }
        super.onStreamChanged(formats, startPositionUs, offsetUs, mediaPeriodId)
    }

    override fun onProcessedStreamChange() {
        super.onProcessedStreamChange()
        if (pending.isNotEmpty()) gain.startItem(pending.removeFirst())
    }

    override fun onPositionReset(positionUs: Long, joining: Boolean, sampleStreamIsResetToKeyFrame: Boolean) {
        // 待っている曲があれば、最後のものに飛ぶ（元の処理と同じ）
        if (pending.isNotEmpty()) {
            gain.startItem(pending.last())
            pending.clear()
        }
        super.onPositionReset(positionUs, joining, sampleStreamIsResetToKeyFrame)
    }

    override fun onDisabled() {
        pending.clear()
        hasOutputStream = false
        super.onDisabled()
    }

    private fun gainFor(id: MediaSource.MediaPeriodId): Double? {
        val timeline = timeline
        if (timeline.isEmpty) return null
        val videoId = runCatching {
            val windowIndex = timeline.getPeriodByUid(id.periodUid, Timeline.Period()).windowIndex
            timeline.getWindow(windowIndex, Timeline.Window()).mediaItem.mediaId
        }.getOrNull() ?: return null
        // オン・オフは GainAudioProcessor.enabled で切り替えるので、ここではオンとして求める
        return Normalization.of(true, loudnessOf(videoId)).gainDb
    }
}
