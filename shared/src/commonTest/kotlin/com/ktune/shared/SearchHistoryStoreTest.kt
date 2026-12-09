package com.ktune.shared

import com.ktune.shared.storage.InMemoryKeyValueStore
import com.ktune.shared.storage.SearchHistoryStore
import kotlin.test.Test
import kotlin.test.assertEquals

class SearchHistoryStoreTest {
    @Test
    fun newestFirstWithoutDuplicates() {
        val store = SearchHistoryStore(InMemoryKeyValueStore())
        store.add("YOASOBI")
        store.add("  Ado ")
        store.add("yoasobi")
        store.add("   ")
        assertEquals(listOf("yoasobi", "Ado"), store.queries.value)
    }

    @Test
    fun keepsAtMostMax() {
        val store = SearchHistoryStore(InMemoryKeyValueStore())
        repeat(SearchHistoryStore.MAX + 5) { store.add("q$it") }
        assertEquals(SearchHistoryStore.MAX, store.queries.value.size)
        assertEquals("q${SearchHistoryStore.MAX + 4}", store.queries.value.first())
    }

    @Test
    fun savedAcrossRestartsAndRemovable() {
        val kv = InMemoryKeyValueStore()
        SearchHistoryStore(kv).apply { add("a"); add("b") }
        val reloaded = SearchHistoryStore(kv)
        assertEquals(listOf("b", "a"), reloaded.queries.value)
        reloaded.remove("b")
        assertEquals(listOf("a"), SearchHistoryStore(kv).queries.value)
        reloaded.clear()
        assertEquals(emptyList(), SearchHistoryStore(kv).queries.value)
    }

    @Test
    fun matchingPrefersPrefix() {
        val history = listOf("King Gnu", "Ado", "Mrs. GREEN APPLE", "kinggnu", "ado")
        assertEquals(listOf("King Gnu", "kinggnu"), SearchHistoryStore.matching(history, "kin"))
        assertEquals(listOf("Mrs. GREEN APPLE"), SearchHistoryStore.matching(history, "apple"))
        assertEquals(history, SearchHistoryStore.matching(history, " "))
        // 入力と同じ言葉は出さない
        assertEquals(emptyList(), SearchHistoryStore.matching(listOf("Ado"), "ado"))
    }
}
