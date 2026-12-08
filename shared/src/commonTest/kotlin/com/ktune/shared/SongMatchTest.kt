package com.ktune.shared

import com.ktune.shared.model.Song
import com.ktune.shared.model.SongMatch
import com.ktune.shared.model.SongMatch.DurationRule
import com.ktune.shared.model.SongText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SongMatchTest {
    private val mv = Song("mv", "YOASOBI「ハルカ」Official Music Video", "YOASOBI", durationText = "4:40")
    private fun song(id: String, title: String, duration: String?) = Song(id, title, "YOASOBI", durationText = duration)

    @Test
    fun versionTags() {
        assertEquals(setOf("instrumental", "acoustic"), SongMatch.versionTags("ハルカ (Acoustic Instrumental)"))
        assertTrue(SongMatch.versionTags("Olive Delivery").isEmpty())
        assertEquals(setOf("inst"), SongMatch.versionTags("夜に駆ける (Inst.)"))
        assertEquals(setOf("first take"), SongMatch.versionTags("群青 -THE FIRST TAKE-"))
        assertEquals(setOf("カラオケ"), SongMatch.versionTags("アイドル（カラオケ）"))
    }

    @Test
    fun extraVersionOnlyWhenOriginalHasNone() {
        assertTrue(SongMatch.hasExtraVersion("ハルカ", "ハルカ (Acoustic Instrumental)"))
        assertTrue(!SongMatch.hasExtraVersion("ハルカ (Acoustic Instrumental)", "ハルカ (Acoustic Instrumental)"))
        // 同じ意味の表記は同じ版とみなす
        assertTrue(!SongMatch.hasExtraVersion("夜に駆ける (Inst.)", "夜に駆ける (Instrumental)"))
    }

    @Test
    fun durationParsing() {
        assertEquals(244, SongText.parseDurationSec("4:04"))
        assertEquals(3723, SongText.parseDurationSec("1:02:03"))
        // 分からない長さは null（長さでは判定しない）
        assertNull(SongText.parseDurationSec(""))
    }

    @Test
    fun picksPlainSongOverOtherVersions() {
        val candidates = listOf(
            song("inst", "ハルカ (Acoustic Instrumental)", "4:02"),
            song("live", "ハルカ (Live)", "4:30"),
            song("plain", "ハルカ", "4:04"),
        )
        assertEquals("plain", SongMatch.pick(mv, candidates, DurationRule.OriginalIsVideo)?.videoId)
    }

    @Test
    fun picksNothingWhenOnlyOtherVersions() {
        val candidates = listOf(song("inst", "ハルカ (Acoustic Instrumental)", "4:02"), song("live", "ハルカ (Live)", "4:30"))
        assertNull(SongMatch.pick(mv, candidates, DurationRule.OriginalIsVideo))
    }

    @Test
    fun keepsInstrumentalWhenOriginalIsInstrumental() {
        val original = song("orig", "ハルカ (Acoustic Instrumental)", "4:02")
        val candidates = listOf(song("inst", "ハルカ (Acoustic Instrumental)", "4:02"))
        assertEquals("inst", SongMatch.pick(original, candidates, DurationRule.SameKind)?.videoId)
    }

    @Test
    fun picksNothingWhenFarTooShort() {
        val original = song("orig", "ハルカ", "4:04")
        val candidates = listOf(song("short", "ハルカ", "1:30"))
        assertNull(SongMatch.pick(original, candidates, DurationRule.SameKind))
        assertNull(SongMatch.pick(original, candidates, DurationRule.OriginalIsVideo))
    }

    @Test
    fun prefersExactTitle() {
        val original = song("orig", "ハルカ", "4:04")
        val candidates = listOf(song("two", "ハルカ 2", "4:04"), song("plain", "ハルカ", "4:04"))
        assertEquals("plain", SongMatch.pick(original, candidates, DurationRule.SameKind)?.videoId)
    }

    @Test
    fun durationRules() {
        // MV が音源より少し長いのは普通
        assertEquals(1, SongMatch.durationScore(280, 264, DurationRule.OriginalIsVideo))
        // MV が音源より 20 秒以上短いのはおかしい
        assertNull(SongMatch.durationScore(200, 244, DurationRule.OriginalIsVideo))
        // 長さが分からなければ判定しない
        assertEquals(0, SongMatch.durationScore(null, 244, DurationRule.SameKind))
        assertEquals(3, SongMatch.durationScore(244, 246, DurationRule.CandidateIsVideo))
    }
}
