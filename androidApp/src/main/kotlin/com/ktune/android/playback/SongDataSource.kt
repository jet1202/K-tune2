package com.ktune.android.playback

import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import com.ktune.android.download.AppDownloads
import com.ktune.shared.youtube.YouTubeMusic

/**
 * 曲を開くときに、ダウンロード済みなら保存した音声から、そうでなければ YouTube から読む。
 */
@UnstableApi
class SongDataSource private constructor(
    private val downloads: AppDownloads,
    private val online: DataSource.Factory,
    private val offline: DataSource.Factory,
) : DataSource {

    class Factory(youTube: YouTubeMusic, private val downloads: AppDownloads) : DataSource.Factory {
        private val online = YouTubeDataSource.Factory(youTube)
        private val offline = downloads.cacheDataSourceFactory(online)
        override fun createDataSource(): DataSource = SongDataSource(downloads, online, offline)
    }

    private val listeners = mutableListOf<TransferListener>()
    private var current: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        listeners += transferListener
    }

    override fun open(dataSpec: DataSpec): Long {
        val videoId = dataSpec.uri.lastPathSegment
        val source = (if (videoId != null && downloads.isDownloaded(videoId)) offline else online).createDataSource()
        listeners.forEach(source::addTransferListener)
        current = source
        return source.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = current!!.read(buffer, offset, length)

    override fun getUri(): Uri? = current?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = current?.responseHeaders ?: emptyMap()

    override fun close() {
        try {
            current?.close()
        } finally {
            current = null
        }
    }
}
