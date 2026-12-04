package com.ktune.shared

import com.ktune.shared.lyrics.KuGouLyrics
import com.ktune.shared.lyrics.LrcParser
import com.ktune.shared.lyrics.LyricsMatch
import com.ktune.shared.lyrics.LrcRedLyrics
import com.ktune.shared.model.Song
import com.ktune.shared.settings.Settings
import com.ktune.shared.settings.SourceEntry
import com.ktune.shared.settings.SourceIds
import com.ktune.shared.settings.lyricsSourceOrder
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MoreLyricsTest {
    private val song = Song("x", "白日", "King Gnu", durationText = "4:36")

    @Test
    fun kuGouPicksStudioVersionByDuration() {
        val json = Json.parseToJsonElement(
            """{"data":{"info":[
              {"hash":"live","duration":186,"songname":"白日 (Live)","singername":"King Gnu"},
              {"hash":"studio","duration":276,"songname":"白日","singername":"King Gnu"},
              {"hash":"other","duration":215,"songname":"AIZO","singername":"King Gnu"}]}}""",
        )
        assertEquals("studio", LyricsMatch.pick(song, KuGouLyrics.parseSongs(json))?.id)
    }

    @Test
    fun lrcRedPrefersSameArtistAndDuration() {
        val json = Json.parseToJsonElement(
            """{"hits":[
              {"isrc":"URU","title":"白日","artist":"Uru","duration":274.6},
              {"isrc":"LIVE","title":"白日 (Live)","artist":"King Gnu","duration":292.4},
              {"isrc":"JPU901903398","title":"白日","artist":"King Gnu","duration":276.373}],"next":"p24"}""",
        )
        assertEquals("JPU901903398", LyricsMatch.pick(song, LrcRedLyrics.parseSongs(json))?.id)
    }

    @Test
    fun noMatchWhenNothingFits() {
        val json = Json.parseToJsonElement("""{"hits":[{"isrc":"X","title":"Maps","artist":"Maroon 5","duration":276}]}""")
        assertNull(LyricsMatch.pick(song, LrcRedLyrics.parseSongs(json)))
    }

    @Test
    fun wordTimingIsRemoved() {
        val lines = LrcParser.parse(
            """[ti:白日]
[00:00.95]<00:00.95>時には誰かを <00:05.02>
[00:05.03]<00:05.03>知らず <00:06.00>知らずの<00:07.00>うちに <00:08.71>""",
        )
        assertEquals(listOf("時には誰かを", "知らず 知らずのうちに"), lines.map { it.text })
        assertEquals(950L, lines.first().timeMs)
    }

    @Test
    fun creditsAreDroppedFromKuGou() {
        val lrc = """[ar:King Gnu]
[00:00.00]白日 - King Gnu (キング・ヌー)
[00:00.74]词：Daiki Tsuneta
[00:00.86]曲：Daiki Tsuneta
[00:01.05]時には誰かを
[00:05.16]知らず知らずのうちに"""
        val lines = LyricsMatch.dropCredits(LrcParser.parse(lrc))
        assertEquals(listOf("時には誰かを", "知らず知らずのうちに"), lines.map { it.text })
    }

    @Test
    fun creditsWithColonsAreDropped() {
        val lrc = """[00:00.000] 作词 : 常田大希
[00:00.164] 作曲 : 常田大希
[00:00.328] 编曲 : King Gnu
[00:01.094]時には誰かを
[00:00.494]
[00:05.296]知らず知らずのうちに"""
        val lines = LyricsMatch.dropCredits(LrcParser.parse(lrc)).filter { it.text.isNotBlank() }
        assertEquals(listOf("時には誰かを", "知らず知らずのうちに"), lines.map { it.text })
    }

    @Test
    fun kuGouContentIsBase64() {
        // "[00:01.00]abc" を Base64 にしたもの
        assertEquals("[00:01.00]abc", KuGouLyrics.decodeContent("WzAwOjAxLjAwXWFiYw=="))
    }

    @Test
    fun removedSourceIsDroppedFromSavedOrder() {
        val saved = Settings(lyricsSources = listOf(SourceEntry("netease"), SourceEntry(SourceIds.KUGOU, enabled = false)))
        assertEquals(
            listOf(SourceIds.KUGOU, SourceIds.LRCLIB, SourceIds.YT_MUSIC, SourceIds.LRC_RED),
            saved.lyricsSourceOrder.map { it.id },
        )
    }

    @Test
    fun newSourcesAreAddedToSavedOrder() {
        val saved = Settings(lyricsSources = listOf(SourceEntry(SourceIds.YT_MUSIC), SourceEntry(SourceIds.LRCLIB, enabled = false)))
        assertEquals(
            listOf(SourceIds.YT_MUSIC, SourceIds.LRCLIB, SourceIds.LRC_RED, SourceIds.KUGOU),
            saved.lyricsSourceOrder.map { it.id },
        )
    }
}
