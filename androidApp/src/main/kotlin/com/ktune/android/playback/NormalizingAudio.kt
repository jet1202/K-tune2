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
import com.ktune.shared.player.GainStage
import com.ktune.shared.player.Normalization
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * 音量の正規化と「音量を一定にする」を、音声データそのものにかける。処理の中身は共通の [GainStage]。
 * 16bit の音声だけが対象で、それ以外はそのまま通す。
 */
@UnstableApi
class GainAudioProcessor : BaseAudioProcessor() {
    private val stage = GainStage()

    /** 設定で正規化がオンか。途中で切り替えたら、なめらかに移る。 */
    var enabled: Boolean by stage::enabled

    /** 設定で「音量を一定にする」がオンか。途中で切り替えたら、なめらかに移る。 */
    var stable: Boolean by stage::stable

    /** 「音量を一定にする」の強さ（1 が 100%）。 */
    var stableAmount: Float by stage::stableAmount

    /** 今、一定化でかけている量（dB）。オフなら null。表示用。 */
    val stableGainDb: Float? get() = stage.stableGainDb

    private var channelCount = 2
    private var samples = FloatArray(0)

    /** 曲の切れ目で呼ぶ。次に届く音から、すぐにこの量になる。 */
    fun startItem(gainDb: Double?) = stage.startItem(gainDb)

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) return AudioFormat.NOT_SET
        channelCount = inputAudioFormat.channelCount
        stage.configure(inputAudioFormat.sampleRate, channelCount)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val count = size / 2
        if (samples.size < count) samples = FloatArray(count)
        val src = inputBuffer.slice().order(ByteOrder.nativeOrder()).asShortBuffer()
        for (i in 0 until count) samples[i] = src.get(i).toFloat()
        inputBuffer.position(inputBuffer.limit())
        stage.process(samples, count / channelCount)
        // 入力と出力が同じバッファのことがあるので、入力を読み終えてから書く
        val output = replaceOutputBuffer(count * 2)
        for (i in 0 until count) output.putShort(samples[i].toInt().coerceIn(-32768, 32767).toShort())
        output.flip()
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
