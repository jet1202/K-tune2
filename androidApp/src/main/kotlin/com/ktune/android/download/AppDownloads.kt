package com.ktune.android.download

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Requirements
import com.ktune.android.playback.YouTubeDataSource
import com.ktune.android.playback.songUri
import com.ktune.shared.network.SmbSongs
import com.ktune.shared.download.DownloadEntry
import com.ktune.shared.download.DownloadStatus
import com.ktune.shared.download.Downloads
import com.ktune.shared.model.ResolvedStream
import com.ktune.shared.model.Song
import com.ktune.shared.settings.AppSettings
import com.ktune.shared.youtube.YouTubeMusic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.Executors

/**
 * Media3 の DownloadManager を使った曲のダウンロード。
 * ダウンロードした音声はアプリ内の「キャッシュ」（曲IDをキーにした保存場所）に置き、再生時はそこから読む。
 */
@UnstableApi
class AppDownloads(
    private val context: Context,
    youTube: YouTubeMusic,
    private val settings: AppSettings,
) : Downloads {
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = context.getSharedPreferences("download_streams", Context.MODE_PRIVATE)

    private val database = StandaloneDatabaseProvider(context)

    /** ダウンロードした音声の保存場所。自動では消さない。 */
    val cache = SimpleCache(File(context.filesDir, "downloads"), NoOpCacheEvictor(), database)

    val manager: DownloadManager = DownloadManager(
        context,
        database,
        cache,
        // ダウンロード用の音質で再生URLを取り、その音源の情報も保存しておく（音量の正規化や「詳細」で使う）
        YouTubeDataSource.Factory(youTube) { videoId ->
            youTube.resolveStream(videoId, settings.state.value.qualityDownload).also { saveStream(it) }
        },
        Executors.newFixedThreadPool(2),
    ).apply {
        maxParallelDownloads = 2
        addListener(object : DownloadManager.Listener {
            override fun onDownloadChanged(manager: DownloadManager, download: Download, finalException: Exception?) = refresh()
            override fun onDownloadRemoved(manager: DownloadManager, download: Download) = refresh()
            override fun onRequirementsStateChanged(manager: DownloadManager, requirements: Requirements, notMetRequirements: Int) = refresh()
            override fun onIdle(manager: DownloadManager) = refresh()
        })
    }

    private val _entries = MutableStateFlow<List<DownloadEntry>>(emptyList())
    override val entries: StateFlow<List<DownloadEntry>> = _entries.asStateFlow()

    /** ダウンロードが終わった曲のID。再生時にどこから読むか決めるのに使う（再生用のスレッドから読む）。 */
    @Volatile private var completed: Set<String> = emptySet()

    private var progressJob: Job? = null

    /** ダウンロードに保存した曲の情報を、変換した結果。一覧を読み直すたびに変換しないよう覚えておく。 */
    private val songs = HashMap<String, Song>()

    init {
        refresh()
        scope.launch {
            settings.state.map { it.downloadWifiOnly }.distinctUntilChanged().collect { wifiOnly ->
                manager.requirements = Requirements(if (wifiOnly) Requirements.NETWORK_UNMETERED else Requirements.NETWORK)
            }
        }
    }

    fun isDownloaded(videoId: String): Boolean = videoId in completed

    /** ダウンロードしたときの音源の情報。 */
    fun storedStream(videoId: String): ResolvedStream? =
        prefs.getString(videoId, null)?.let { runCatching { json.decodeFromString(ResolvedStream.serializer(), it) }.getOrNull() }

    private fun saveStream(stream: ResolvedStream) {
        // 再生URLは期限切れになるので保存しない
        val info = stream.copy(url = "", headers = emptyMap(), expiresAtEpochMs = null)
        prefs.edit().putString(stream.videoId, json.encodeToString(ResolvedStream.serializer(), info)).apply()
    }

    override fun download(songs: List<Song>) {
        // ダウンロード中・ダウンロード済みの曲は飛ばす（失敗した曲はやり直す）
        val skip = manager.currentDownloads.filter { it.state != Download.STATE_FAILED }.mapTo(HashSet()) { it.request.id } +
            _entries.value.filter { it.status == DownloadStatus.Completed }.map { it.song.videoId }
        // 共有フォルダの曲はダウンロードしない（もともと手元のネットワークにある）
        songs.filterNot { SmbSongs.isSmb(it.videoId) }.distinctBy { it.videoId }.forEach { song ->
            if (song.videoId in skip) return@forEach
            val request = DownloadRequest.Builder(song.videoId, songUri(song.videoId, song))
                .setCustomCacheKey(song.videoId)
                .setData(json.encodeToString(Song.serializer(), song).encodeToByteArray())
                .build()
            DownloadService.sendAddDownload(context, KtuneDownloadService::class.java, request, /* foreground = */ false)
        }
    }

    override fun remove(videoIds: Collection<String>) {
        videoIds.forEach { id ->
            DownloadService.sendRemoveDownload(context, KtuneDownloadService::class.java, id, false)
            prefs.edit().remove(id).apply()
        }
    }

    override fun removeAll() {
        DownloadService.sendRemoveAllDownloads(context, KtuneDownloadService::class.java, false)
        prefs.edit().clear().apply()
    }

    /** ダウンロードの一覧を読み直す。 */
    private fun refresh() {
        val list = mutableListOf<Pair<Download, Song>>()
        manager.downloadIndex.getDownloads().use { cursor ->
            while (cursor.moveToNext()) {
                val d = cursor.download
                if (d.state == Download.STATE_REMOVING) continue
                val song = songOf(d) ?: continue
                list += d to song
            }
        }
        val waiting = manager.notMetRequirements != 0
        _entries.value = list.sortedByDescending { it.first.startTimeMs }.map { (d, song) ->
            DownloadEntry(
                song = song,
                status = when (d.state) {
                    Download.STATE_COMPLETED -> DownloadStatus.Completed
                    Download.STATE_FAILED -> DownloadStatus.Failed
                    Download.STATE_DOWNLOADING -> if (waiting) DownloadStatus.WaitingForNetwork else DownloadStatus.Downloading
                    Download.STATE_RESTARTING -> DownloadStatus.Downloading
                    else -> if (waiting) DownloadStatus.WaitingForNetwork else DownloadStatus.Queued
                },
                progress = d.percentDownloaded.takeIf { it >= 0 }?.div(100f),
                bytes = d.bytesDownloaded,
            )
        }
        songs.keys.retainAll(list.mapTo(HashSet()) { it.first.request.id })
        completed = list.filter { it.first.state == Download.STATE_COMPLETED }.mapTo(HashSet()) { it.first.request.id }
        updateProgressPolling()
    }

    private fun songOf(download: Download): Song? = songs[download.request.id]
        ?: runCatching { json.decodeFromString(Song.serializer(), download.request.data.decodeToString()) }.getOrNull()
            ?.also { songs[download.request.id] = it }

    /** ダウンロード中は、1秒ごとに進み具合を更新する（DownloadManager は進み具合を知らせてくれないため）。 */
    private fun updateProgressPolling() {
        val active = manager.currentDownloads.any { it.state == Download.STATE_DOWNLOADING }
        if (active && progressJob?.isActive != true) {
            progressJob = scope.launch {
                while (isActive) {
                    delay(1000)
                    refresh()
                }
            }
        } else if (!active) {
            progressJob?.cancel()
            progressJob = null
        }
    }

    /** 再生用：ダウンロード済みの曲を、保存場所から読むための DataSource。 */
    fun cacheDataSourceFactory(upstream: androidx.media3.datasource.DataSource.Factory): CacheDataSource.Factory =
        CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstream)
            .setCacheWriteDataSinkFactory(null) // 再生中に書き込まない（ダウンロードした音源だけを置く）
            .setCacheKeyFactory { spec -> spec.key ?: spec.uri.lastPathSegment ?: spec.uri.toString() }
}
