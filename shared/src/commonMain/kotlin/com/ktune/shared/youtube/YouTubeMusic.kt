package com.ktune.shared.youtube

import com.ktune.shared.model.AccountInfo
import com.ktune.shared.model.AuthSession
import com.ktune.shared.model.CollectionPage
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
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import com.metrolist.innertubex.models.YouTubeClient
import io.ktor.client.HttpClient
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.flow.MutableStateFlow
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
) {
    private val innerTube = InnerTube(httpClient).apply { locale = systemYouTubeLocale() }
    private val client = YouTubeClient.WEB_REMIX
    private val json = Json { ignoreUnknownKeys = true }

    private val configStore = RemotePlayerConfigStore(httpClient, PlayerConfigRepository.disabled())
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
        streamCache.clear()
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

    /** 1曲から始まる「ラジオ」の再生キュー。 */
    suspend fun radio(videoId: String): List<Song> =
        Parsers.watchQueue(innerTube.next(client, videoId = videoId, playlistId = "RDAMVM$videoId").json())

    // ---------- 再生URLの解決 ----------

    private val streamCache = mutableMapOf<String, ResolvedStream>()
    private val streamMutex = Mutex()

    suspend fun resolveStream(videoId: String): ResolvedStream = streamMutex.withLock {
        val now = Clock.System.now().toEpochMilliseconds()
        streamCache[videoId]?.takeIf { (it.expiresAtEpochMs ?: Long.MAX_VALUE) - now > 60_000 }?.let { return it }

        val excluded = mutableSetOf<String>()
        repeat(3) {
            val stream = extractor.extract(
                videoId = videoId,
                hints = ContentHints(wantVideo = false),
                excludedClients = excluded,
                audioQuality = AudioQuality.HIGH,
            ) ?: error("再生できるストリームが見つかりませんでした")

            // SABR方式（独自の分割配信）はまだ未対応なので、別のクライアントで取り直す
            if (stream.sabrBootstrap != null || stream.audioUrl.isBlank()) {
                excluded += stream.profileId
                return@repeat
            }
            val resolved = ResolvedStream(
                videoId = videoId,
                url = stream.audioUrl,
                headers = stream.headers,
                contentLength = stream.contentLengthBytes,
                mimeType = stream.mimeType,
                chunkSize = stream.rangeChunkSizeBytes.coerceIn(256L * 1024, 1024L * 1024),
                expiresAtEpochMs = stream.expiresAt?.toEpochMilliseconds(),
            )
            streamCache[videoId] = resolved
            return resolved
        }
        error("対応している形式のストリームが見つかりませんでした")
    }

    /** URLの期限切れ（HTTP 403など）のときに呼び、次回は取り直す。 */
    suspend fun invalidateStream(videoId: String) {
        streamMutex.withLock { streamCache.remove(videoId) }
    }

    fun close() {
        innerTube.close()
        httpClient.close()
    }

    private suspend fun HttpResponse.json(): JsonElement {
        val body = bodyAsText()
        if (!status.isSuccess()) error("YouTube Music の通信に失敗しました (HTTP ${status.value})")
        return json.parseToJsonElement(body)
    }
}
