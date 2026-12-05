package com.ktune.shared

import com.ktune.shared.model.Song
import com.ktune.shared.player.QueueStore
import com.ktune.shared.storage.InMemoryKeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QueueStoreTest {
    private val songs = listOf(
        Song("a", "曲A", "歌手", album = "アルバム", durationText = "3:05", thumbnailUrl = "https://example.com/a.jpg"),
        Song("b", "曲B", "歌手"),
        Song("c", "曲C", "歌手"),
    )

    @Test
    fun savesAndLoadsQueueAndPosition() {
        val kv = InMemoryKeyValueStore()
        QueueStore(kv).apply {
            saveSongs(songs)
            savePosition(index = 1, positionMs = 42_000, repeatOne = true)
        }
        // 別のインスタンス（＝次に起動したとき）から読める
        val saved = QueueStore(kv).load()!!
        assertEquals(songs, saved.songs)
        assertEquals(1, saved.index)
        assertEquals(42_000, saved.positionMs)
        assertTrue(saved.repeatOne)
    }

    @Test
    fun nothingSavedOrEmptyQueue() {
        val kv = InMemoryKeyValueStore()
        assertNull(QueueStore(kv).load())
        QueueStore(kv).apply {
            saveSongs(songs)
            saveSongs(emptyList())
        }
        assertNull(QueueStore(kv).load())
    }

    @Test
    fun songsWithoutPositionStartFromTop() {
        val kv = InMemoryKeyValueStore()
        QueueStore(kv).saveSongs(songs)
        val saved = QueueStore(kv).load()!!
        assertEquals(0, saved.index)
        assertEquals(0, saved.positionMs)
    }

    @Test
    fun outOfRangeIndexFallsBackToTop() {
        val kv = InMemoryKeyValueStore()
        QueueStore(kv).apply {
            saveSongs(songs)
            savePosition(index = 5, positionMs = 10_000, repeatOne = false)
        }
        val saved = QueueStore(kv).load()!!
        assertEquals(0, saved.index)
        assertEquals(0, saved.positionMs)
    }

    @Test
    fun brokenDataIsIgnored() {
        val kv = InMemoryKeyValueStore()
        kv.putString("queue_songs", "{壊れた")
        assertNull(QueueStore(kv).load())
        QueueStore(kv).saveSongs(songs)
        kv.putString("queue_position", "???")
        assertEquals(0, QueueStore(kv).load()!!.index)
    }
}
