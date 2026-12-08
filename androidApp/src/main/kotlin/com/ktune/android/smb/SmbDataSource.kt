package com.ktune.android.smb

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec
import com.hierynomus.smbj.share.File
import com.ktune.shared.i18n.tr
import com.ktune.shared.network.SmbSongs
import java.io.IOException

/**
 * 共有フォルダの曲（曲 ID "smb:…"）を読む DataSource。
 * ファイルを開いたまま、要求された位置から順に読む（シークにも対応）。
 */
@UnstableApi
class SmbDataSource(private val shares: SmbShares) : BaseDataSource(/* isNetwork = */ true) {
    private var uri: Uri? = null
    private var file: File? = null
    private var position = 0L
    private var remaining = 0L
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        transferInitializing(dataSpec)
        val (serverId, path) = parse(dataSpec.uri) ?: throw IOException(tr("共有フォルダの曲の場所が読めません: ${dataSpec.uri}", "Can't read the shared folder song location: ${dataSpec.uri}", "تتعذّر قراءة موقع أغنية المجلد المشترك: ${dataSpec.uri}", "Ne eblas legi la lokon de kanto en komuna dosierujo: ${dataSpec.uri}"))
        val f = try {
            shares.openFile(serverId, path)
        } catch (e: Exception) {
            throw IOException(tr("共有フォルダのファイルを開けませんでした: ${e.message}", "Couldn't open the shared folder file: ${e.message}", "تعذّر فتح ملف المجلد المشترك: ${e.message}", "Ne eblis malfermi la dosieron en la komuna dosierujo: ${e.message}"), e)
        }
        file = f
        val size = f.fileInformation.standardInformation.endOfFile
        position = dataSpec.position
        if (position > size) throw IOException(tr("読み込み位置がファイルの外です", "Read position is outside the file", "موضع القراءة خارج الملف", "Lega pozicio estas ekster la dosiero"))
        remaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) dataSpec.length else size - position
        opened = true
        transferStarted(dataSpec)
        return remaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (remaining <= 0) return C.RESULT_END_OF_INPUT
        val toRead = minOf(length.toLong(), remaining, MAX_READ).toInt()
        val read = try {
            (file ?: throw IOException(tr("開く前に読もうとしました", "Tried to read before opening", "محاولة قراءة قبل الفتح", "Provis legi antaŭ malfermo"))).read(buffer, position, offset, toRead)
        } catch (e: Exception) {
            throw IOException(tr("共有フォルダからの読み込みに失敗しました: ${e.message}", "Reading from the shared folder failed: ${e.message}", "فشلت القراءة من المجلد المشترك: ${e.message}", "Legado el la komuna dosierujo malsukcesis: ${e.message}"), e)
        }
        if (read <= 0) return C.RESULT_END_OF_INPUT
        position += read
        remaining -= read
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        try {
            file?.let { runCatching { it.close() } }
        } finally {
            file = null
            if (opened) {
                opened = false
                transferEnded()
            }
        }
    }

    companion object {
        const val SCHEME = "ktune-smb"

        /** 1回に読む量の上限（SMB のやりとり1回分くらい）。 */
        private const val MAX_READ = 512L * 1024

        /** 曲 ID から、再生用の URI を作る。 */
        fun uriOf(videoId: String): Uri = Uri.Builder().scheme(SCHEME).authority("song").appendQueryParameter("id", videoId).build()

        fun parse(uri: Uri): Pair<String, String>? = uri.getQueryParameter("id")?.let(SmbSongs::parse)
    }
}
