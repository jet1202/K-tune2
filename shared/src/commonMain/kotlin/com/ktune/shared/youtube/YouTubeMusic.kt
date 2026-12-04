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

    /**
     * 曲の歌詞。再生位置に合わせて流せる同期歌詞（LRCLIB）を優先し、
     * なければ YouTube Music の歌詞を使う。見つからなければ null。
     */
    suspend fun lyrics(song: Song): Lyrics? {
        lyricsMutex.withLock { if (song.videoId in lyricsCache) return lyricsCache[song.videoId] }
        val fromLrcLib = runCatching { lrcLib.find(song) }.getOrNull()
        val result = if (fromLrcLib?.synced == true) {
            fromLrcLib
        } else {
            runCatching { youTubeMusicLyrics(song.videoId) }.getOrNull() ?: fromLrcLib
        }
        lyricsMutex.withLock { lyricsCache[song.videoId] = result }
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
    private val streamCache = mutableMapOf<Pair<String, StreamQuality>, ResolvedStream>()
    private val inFlight = mutableMapOf<Pair<String, StreamQuality>, Deferred<ResolvedStream>>()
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
        val key = videoId to quality
        val job = streamMutex.withLock {
            val now = Clock.System.now().toEpochMilliseconds()
            streamCache[key]
                ?.takeIf { (it.expiresAtEpochMs ?: Long.MAX_VALUE) - now > 60_000 }
                ?.let { return it }
            inFlight[key] ?: scope.async { extract(videoId, quality) }.also { inFlight[key] = it }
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

    private suspend fun extract(videoId: String, quality: StreamQuality): ResolvedStream {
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
            return ResolvedStream(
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
            )
        }
        error("対応している形式のストリームが見つかりませんでした")
    }

    /** URLの期限切れ（HTTP 403など）のときに呼び、次回は取り直す。 */
    suspend fun invalidateStream(videoId: String) {
        streamMutex.withLock { streamCache.keys.removeAll { it.first == videoId } }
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
