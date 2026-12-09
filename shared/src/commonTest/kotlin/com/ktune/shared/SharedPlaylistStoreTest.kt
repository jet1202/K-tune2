package com.ktune.shared

import com.ktune.shared.model.CollectionKind
import com.ktune.shared.model.MusicItem
import com.ktune.shared.storage.InMemoryKeyValueStore
import com.ktune.shared.storage.SharedPlaylistStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SharedPlaylistStoreTest {
    private fun item(id: String, title: String) = MusicItem.CollectionItem(id, title, "Someone", null, CollectionKind.Playlist)

    @Test
    fun addKeepsNewestFirstWithoutDuplicates() {
        val store = SharedPlaylistStore(InMemoryKeyValueStore())
        store.add(item("VLa", "A"))
        store.add(item("VLb", "B"))
        store.add(item("VLa", "A2"))
        assertEquals(listOf("A2", "B"), store.playlists.value.map { it.title })
    }

    @Test
    fun savedAcrossRestarts() {
        val kv = InMemoryKeyValueStore()
        SharedPlaylistStore(kv).add(item("VLa", "A"))
        val reloaded = SharedPlaylistStore(kv)
        assertTrue(reloaded.contains("VLa"))
        reloaded.remove("VLa")
        assertFalse(SharedPlaylistStore(kv).contains("VLa"))
    }

    @Test
    fun refreshUpdatesOnlyRegisteredPlaylists() {
        val store = SharedPlaylistStore(InMemoryKeyValueStore())
        store.add(item("VLa", "Old"))
        store.refresh("VLa", "New", "", "https://example.com/a.jpg")
        store.refresh("VLother", "X", "Y", null)
        val only = store.playlists.value.single()
        assertEquals("New", only.title)
        // 空の説明では、前の説明を残す
        assertEquals("Someone", only.subtitle)
        assertEquals("https://example.com/a.jpg", only.thumbnailUrl)
    }
}
