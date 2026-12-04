package com.ktune.shared.youtube

import com.ktune.shared.model.AccountInfo
import com.ktune.shared.model.AuthSession
import com.ktune.shared.model.CollectionPage
import com.ktune.shared.model.CommentPage
import com.ktune.shared.lyrics.LrcLib
import com.ktune.shared.lyrics.Lyrics
import com.ktune.shared.model.HomeSection
import com.ktune.shared.model.MusicItem
import com.ktune.shared.model.ResolvedStream
import com.ktune.shared.model.Song
import com.ktune.shared.network.createHttpClient
import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.cipher.PlayerConfigRepository
import com.metrolist.innertubex.cipher.RemotePlayerConfigStore
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.AudioQuality
import com.ktune.shared.settings.SourceIds
import com.ktune.shared.settings.StreamQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import com.metrolist.innertubex.models.YouTubeClient
import io.ktor.client.HttpClient
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlin.time.Clock

/**
 * YouTube Musicとの通信をまとめたクラス。
 * 通信・再生URLの解決はInnerTubeX（GPL-3.0）に任せ、レスポンスの解析だけ自前で行う。
 */
class YouTubeMusic(
    private val httpClient: HttpClient = createHttpClient(),
    /** 暗号解読のヒント（Faraday）を保存する場所。Metrolistと同じ仕組みで、2回目以降の起動が速くなる。 */
    playerConfigRepository: PlayerConfigRepository = PlayerConfigRepository.disabled(),
) {
    private val innerTube = InnerTube(httpClient).apply { locale = systemYouTubeLocale() }
    private val client = YouTubeClient.WEB_REMIX
    private val json = Json { ignoreUnknownKeys = true }

    private val configStore = RemotePlayerConfigStore(httpClient, playerConfigRepository)
    private val cipher = YouTubeCipherService(httpClient, configStore)
    private val extractor = InnerTubeExtractor(
        configParser = YtConfigParserImpl(httpClient, innerTube, configStore, cipherService = cipher),
        cipherService = cipher,
        innerTube = innerTube,
    )

    private val _session = MutableStateFlow<AuthSession?>(null)
    val session: StateFlow<AuthSession?> = _session.asStateFlow()

    val isLoggedIn: Boolean get() = _session.value != null

    // ---------- ログイン ----------

    fun applySession(session: AuthSession?) {
        innerTube.cookie = session?.cookie
        innerTube.visitorData = session?.visitorData
        innerTube.dataSyncId = session?.dataSyncId
        session?.authUser?.takeIf { it.isNotBlank() }?.let { innerTube.authUser = it }
        innerTube.useLoginForBrowse = session != null
        _session.value = session
        scope.launch { streamMutex.withLock { streamCache.clear() } }
        // ログイン状態が変わると使える再生方式も変わるので、準備をやり直す
        prewarmJob?.cancel()
        prewarm()
    }

    suspend fun account(): AccountInfo? {
        if (!isLoggedIn) return null
        return Parsers.account(innerTube.accountMenu(client).json())
    }

    // ---------- 一覧の取得 ----------

    suspend fun home(): List<HomeSection> =
        Parsers.home(innerTube.browse(client, browseId = "FEmusic_home", setLogin = isLoggedIn).json())

    suspend fun libraryPlaylists(): List<MusicItem.CollectionItem> {
        check(isLoggedIn) { "ログインが必要です" }
        val first = innerTube.browse(client, browseId = "FEmusic_liked_playlists", setLogin = true).json()
        val items = Parsers.libraryPlaylists(first).toMutableList()
        var token = Parsers.continuation(first)
        var pages = 0
        while (token != null && pages++ < 10) {
            val next = innerTube.browse(client, continuation = token, setLogin = true).json()
            items += Parsers.libraryPlaylists(next)
            token = Parsers.continuation(next)
        }
        return items.distinctBy { it.browseId }
    }

    suspend fun collection(browseId: String): CollectionPage =
        Parsers.collection(innerTube.browse(client, browseId = browseId, setLogin = isLoggedIn).json())

    suspend fun collectionMore(continuation: String): Pair<List<Song>, String?> =
        Parsers.collectionContinuation(
            innerTube.browse(client, continuation = continuation, setLogin = isLoggedIn).json(),
        )

    /** プレイリストの残り（まだ読み込んでいない部分）をすべて取得する。 */
    suspend fun collectionRest(continuation: String?, maxPages: Int = 30): List<Song> {
        val songs = mutableListOf<Song>()
        var token = continuation
        var pages = 0
        while (token != null && pages++ < maxPages) {
            val (more, next) = collectionMore(token)
            songs += more
            token = next
        }
        return songs
    }

    suspend fun search(query: String): List<HomeSection> =
        Parsers.search(innerTube.search(client, query = query, setLogin = isLoggedIn).json())

    suspend fun searchSuggestions(input: String): List<String> =
        if (input.isBlank()) emptyList()
        else Parsers.searchSuggestions(innerTube.getSearchSuggestions(client, input).json())

    /** 1曲から始まる「ラジオ」の再生キュー。 */
    suspend fun radio(videoId: String): List<Song> =
        Parsers.watchQueue(innerTube.next(client, videoId = videoId, playlistId = "RDAMVM$videoId").json())

    // ---------- 歌詞 ----------

    private val lrcLib = LrcLib(httpClient)
    private val lyricsCache = mutableMapOf<String, Lyrics?>()
    private val lyricsMutex = Mutex()

    /** 歌詞を探す順番（設定の「歌詞の取得元」で有効なもの）。 */
    var lyricsSourcesProvider: () -> List<String> = { SourceIds.lyricsBuiltins }

    /** 順番に関係なく、同期歌詞を優先するか。 */
    var preferSyncedLyricsProvider: () -> Boolean = { true }

    /**
     * 曲の歌詞。設定の順番で取得元を試す。「同期歌詞を優先」なら、
     * 同期歌詞が見つかるまで次の取得元も試し、なければ最初に見つかった歌詞を使う。
     * 見つからなければ null。
     */
    suspend fun lyrics(song: Song): Lyrics? {
        val order = lyricsSourcesProvider()
        val preferSynced = preferSyncedLyricsProvider()
        val key = song.videoId + "|" + order.joinToString(",") + "|" + preferSynced
        lyricsMutex.withLock { if (key in lyricsCache) return lyricsCache[key] }
        val orderText = order.joinToString(" → ") { SourceIds.lyricsLabel(it) }.ifBlank { "なし（すべてオフ）" }
        var firstPlain: Pair<Int, Lyrics>? = null
        var result: Lyrics? = null
        for ((index, id) in order.withIndex()) {
            val found = runCatching {
                when (id) {
                    SourceIds.LRCLIB -> lrcLib.find(song)
                    SourceIds.YT_MUSIC -> youTubeMusicLyrics(song.videoId)
                    else -> null
                }
            }.getOrNull()?.takeUnless { l -> l.lines.all { it.text.isBlank() } } ?: continue
            if (found.synced || !preferSynced) {
                val reason = when {
                    index == 0 -> "優先順位が1番目の取得元で見つかったため"
                    found.synced && preferSynced && firstPlain != null -> "上位の取得元には同期していない歌詞しかなく、同期歌詞を優先したため"
                    else -> "上位の取得元に見つからなかったため（${index + 1}番目）"
                }
                result = found.withDetail("選んだ理由", reason)
                break
            }
            if (firstPlain == null) firstPlain = index to found
        }
        if (result == null) {
            result = firstPlain?.let { (index, l) ->
                l.withDetail("選んだ理由", "同期歌詞はどこにもなかったため、歌詞が見つかった中でいちばん優先順位の高いもの（${index + 1}番目）")
            }
        }
        result = result?.withDetail("探した順番", orderText)
        lyricsMutex.withLock { lyricsCache[key] = result }
        return result
    }

    private suspend fun youTubeMusicLyrics(videoId: String): Lyrics? {
        val next = innerTube.next(client, videoId = videoId).json()
        val browseId = ExtraParsers.lyricsBrowseId(next) ?: return null
        return ExtraParsers.lyrics(innerTube.browse(client, browseId = browseId, setLogin = isLoggedIn).json())
    }

    // ---------- コメント ----------

    /** 曲（動画）のコメントの最初のページ。コメントがオフなら空。 */
    suspend fun comments(videoId: String): CommentPage {
        val page = innerTube.next(YouTubeClient.WEB, videoId = videoId).json()
        val token = ExtraParsers.commentsToken(page) ?: return CommentPage(emptyList(), null)
        return moreComments(token)
    }

    suspend fun moreComments(continuation: String): CommentPage =
        ExtraParsers.comments(innerTube.next(YouTubeClient.WEB, continuation = continuation).json())

    // ---------- 再生URLの解決 ----------

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    // 曲IDと音質ごとに覚えておく（再生とダウンロードで音質が違うことがある）
    private data class StreamKey(val videoId: String, val quality: StreamQuality, val sources: String)
    private val streamCache = mutableMapOf<StreamKey, ResolvedStream>()
    private val inFlight = mutableMapOf<StreamKey, Deferred<ResolvedStream>>()
    private val streamMutex = Mutex()
    private var prewarmJob: Job? = null

    /**
     * 再生の準備（プレイヤーのスクリプトの取得・解析など）を先に済ませる。
     * これをしないと、起動して最初の1曲の再生開始に10秒以上かかる。
     */
    fun prewarm() {
        if (prewarmJob?.isActive == true) return
        prewarmJob = scope.launch { runCatching { extractor.prewarm() } }
    }

    /** 次に再生する曲のURLを、裏で先に取得しておく。 */
    fun preload(videoId: String) {
        scope.launch { runCatching { resolveStream(videoId) } }
    }

    /**
     * 再生URLを取得する。同じ曲を同時に頼まれても通信は1回だけで、
     * 別の曲どうしは並行して取得する。
     */
    suspend fun resolveStream(videoId: String, quality: StreamQuality = qualityProvider()): ResolvedStream {
        val sources = songSourcesProvider()
        val key = StreamKey(videoId, quality, sources.joinToString(",") { it.signature })
        val job = streamMutex.withLock {
            val now = Clock.System.now().toEpochMilliseconds()
            streamCache[key]
                ?.takeIf { (it.expiresAtEpochMs ?: Long.MAX_VALUE) - now > 60_000 }
                ?.let { return it }
            inFlight[key] ?: scope.async { resolveFromSources(videoId, quality, sources) }.also { inFlight[key] = it }
        }
        try {
            val resolved = job.await()
            streamMutex.withLock { streamCache[key] = resolved }
            return resolved
        } finally {
            streamMutex.withLock { if (inFlight[key] === job && job.isCompleted) inFlight.remove(key) }
        }
    }

    /**
     * 今の通信状態で使う音質。Android では Wi-Fi かモバイルデータかで設定を切り替える。
     */
    var qualityProvider: () -> StreamQuality = { StreamQuality.High }

    /** 曲の音声を取る順番（設定の「曲の取得元」で有効なもの）。 */
    var songSourcesProvider: () -> List<StreamSource> = { listOf(StreamSource.YouTubeMusic, StreamSource.YouTube) }

    /** 曲名やアーティスト名（アドオンや、音源版・MV版を探すのに使う）。再生キューに入れた曲を覚えておく。 */
    private val songHints = mutableMapOf<String, Song>()

    fun rememberSong(song: Song) {
        if (song.title.isBlank()) return
        scope.launch { streamMutex.withLock { songHints[song.videoId] = song } }
    }

    private val versionCache = mutableMapOf<Pair<String, Boolean>, String?>()
    private val addonClient = SongAddonClient(httpClient)

    /** 取得元を順番に試す。 */
    private suspend fun resolveFromSources(videoId: String, quality: StreamQuality, sources: List<StreamSource>): ResolvedStream {
        if (sources.isEmpty()) error("曲の取得元がすべてオフになっています（設定 → 曲の取得元）")
        val hint = streamMutex.withLock { songHints[videoId] }
        var original: Result<YouTubeAudio>? = null
        suspend fun original(): YouTubeAudio =
            (original ?: runCatching { extractYouTube(videoId, quality) }.also { original = it }).getOrThrow()
        val failures = mutableListOf<String>()
        for ((index, source) in sources.withIndex()) {
            val note = if (index == 0) null else "上位の取得元（${failures.joinToString("、")}）で取得できなかったため"
            try {
                val resolved = when (source) {
                    StreamSource.YouTubeMusic, StreamSource.YouTube -> {
                        val wantSong = source == StreamSource.YouTubeMusic
                        val base = runCatching { original() }.getOrNull()
                        if (base != null && base.isSong(wantSong)) {
                            base.stream
                        } else {
                            // 曲そのものが求める版でなければ、同じ曲の音源版・MV版を探す
                            val info = hint ?: base?.asSong(videoId) ?: error("曲の情報がありません")
                            val otherId = findVersion(info, wantSong) ?: error("見つかりませんでした")
                            val other = extractYouTube(otherId, quality)
                            if (!other.isSong(wantSong)) error("見つかりませんでした")
                            other.stream.copy(videoId = videoId, sourceVideoId = otherId)
                        }
                    }
                    is StreamSource.Addon -> {
                        val info = hint ?: runCatching { original() }.getOrNull()?.asSong(videoId) ?: Song(videoId, "", "")
                        addonClient.resolve(source, info) ?: error("見つかりませんでした")
                    }
                }
                return resolved.copy(
                    videoId = videoId,
                    quality = quality.name,
                    sourceId = source.id,
                    sourceLabel = source.label,
                    sourceNote = note,
                )
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                failures += source.label
            }
        }
        // どれも駄目なら、元の動画の取得の失敗理由を伝える
        original?.exceptionOrNull()?.let { throw it }
        error("どの取得元からも取得できませんでした（${failures.joinToString("、")}）")
    }

    /** YouTube から取った音声と、その動画の種類（音源・MVなど）。 */
    private class YouTubeAudio(
        val stream: ResolvedStream,
        val musicVideoType: String?,
        val title: String?,
        val author: String?,
        val durationSeconds: Long?,
    ) {
        /** 音源版（曲）か。MV やユーザーの動画なら false。種類がわからなければどちらとしても使う。 */
        fun isSong(wantSong: Boolean): Boolean {
            val type = musicVideoType ?: return true
            val isVideo = type == "MUSIC_VIDEO_TYPE_OMV" || type == "MUSIC_VIDEO_TYPE_UGC"
            return if (wantSong) !isVideo else isVideo
        }

        fun asSong(videoId: String): Song? = title?.let {
            Song(videoId, it, author?.removeSuffix(" - Topic").orEmpty(), durationText = durationSeconds?.let { s -> "${s / 60}:${(s % 60).toString().padStart(2, '0')}" })
        }
    }

    /**
     * 同じ曲の音源版（[wantSong]）または MV 版を、YouTube Music の検索で探す。
     * 曲名とアーティスト名が合うものだけを使う。
     */
    private suspend fun findVersion(song: Song, wantSong: Boolean): String? {
        val cacheKey = song.videoId to wantSong
        streamMutex.withLock { if (cacheKey in versionCache) return versionCache[cacheKey] }
        val title = LrcLib.cleanTitle(song.title)
        val artist = song.artists.split(",", "、", "&").first().trim()
        val params = if (wantSong) SEARCH_SONGS else SEARCH_VIDEOS
        val results = innerTube.search(client, query = "$title $artist".trim(), params = params, setLogin = isLoggedIn).json()
        val candidates = Parsers.search(results).flatMap { it.items }.filterIsInstance<MusicItem.SongItem>().map { it.song }
        val found = candidates.firstOrNull { c -> c.videoId != song.videoId && sameSong(song, title, artist, c) }?.videoId
        streamMutex.withLock { versionCache[cacheKey] = found }
        return found
    }

    private fun sameSong(original: Song, title: String, artist: String, candidate: Song): Boolean {
        fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
        val a = norm(title)
        val b = norm(LrcLib.cleanTitle(candidate.title))
        if (a.isEmpty() || b.isEmpty()) return false
        val titleOk = a == b || (a.length >= 3 && b.contains(a)) || (b.length >= 3 && a.contains(b))
        val artistOk = artist.isBlank() || norm(candidate.artists).contains(norm(artist)) ||
            norm(candidate.title).contains(norm(artist)) || norm(artist).contains(norm(candidate.artists).ifEmpty { "-" })
        // 長さが大きく違うものは、予告編やショート版など別物とみなす（MV は前後に映像が付くので少し長め）
        val d1 = LrcLib.parseDurationSec(original.durationText)
        val d2 = LrcLib.parseDurationSec(candidate.durationText)
        val durationOk = d1 == null || d2 == null || d2.toDouble() / d1 in 0.8..1.6
        return titleOk && artistOk && durationOk && original.videoId != candidate.videoId
    }

    private val videoTypeCache = mutableMapOf<String, String?>()

    /**
     * 動画の種類（MUSIC_VIDEO_TYPE_ATV＝音源、_OMV＝公式MV、_UGC＝ユーザーの動画 など）。
     * 再生URLの取得に使うクライアントによっては返ってこないので、YouTube Music の情報から調べる。
     */
    private suspend fun musicVideoTypeOf(videoId: String): String? {
        streamMutex.withLock { if (videoId in videoTypeCache) return videoTypeCache[videoId] }
        val fromPlayer = runCatching {
            innerTube.player(client, videoId).json().findFirst("videoDetails")?.get("musicVideoType").str
        }.getOrNull()
        val type = fromPlayer ?: runCatching {
            innerTube.next(client, videoId = videoId, playlistId = "RDAMVM$videoId").json()
                .findAll("playlistPanelVideoRenderer")
                .firstOrNull { it["videoId"].str == videoId }
                ?.findFirst("musicVideoType").str
        }.getOrNull()
        streamMutex.withLock { videoTypeCache[videoId] = type }
        return type
    }

    private suspend fun extractYouTube(videoId: String, quality: StreamQuality): YouTubeAudio = coroutineScope {
        // 種類の確認は、再生URLの取得と同時に進める
        val typeJob = async { musicVideoTypeOf(videoId) }
        val audio = extractYouTubeStream(videoId, quality)
        if (audio.musicVideoType != null) {
            typeJob.cancel()
            audio
        } else {
            YouTubeAudio(audio.stream, typeJob.await(), audio.title, audio.author, audio.durationSeconds)
        }
    }

    private suspend fun extractYouTubeStream(videoId: String, quality: StreamQuality): YouTubeAudio {
        val excluded = mutableSetOf<String>()
        repeat(3) {
            val stream = extractor.extract(
                videoId = videoId,
                hints = ContentHints(wantVideo = false),
                excludedClients = excluded,
                audioQuality = when (quality) {
                    StreamQuality.High -> AudioQuality.HIGH
                    StreamQuality.Auto -> AudioQuality.AUTO
                    StreamQuality.Low -> AudioQuality.LOW
                },
            ) ?: error("再生できるストリームが見つかりませんでした")

            // SABR方式（独自の分割配信）はまだ未対応なので、別のクライアントで取り直す
            if (stream.sabrBootstrap != null || stream.audioUrl.isBlank()) {
                excluded += stream.profileId
                return@repeat
            }
            val meta = stream.mediaMetadata
            return YouTubeAudio(ResolvedStream(
                videoId = videoId,
                url = stream.audioUrl,
                headers = stream.headers,
                contentLength = stream.contentLengthBytes,
                mimeType = stream.mimeType,
                chunkSize = stream.rangeChunkSizeBytes.coerceIn(256L * 1024, 1024L * 1024),
                expiresAtEpochMs = stream.expiresAt?.toEpochMilliseconds(),
                loudnessDb = stream.loudnessDb ?: stream.perceptualLoudnessDb,
                quality = quality.name,
                itag = stream.itag,
                codecs = stream.codecs,
                bitrate = stream.bitrate,
                sampleRate = stream.sampleRate,
                clientName = stream.clientName,
            ), meta?.musicVideoType, meta?.title, meta?.author, meta?.durationSeconds)
        }
        error("対応している形式のストリームが見つかりませんでした")
    }

    /** URLの期限切れ（HTTP 403など）のときに呼び、次回は取り直す。 */
    suspend fun invalidateStream(videoId: String) {
        streamMutex.withLock { streamCache.keys.removeAll { it.videoId == videoId } }
    }

    private companion object {
        /** 検索の絞り込み（曲だけ・動画だけ）。 */
        const val SEARCH_SONGS = "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D"
        const val SEARCH_VIDEOS = "EgWKAQIQAWoKEAkQChAFEAMQBA%3D%3D"
    }

    fun close() {
        scope.cancel()
        innerTube.close()
        httpClient.close()
    }

    private suspend fun HttpResponse.json(): JsonElement {
        val body = bodyAsText()
        if (!status.isSuccess()) error("YouTube Music の通信に失敗しました (HTTP ${status.value})")
        return json.parseToJsonElement(body)
    }
}
