package com.ktune.shared

import com.ktune.shared.util.LruCache
import com.ktune.shared.util.decodeOrNull
import com.ktune.shared.util.runCatchingCancellable
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UtilTest {
    @Test
    fun lruDropsLeastRecentlyUsed() {
        val cache = LruCache<String, Int>(2)
        cache["a"] = 1
        cache["b"] = 2
        cache["a"] // a を使ったので、次に消えるのは b
        cache["c"] = 3
        assertTrue("a" in cache)
        assertFalse("b" in cache)
        assertTrue("c" in cache)
        assertEquals(2, cache.size)
    }

    @Test
    fun lruRemembersNull() {
        val cache = LruCache<String, String?>(2)
        cache["x"] = null
        assertTrue("x" in cache)
        assertNull(cache["x"])
        var created = 0
        cache.getOrPut("x") { created++; "new" }
        assertEquals(0, created)
    }

    @Test
    fun cancellationIsNotSwallowed() {
        assertFailsWith<CancellationException> { runCatchingCancellable { throw CancellationException("stop") } }
        assertTrue(runCatchingCancellable { error("x") }.isFailure)
        assertEquals(1, runCatchingCancellable { 1 }.getOrNull())
    }

    @Test
    fun decodeOrNullReturnsNullForMissingOrBrokenJson() {
        val ints = ListSerializer(Int.serializer())
        assertEquals(listOf(1, 2), Json.decodeOrNull(ints, "[1,2]"))
        assertNull(Json.decodeOrNull(ints, null))
        assertNull(Json.decodeOrNull(ints, "{壊れた"))
        assertNull(Json.decodeOrNull(ints, "\"文字\""))
    }
}
