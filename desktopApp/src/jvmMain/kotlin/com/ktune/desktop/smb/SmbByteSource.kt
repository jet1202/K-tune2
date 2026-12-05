package com.ktune.desktop.smb

import com.hierynomus.smbj.share.File
import com.ktune.desktop.playback.ByteSource
import com.ktune.desktop.playback.ioError

/** 共有フォルダのファイルを読む。 */
class SmbByteSource(private val file: File) : ByteSource {
    override val length: Long = file.fileInformation.standardInformation.endOfFile

    override fun read(position: Long, buffer: ByteArray, offset: Int, len: Int): Int {
        if (position >= length) return -1
        val toRead = minOf(len.toLong(), length - position, MAX_READ).toInt()
        val n = try {
            file.read(buffer, position, offset, toRead)
        } catch (e: Exception) {
            throw ioError("共有フォルダからの読み込みに失敗しました: ${e.message}", e)
        }
        return if (n <= 0) -1 else n
    }

    override fun close() {
        runCatching { file.close() }
    }

    private companion object {
        /** 1回に読む量の上限（SMB のやりとり1回分くらい）。 */
        const val MAX_READ = 512L * 1024
    }
}
