package com.ktune.shared

import com.ktune.shared.model.Song
import com.ktune.shared.model.SongSort
import com.ktune.shared.ui.occurrenceKeys
import com.ktune.shared.ui.playlistRows
import kotlin.test.Test
import kotlin.test.assertEquals

class ListKeysTest {
    private fun song(id: String, title: String = id) = Song(videoId = id, title = title, artists = "X")

    @Test
    fun repeatedIdsGetDistinctKeys() {
        val keys = occurrenceKeys(listOf("a", "b", "a", "a"))
        assertEquals(listOf("a#1", "b#1", "a#2", "a#3"), keys)
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun appendingKeepsEarlierKeys() {
        val before = occurrenceKeys(listOf("a", "b"))
        val after = occurrenceKeys(listOf("a", "b", "a"))
        assertEquals(before, after.take(2))
    }

    @Test
    fun playlistRowsAreUniqueWithAndWithoutSetVideoIds() {
        val songs = listOf(song("a"), song("b"), song("a"))
        // setVideoId があればそれを使う
        val withIds = playlistRows(songs, listOf("S1", "S2", "S3"))
        assertEquals(listOf("S1#1", "S2#1", "S3#1"), withIds.map { it.key })
        assertEquals(listOf("S1", "S2", "S3"), withIds.map { it.setVideoId })
        // 無ければ曲の ID と何回目か（アプリ内のプレイリストや他の人のプレイリスト）
        val withoutIds = playlistRows(songs)
        assertEquals(listOf("a#1", "b#1", "a#2"), withoutIds.map { it.key })
        // 一部だけ ID があっても重ならない
        val mixed = playlistRows(songs, listOf(null, "S2"))
        assertEquals(listOf("a#1", "S2#1", "a#2"), mixed.map { it.key })
    }

    @Test
    fun sortingRowsKeepsEveryRow() {
        val rows = playlistRows(listOf(song("c", "C"), song("a", "A"), song("c", "C")))
        val sorted = SongSort.Title.applyBy(rows) { it.song }
        assertEquals(listOf("a#1", "c#1", "c#2"), sorted.map { it.key })
    }
}
