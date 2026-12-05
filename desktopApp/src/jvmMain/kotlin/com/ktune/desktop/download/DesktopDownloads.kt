package com.ktune.desktop.download

import com.ktune.desktop.playback.HttpByteSource
import com.ktune.shared.download.DownloadEntry
import com.ktune.shared.download.DownloadStatus
import com.ktune.shared.download.Downloads
import com.ktune.shared.model.ResolvedStream
import com.ktune.shared.model.Song
import com.ktune.shared.network.SmbSongs
import com.ktune.shared.settings.AppSettings
import com.ktune.shared.storage.KeyValueStore
import com.ktune.shared.util.decodeOrNull
import com.ktune.shared.util.runCatchingCancellable
import com.ktune.shared.youtube.YouTubeMusic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream

/**
 * PC 版の曲のダウンロード。音声はアプリのデータの場所の downloads フォルダに、曲 ID の名前で置く。
 * 一覧（曲の情報・状態・音源の情報）は [store] に保存し、途中で終了したものは次の起動で続きからやり直す。
 * Wi-Fi かどうかは PC では見分けられないので、「Wi-Fi のときだけ」の設定にかかわらずダウンロードする。
 */
class DesktopDownloads(
    private val youTube: YouTubeMusic,
    private val settings: AppSettings,
    private val store: KeyValueStore,
    private val dir: File,
) : Downloads {
    /** 保存する状態（名前はファイルに書く値）。 */
    @Serializable
    private enum class State {
        @SerialName("queued") Queued,
        @SerialName("running") Running,
        @SerialName("done") Done,
        @SerialName("failed") Failed,
    }

    @Serializable
    private data class Record(
        val song: Song,
        val status: State,
        val bytes: Long = 0,
        val total: Long? = null,
        val startedAt: Long,
        /** ダウンロードしたときの音源の情報（再生URLは除く）。正規化と「詳細」で使う。 */
        val stream: ResolvedStream? = null,
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val parallel = Semaphore(2)
    private val jobs = mutableMapOf<String, Job>()

    /** 曲 ID ごとの記録。読み書きは lock の中で行う。 */
    private val records = LinkedHashMap<String, Record>()
    private val lock = Any()

    private val _entries = MutableStateFlow<List<DownloadEntry>>(emptyList())
    override val entries: StateFlow<List<DownloadEntry>> = _entries.asStateFlow()

    /** ダウンロードが終わった曲の ID（再生用のスレッドから読む）。 */
    @Volatile private var completed: Set<String> = emptySet()

    init {
        dir.mkdirs()
        val saved = json.decodeOrNull(ListSerializer(Record.serializer()), store.getString(KEY)).orEmpty()
        synchronized(lock) {
            saved.forEach { r ->
                // 終わっていたはずなのにファイルが無いものは、やり直す
                val fixed = if (r.status == State.Done && !fileOf(r.song.videoId).exists()) r.copy(status = State.Queued, bytes = 0) else r
                records[r.song.videoId] = fixed
            }
        }
        publish(save = true)
        // 途中だったものを続ける
        synchronized(lock) { records.values.filter { it.status == State.Queued || it.status == State.Running }.map { it.song.videoId } }
            .forEach(::start)
    }

    fun isDownloaded(videoId: String): Boolean = videoId in completed

    /** ダウンロードした音声のファイル。 */
    fun fileOf(videoId: String): File = File(dir, safeName(videoId) + ".audio")

    /** ダウンロードしたときの音源の情報。 */
    fun storedStream(videoId: String): ResolvedStream? = synchronized(lock) { records[videoId]?.stream }

    override fun download(songs: List<Song>) {
        val added = mutableListOf<String>()
        synchronized(lock) {
            // 共有フォルダの曲はダウンロードしない（もともと手元のネットワークにある）
            songs.filterNot { SmbSongs.isSmb(it.videoId) }.distinctBy { it.videoId }.forEach { song ->
                val existing = records[song.videoId]
                if (existing != null && existing.status != State.Failed) return@forEach
                records.remove(song.videoId)
                records[song.videoId] = Record(song, State.Queued, startedAt = System.currentTimeMillis())
                added += song.videoId
            }
        }
        publish(save = true)
        added.forEach(::start)
    }

    override fun remove(videoIds: Collection<String>) {
        synchronized(lock) {
            videoIds.forEach { id ->
                jobs.remove(id)?.cancel()
                records.remove(id)
            }
        }
        videoIds.forEach(::deleteFiles)
        publish(save = true)
    }

    override fun removeAll() {
        val ids = synchronized(lock) { records.keys.toList() }
        remove(ids)
        dir.listFiles()?.forEach { it.delete() }
    }

    private fun start(videoId: String) {
        synchronized(lock) {
            if (jobs[videoId]?.isActive == true) return
            jobs[videoId] = scope.launch {
                parallel.withPermit { run(videoId) }
            }
        }
    }

    private suspend fun run(videoId: String) {
        val song = synchronized(lock) { records[videoId]?.song } ?: return
        update(videoId) { it.copy(status = State.Running) }
        val part = File(dir, safeName(videoId) + ".part")
        val result = runCatchingCancellable {
            // ダウンロード用の音質で取得する
            youTube.rememberSong(song)
            val stream = youTube.resolveStream(videoId, settings.state.value.qualityDownload)
            update(videoId) { it.copy(stream = stream.copy(url = "", headers = emptyMap(), expiresAtEpochMs = null), total = stream.contentLength) }
            val source = HttpByteSource(stream) {
                youTube.invalidateStream(videoId)
                youTube.resolveStream(videoId, settings.state.value.qualityDownload)
            }
            source.use {
                FileOutputStream(part).use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var position = 0L
                    var lastPublish = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = source.read(position, buffer, 0, buffer.size)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        position += n
                        val now = System.currentTimeMillis()
                        if (now - lastPublish > 500) {
                            lastPublish = now
                            update(videoId, save = false) { it.copy(bytes = position) }
                        }
                    }
                    update(videoId, save = false) { it.copy(bytes = position) }
                }
            }
            val target = fileOf(videoId)
            target.delete()
            if (!part.renameTo(target)) error("ファイルを保存できませんでした")
        }
        if (result.isSuccess) {
            update(videoId) { it.copy(status = State.Done, bytes = fileOf(videoId).length()) }
        } else {
            part.delete()
            update(videoId) { it.copy(status = State.Failed) }
        }
        synchronized(lock) { jobs.remove(videoId) }
    }

    private fun update(videoId: String, save: Boolean = true, transform: (Record) -> Record) {
        synchronized(lock) {
            val r = records[videoId] ?: return
            records[videoId] = transform(r)
        }
        publish(save)
    }

    private fun publish(save: Boolean) {
        val snapshot = synchronized(lock) { records.values.toList() }
        if (save) store.putString(KEY, json.encodeToString(ListSerializer(Record.serializer()), snapshot))
        completed = snapshot.filter { it.status == State.Done }.mapTo(HashSet()) { it.song.videoId }
        _entries.value = snapshot.sortedByDescending { it.startedAt }.map { r ->
            DownloadEntry(
                song = r.song,
                status = when (r.status) {
                    State.Done -> DownloadStatus.Completed
                    State.Failed -> DownloadStatus.Failed
                    State.Running -> DownloadStatus.Downloading
                    State.Queued -> DownloadStatus.Queued
                },
                progress = r.total?.takeIf { it > 0 }?.let { (r.bytes.toFloat() / it).coerceIn(0f, 1f) }
                    ?: if (r.status == State.Done) 1f else null,
                bytes = r.bytes,
            )
        }
    }

    private fun deleteFiles(videoId: String) {
        fileOf(videoId).delete()
        File(dir, safeName(videoId) + ".part").delete()
    }

    /** ファイル名に使えない文字を除く（曲 ID は英数字と - _ だけのはずだが念のため）。 */
    private fun safeName(videoId: String) = videoId.replace(UNSAFE_CHARS, "_")

    private companion object {
        const val KEY = "downloads"
        val UNSAFE_CHARS = Regex("[^A-Za-z0-9_-]")
    }
}
