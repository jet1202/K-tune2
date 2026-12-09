package com.ktune.shared

import com.ktune.shared.youtube.PlaylistUrl
import com.ktune.shared.youtube.YouTubeMusic
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * 実際に YouTube Music からミックスリストを取り込んで確かめるテスト。ネットにつなぐので普段は動かさない。
 * 環境変数 KTUNE_ONLINE_TESTS=1 のときだけ動かす。
 */
class PlaylistImportOnlineTest {
    @Test
    fun importsMix() {
        if (System.getenv("KTUNE_ONLINE_TESTS") != "1") return
        val ref = PlaylistUrl.parse("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=RDdQw4w9WgXcQ")!!
        val imported = runBlocking { YouTubeMusic().importPlaylist(ref) }
        println("ミックスリスト: ${imported.title} / ${imported.songs.size}曲 / 最初: ${imported.songs.firstOrNull()?.title}")
        assertTrue(imported.songs.size >= 10, "曲が少なすぎる: ${imported.songs.size}")
    }
}
