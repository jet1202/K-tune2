package com.ktune.android.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * 左右の音の処理。モノラル（左右を混ぜる）と、左右のバランスを行う。
 * 16bit・2チャンネルの音声だけが対象で、それ以外はそのまま通す。
 */
@UnstableApi
class ChannelAudioProcessor : BaseAudioProcessor() {
    @Volatile var mono: Boolean = false

    /** -1 で左だけ、0 で中央、1 で右だけ。 */
    @Volatile var balance: Float = 0f

    private var scratch = ByteArray(0)

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT && inputAudioFormat.channelCount == 2) inputAudioFormat
        else AudioFormat.NOT_SET

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        // 入力と出力が同じバッファのことがあるので、先に取り出しておく
        if (scratch.size < size) scratch = ByteArray(size)
        inputBuffer.get(scratch, 0, size)
        val output = replaceOutputBuffer(size)
        val mono = mono
        val balance = balance.coerceIn(-1f, 1f)
        if (!mono && balance == 0f) {
            output.put(scratch, 0, size)
        } else {
            // バランスは、反対側の音を小さくして表す
            val leftGain = if (balance > 0) 1f - balance else 1f
            val rightGain = if (balance < 0) 1f + balance else 1f
            val src = ByteBuffer.wrap(scratch, 0, size).order(ByteOrder.nativeOrder())
            while (src.remaining() >= 4) {
                var left = src.short.toInt()
                var right = src.short.toInt()
                if (mono) {
                    left = (left + right) / 2
                    right = left
                }
                output.putShort((left * leftGain).toInt().toShort())
                output.putShort((right * rightGain).toInt().toShort())
            }
        }
        output.flip()
    }
}
