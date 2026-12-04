package com.ktune.android.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** [mono] がオンのとき、左右の音を平均して両方のチャンネルに出す。切り替えはすぐ反映される。 */
@UnstableApi
class MonoAudioProcessor : BaseAudioProcessor() {
    @Volatile
    var mono: Boolean = false

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT && inputAudioFormat.channelCount == 2) {
            inputAudioFormat
        } else {
            AudioFormat.NOT_SET // ステレオ以外はそのまま通す
        }

    private var scratch = ByteArray(0)

    override fun queueInput(inputBuffer: ByteBuffer) {
        // 入力に自分の出力用バッファがそのまま渡されることがあるので、先に取り出してから書く
        val size = inputBuffer.remaining()
        if (scratch.size < size) scratch = ByteArray(size)
        inputBuffer.get(scratch, 0, size)
        val output = replaceOutputBuffer(size)
        if (mono) {
            val src = ByteBuffer.wrap(scratch, 0, size).order(ByteOrder.nativeOrder())
            while (src.remaining() >= 4) {
                val mixed = ((src.short + src.short) / 2).toShort()
                output.putShort(mixed)
                output.putShort(mixed)
            }
        } else {
            output.put(scratch, 0, size)
        }
        output.flip()
    }
}
