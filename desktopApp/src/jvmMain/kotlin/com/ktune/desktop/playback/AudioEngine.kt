package com.ktune.desktop.playback

import com.ktune.shared.player.ChannelMixer
import com.ktune.shared.player.GainStage
import com.ktune.shared.player.SoftwareEqualizer
import org.bytedeco.ffmpeg.global.avutil
import org.bytedeco.javacv.FFmpegFrameGrabber
import org.bytedeco.javacv.FFmpegLogCallback
import org.bytedeco.javacv.FrameGrabber
import java.nio.FloatBuffer
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.Mixer
import javax.sound.sampled.SourceDataLine

/** 再生する曲の音声。[open] は通信などで時間がかかるので、再生用とは別のスレッドで呼ばれる。 */
class TrackRequest(
    /** 曲ごとの番号。古い曲の知らせを無視するのに使う。 */
    val token: Long,
    val startMs: Long,
    val playWhenReady: Boolean,
    /** 正規化の量（dB）。正規化しないなら null。 */
    val gainDb: () -> Double?,
    val open: () -> ByteSource,
)

/**
 * PC 版の再生部分。FFmpeg で音声をデコードし、イコライザー → 正規化・一定化 → 左右の処理 をかけて、OS の音声出力に流す。
 * 操作はどのスレッドから呼んでもよい。結果は [Listener] に、再生用のスレッドから知らせる。
 */
class AudioEngine(private val listener: Listener) {
    interface Listener {
        /** 再生中か・読み込み中かが変わった。 */
        fun onStateChanged(token: Long)

        /** 音声の形式が分かった（デコード前のチャンネル数とサンプリング周波数）。 */
        fun onFormat(token: Long, channels: Int, sampleRate: Int)

        fun onEnded(token: Long)

        fun onError(token: Long, error: Throwable)
    }

    val gain = GainStage()
    val mixer = ChannelMixer()
    val equalizer = SoftwareEqualizer()

    @Volatile var isPlaying = false
        private set
    @Volatile var isBuffering = false
        private set
    @Volatile var durationMs = 0L
        private set
    @Volatile private var currentToken = -1L

    /** 再生位置（ミリ秒）。 */
    val positionMs: Long
        get() {
            val line = line ?: return baseMs
            val rate = lineRate.takeIf { it > 0 } ?: return baseMs
            val buffered = ((line.bufferSize - line.available()) / FRAME_BYTES).toLong()
            val played = (framesWritten - buffered).coerceAtLeast(0)
            return baseMs + played * 1000 / rate
        }

    private sealed interface Command {
        class Load(val request: TrackRequest) : Command
        class Ready(val token: Long, val grabber: FFmpegFrameGrabber, val request: TrackRequest) : Command
        class Failed(val token: Long, val error: Throwable) : Command
        data object Play : Command
        data object Pause : Command
        class Seek(val ms: Long) : Command
        data object Stop : Command
        class Device(val name: String?) : Command
        data object Shutdown : Command
    }

    private val commands = LinkedBlockingQueue<Command>()
    private val opener = Executors.newSingleThreadExecutor { r -> Thread(r, "ktune-open").apply { isDaemon = true } }

    // ---- 再生用のスレッドだけが触る ----
    private var grabber: FFmpegFrameGrabber? = null
    @Volatile private var line: SourceDataLine? = null
    @Volatile private var lineRate = 0
    private var deviceName: String? = null
    @Volatile private var baseMs = 0L
    @Volatile private var framesWritten = 0L
    private var wantPlay = false
    private var pendingSeekMs: Long? = null
    private var samples = FloatArray(0)
    private var bytes = ByteArray(0)

    private val thread = Thread(::loop, "ktune-audio").apply {
        isDaemon = true
        priority = Thread.MAX_PRIORITY
        start()
    }

    init {
        // FFmpeg のログは、エラーだけを出す
        avutil.av_log_set_level(avutil.AV_LOG_ERROR)
        FFmpegLogCallback.set()
    }

    fun load(request: TrackRequest) {
        currentToken = request.token
        commands.put(Command.Load(request))
    }

    fun play() = commands.put(Command.Play)
    fun pause() = commands.put(Command.Pause)
    fun seekTo(ms: Long) = commands.put(Command.Seek(ms))
    fun stop() = commands.put(Command.Stop)

    /** 出力先（名前）。null なら OS の標準の出力。 */
    fun setDevice(name: String?) = commands.put(Command.Device(name))

    fun shutdown() {
        commands.put(Command.Shutdown)
        opener.shutdownNow()
    }

    private fun loop() {
        while (true) {
            // 鳴らしているあいだは命令を待たずにデコードを続け、それ以外は命令が来るまで眠る
            val decoding = wantPlay && grabber != null
            val cmd = if (decoding) commands.poll() else commands.take()
            if (cmd != null && !handle(cmd)) return
            if (wantPlay && grabber != null) {
                try {
                    decodeChunk()
                } catch (e: Throwable) {
                    fail(currentToken, e)
                }
            }
        }
    }

    /** false を返したら終わる。 */
    private fun handle(cmd: Command): Boolean {
        when (cmd) {
            is Command.Load -> {
                closeTrack()
                val request = cmd.request
                isBuffering = true
                isPlaying = false
                wantPlay = request.playWhenReady
                baseMs = request.startMs
                framesWritten = 0
                durationMs = 0
                pendingSeekMs = null
                line?.flush()
                notifyState(request.token)
                opener.execute { openTrack(request) }
            }
            is Command.Ready -> {
                if (cmd.token != currentToken) {
                    runCatching { cmd.grabber.release() }
                    return true
                }
                startTrack(cmd.grabber, cmd.request)
            }
            is Command.Failed -> if (cmd.token == currentToken) fail(cmd.token, cmd.error)
            Command.Play -> {
                wantPlay = true
                if (grabber != null) {
                    line?.start()
                    isPlaying = true
                }
                notifyState(currentToken)
            }
            Command.Pause -> {
                wantPlay = false
                line?.stop()
                isPlaying = false
                notifyState(currentToken)
            }
            is Command.Seek -> {
                if (grabber == null) {
                    // 読み込み中なら、読み込み後に移る
                    pendingSeekMs = cmd.ms
                    baseMs = cmd.ms
                } else {
                    seek(cmd.ms)
                }
            }
            Command.Stop -> {
                closeTrack()
                wantPlay = false
                isPlaying = false
                isBuffering = false
                notifyState(currentToken)
            }
            is Command.Device -> {
                if (cmd.name != deviceName) {
                    deviceName = cmd.name
                    // 出力先を変えたら、今の位置から開き直す
                    if (line != null) {
                        val position = positionMs
                        closeLine()
                        grabber?.let { seek(position) }
                    }
                }
            }
            Command.Shutdown -> {
                closeTrack()
                closeLine()
                return false
            }
        }
        return true
    }

    private fun openTrack(request: TrackRequest) {
        if (request.token != currentToken) return
        try {
            val source = request.open()
            if (request.token != currentToken) {
                source.close()
                return
            }
            val g = FFmpegFrameGrabber(SeekableInputStream(source), 0).apply {
                sampleMode = FrameGrabber.SampleMode.FLOAT
                sampleFormat = avutil.AV_SAMPLE_FMT_FLT
                audioChannels = 2
            }
            g.start()
            commands.put(Command.Ready(request.token, g, request))
        } catch (e: Throwable) {
            commands.put(Command.Failed(request.token, e))
        }
    }

    private fun startTrack(g: FFmpegFrameGrabber, request: TrackRequest) {
        grabber = g
        val rate = g.sampleRate.takeIf { it > 0 } ?: 48_000
        durationMs = (g.lengthInTime / 1000).coerceAtLeast(0)
        openLine(rate)
        gain.configure(rate, 2)
        gain.startItem(request.gainDb())
        equalizer.configure(rate, 2)
        equalizer.reset()
        val originalChannels = runCatching {
            g.formatContext.streams(g.audioStream).codecpar().ch_layout().nb_channels()
        }.getOrNull() ?: 2
        listener.onFormat(request.token, originalChannels, rate)
        val seekTo = pendingSeekMs ?: request.startMs
        pendingSeekMs = null
        if (seekTo > 0) seek(seekTo) else {
            baseMs = 0
            framesWritten = 0
        }
        isBuffering = false
        if (wantPlay) {
            line?.start()
            isPlaying = true
        }
        notifyState(request.token)
    }

    private fun seek(ms: Long) {
        val g = grabber ?: return
        g.setAudioTimestamp(ms.coerceAtLeast(0) * 1000)
        line?.flush()
        baseMs = ms.coerceAtLeast(0)
        framesWritten = 0
        equalizer.reset()
        notifyState(currentToken)
    }

    private fun decodeChunk() {
        val g = grabber ?: return
        val l = line ?: return
        val frame = g.grabSamples()
        if (frame == null) {
            // 最後まで鳴らしきってから知らせる
            l.drain()
            val token = currentToken
            closeTrack()
            wantPlay = false
            isPlaying = false
            notifyState(token)
            listener.onEnded(token)
            return
        }
        val buffer = frame.samples?.firstOrNull() as? FloatBuffer ?: return
        val count = buffer.remaining() and 1.inv() // 左右そろった分だけ
        if (count == 0) return
        if (samples.size < count) samples = FloatArray(count)
        buffer.get(samples, 0, count) // まとめて写すほうが速い
        for (i in 0 until count) samples[i] *= 32768f
        val frames = count / 2
        equalizer.process(samples, frames)
        gain.process(samples, frames)
        mixer.process(samples, frames)
        if (bytes.size < count * 2) bytes = ByteArray(count * 2)
        for (i in 0 until count) {
            val v = samples[i].toInt().coerceIn(-32768, 32767)
            bytes[2 * i] = v.toByte()
            bytes[2 * i + 1] = (v shr 8).toByte()
        }
        l.write(bytes, 0, count * 2)
        framesWritten += frames
    }

    private fun openLine(rate: Int) {
        if (line != null && lineRate == rate) return
        closeLine()
        val format = AudioFormat(rate.toFloat(), 16, 2, true, false)
        val info = DataLine.Info(SourceDataLine::class.java, format)
        val mixer: Mixer? = deviceName?.let { name -> AudioOutputs.find(name) }
        val l = (mixer?.getLine(info) ?: AudioSystem.getLine(info)) as SourceDataLine
        // 0.3 秒分のバッファ（短いほど操作への反応が速く、長いほど途切れにくい）
        l.open(format, rate * FRAME_BYTES * 3 / 10)
        line = l
        lineRate = rate
    }

    private fun closeLine() {
        line?.let { runCatching { it.stop(); it.flush(); it.close() } }
        line = null
        lineRate = 0
    }

    private fun closeTrack() {
        grabber?.let { g -> runCatching { g.release() } }
        grabber = null
        line?.let { runCatching { it.stop(); it.flush() } }
    }

    private fun fail(token: Long, error: Throwable) {
        closeTrack()
        wantPlay = false
        isPlaying = false
        isBuffering = false
        notifyState(token)
        listener.onError(token, error)
    }

    private fun notifyState(token: Long) = listener.onStateChanged(token)

    private companion object {
        /** 16bit・2チャンネルの1フレームのバイト数。 */
        const val FRAME_BYTES = 4
    }
}

/** 音声の出力先（スピーカー・ヘッドホンなど）。 */
object AudioOutputs {
    private val lineInfo = DataLine.Info(SourceDataLine::class.java, AudioFormat(48_000f, 16, 2, true, false))

    /** 音を出せる出力先の名前。 */
    fun names(): List<String> = AudioSystem.getMixerInfo()
        .filter { info -> runCatching { AudioSystem.getMixer(info).isLineSupported(lineInfo) }.getOrDefault(false) }
        .map { it.name }
        .distinct()

    fun find(name: String): Mixer? = AudioSystem.getMixerInfo().firstOrNull { it.name == name }?.let(AudioSystem::getMixer)
}
