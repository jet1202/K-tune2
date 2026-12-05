package com.ktune.desktop.playback

import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile

/** 曲の音声データ。好きな位置から読める。 */
interface ByteSource : Closeable {
    /** 全体の大きさ（バイト）。分からなければ null。 */
    val length: Long?

    /** [position] から最大 [len] バイト読む。終わりなら -1。 */
    fun read(position: Long, buffer: ByteArray, offset: Int, len: Int): Int
}

/** 手元のファイル（ダウンロードした曲）。 */
class FileByteSource(path: java.io.File) : ByteSource {
    private val file = RandomAccessFile(path, "r")
    override val length: Long = file.length()

    override fun read(position: Long, buffer: ByteArray, offset: Int, len: Int): Int {
        if (position >= length) return -1
        file.seek(position)
        return file.read(buffer, offset, len)
    }

    override fun close() = file.close()
}

/**
 * [ByteSource] を FFmpeg に渡すための InputStream。
 * FFmpeg は位置を移すとき「reset してから skip」するので、mark は常に先頭とし、skip で位置だけを動かす。
 */
class SeekableInputStream(private val source: ByteSource) : InputStream() {
    var position = 0L
        private set

    override fun read(): Int {
        val one = ByteArray(1)
        return if (read(one, 0, 1) <= 0) -1 else one[0].toInt() and 0xFF
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        val n = source.read(position, b, off, len)
        if (n > 0) position += n
        return n
    }

    override fun skip(n: Long): Long {
        val target = (position + n).coerceAtLeast(0).let { t -> source.length?.let { minOf(t, it) } ?: t }
        val moved = target - position
        position = target
        return moved
    }

    override fun available(): Int = source.length?.let { (it - position).coerceIn(0, Int.MAX_VALUE.toLong()).toInt() } ?: 0

    override fun markSupported() = true

    override fun mark(readlimit: Int) {}

    override fun reset() {
        position = 0
    }

    override fun close() = source.close()
}

internal fun ioError(message: String, cause: Throwable? = null) = IOException(message, cause)
