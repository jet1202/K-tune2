package com.ktune.shared

import com.ktune.shared.model.Song
import com.ktune.shared.settings.SongAddon
import com.ktune.shared.settings.SourceIds
import com.ktune.shared.youtube.StreamSource
import com.ktune.shared.youtube.YouTubeMusic
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** 通信の失敗や取り消しのあとに、古い結果（失敗・「見つからない」）を覚えたままにならないこと。 */
class YouTubeMusicCacheTest {
    private val json = headersOf(HttpHeaders.ContentType, "application/json")

    @Test
    fun lyricsAreRetriedAfterANetworkFailure() = runBlocking {
        val offline = AtomicBoolean(true)
        val engine = MockEngine { request ->
            when {
                offline.get() -> throw IOException("offline")
                request.url.encodedPath == "/api/get" ->
                    respond("""{"trackName":"Song","artistName":"Artist","syncedLyrics":"[00:01.00]hello"}""", headers = json)
                else -> respond("[]", headers = json)
            }
        }
        val youTube = YouTubeMusic(HttpClient(engine))
        youTube.lyricsSourcesProvider = { listOf(SourceIds.LRCLIB) }
        val song = Song("lyr1", "Song", "Artist", durationText = "3:00")

        // つながっていないときは見つからない
        assertNull(youTube.lyrics(song))
        // つながったら、取り直して見つかる（「歌詞なし」を覚えていない）
        offline.set(false)
        assertEquals("hello", assertNotNull(youTube.lyrics(song)).lines.single().text)
    }

    @Test
    fun streamIsResolvedAgainAfterTheCallerGaveUpAndItFailed() = runBlocking {
        val firstRequest = CompletableDeferred<Unit>()
        val releaseFirst = CompletableDeferred<Unit>()
        val addonCalls = AtomicInteger()
        val engine = MockEngine { request ->
            if (request.url.host != "addon.test") return@MockEngine respond("", HttpStatusCode.InternalServerError)
            if (addonCalls.incrementAndGet() == 1) {
                // 1回目：頼んだ側があきらめたあとに失敗する
                firstRequest.complete(Unit)
                releaseFirst.await()
                respond("", HttpStatusCode.InternalServerError)
            } else {
                respond("""{"url":"https://cdn.test/audio"}""", headers = json)
            }
        }
        val youTube = YouTubeMusic(HttpClient(engine))
        youTube.songSourcesProvider = { listOf(StreamSource.Addon(SongAddon("a", "Test", "https://addon.test/{videoId}"))) }
        youTube.rememberSong(Song("vid1", "Song", "Artist"))

        // 曲を飛ばしたときのように、取得の途中で頼んだ側がやめる
        val gaveUp = async { youTube.resolveStream("vid1") }
        firstRequest.await()
        gaveUp.cancel()
        releaseFirst.complete(Unit)
        delay(500)

        // 次に頼んだときは、前の失敗を返さずに取り直す
        val resolved = withTimeout(10_000) { youTube.resolveStream("vid1") }
        assertEquals("https://cdn.test/audio", resolved.url)
        assertEquals(2, addonCalls.get())
    }
}
