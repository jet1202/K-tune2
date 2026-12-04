package com.ktune.shared.download

import com.ktune.shared.model.Song
import kotlinx.coroutines.flow.StateFlow

enum class DownloadStatus {
    /** 順番待ち。 */
    Queued,
    /** Wi-Fi など、ダウンロードできる回線を待っている。 */
    WaitingForNetwork,
    Downloading,
    Completed,
    Failed,
}

data class DownloadEntry(
    val song: Song,
    val status: DownloadStatus,
    /** 0〜1。分からなければ null。 */
    val progress: Float?,
    val bytes: Long,
)

/** 曲のダウンロード。プラットフォームごとに実装する（Android では Media3 の DownloadManager）。 */
interface Downloads {
    /** ダウンロード済み・ダウンロード中の曲。新しいものが先。 */
    val entries: StateFlow<List<DownloadEntry>>

    /** 曲をダウンロードする。すでにある曲は飛ばす（失敗した曲はやり直す）。 */
    fun download(songs: List<Song>)

    fun remove(videoIds: Collection<String>)

    fun removeAll()
}
