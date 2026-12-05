package com.ktune.android.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.ktune.shared.player.ChannelMixer
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * 左右の音の処理（モノラル・左右のバランス）。処理の中身は共通の [ChannelMixer]。
 * 16bit・2チャンネルの音声だけが対象で、それ以外はそのまま通す。
 */
@UnstableApi
class ChannelAudioProcessor : BaseAudioProcessor() {
    private val mixer = ChannelMixer()

    var mono: Boolean by mixer::mono

    /** -1 で左だけ、0 で中央、1 で右だけ。 */
    var balance: Float by mixer::balance

    private var samples = FloatArray(0)

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT && inputAudioFormat.channelCount == 2) inputAudioFormat
        else AudioFormat.NOT_SET

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val count = size / 2
        if (samples.size < count) samples = FloatArray(count)
        val src = inputBuffer.slice().order(ByteOrder.nativeOrder()).asShortBuffer()
        for (i in 0 until count) samples[i] = src.get(i).toFloat()
        inputBuffer.position(inputBuffer.limit())
        mixer.process(samples, count / 2)
        val output = replaceOutputBuffer(count * 2)
        for (i in 0 until count) output.putShort(samples[i].toInt().coerceIn(-32768, 32767).toShort())
        output.flip()
    }
}
