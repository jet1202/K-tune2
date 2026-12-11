package com.ktune.shared

import com.ktune.shared.storage.InMemoryKeyValueStore
import com.ktune.shared.storage.LocalPlaylistStore
import com.ktune.shared.storage.PinStore
import com.ktune.shared.storage.SearchHistoryStore
import com.ktune.shared.storage.SharedPlaylistStore
import kotlin.test.Test
import kotlin.test.assertEquals

/** 保存した中身に同じものが2つ入っていても、読むときに1つにする（一覧のキーが重なって落ちないように）。 */
class StoredDuplicatesTest {
    private fun kv(key: String, value: String) = InMemoryKeyValueStore().apply { putString(key, value) }

    private val entry = """{"browseId":"VLa","title":"A","subtitle":"","thumbnailUrl":null,"kind":"Playlist"}"""

    @Test
    fun pins() {
        assertEquals(listOf("VLa"), PinStore(kv("pinned_collections", "[$entry,$entry]")).pins.value.map { it.browseId })
    }

    @Test
    fun sharedPlaylists() {
        assertEquals(listOf("VLa"), SharedPlaylistStore(kv("shared_playlists", "[$entry,$entry]")).playlists.value.map { it.browseId })
    }

    @Test
    fun searchHistory() {
        assertEquals(listOf("abc", "x"), SearchHistoryStore(kv("search_history", """["abc","ABC","x"]""")).queries.value)
    }

    @Test
    fun localPlaylists() {
        val p = """{"id":"local-1","name":"P"}"""
        assertEquals(listOf("local-1"), LocalPlaylistStore(kv("local_playlists", "[$p,$p]")).playlists.value.map { it.id })
    }
}
