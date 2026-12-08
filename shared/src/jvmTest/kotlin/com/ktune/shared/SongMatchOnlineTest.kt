package com.ktune.shared

import com.ktune.shared.model.Song
import com.ktune.shared.model.SongMatch
import com.ktune.shared.youtube.YouTubeMusic
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * 実際に YouTube Music で検索して確かめるテスト。ネットにつなぐので普段は動かさない。
 * 環境変数 KTUNE_ONLINE_TESTS=1 のときだけ、検索を 1 回だけ送る。
 */
class SongMatchOnlineTest {
    @Test
    fun findsPlainSongForMusicVideo() {
        if (System.getenv("KTUNE_ONLINE_TESTS") != "1") return
        val mv = Song("online-test", "YOASOBI「ハルカ」Official Music Video", "YOASOBI", durationText = "4:40")
        val found = runBlocking { YouTubeMusic().searchVersion(mv, wantSong = true) }
        assertNotNull(found, "音源が見つからなかった")
        println("選ばれた曲: ${found.title} / ${found.artists} / ${found.durationText} (${found.videoId})")
        assertTrue(SongMatch.versionTags(found.title).isEmpty(), "別バージョンが選ばれた: ${found.title}")
    }
}
