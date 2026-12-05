package com.ktune.shared

import com.ktune.shared.player.duplicateIndices
import com.ktune.shared.ui.plainNotes
import kotlin.test.Test
import kotlin.test.assertEquals

class QueueDuplicatesTest {
    @Test
    fun keepsFirstOccurrence() {
        assertEquals(listOf(2, 4), duplicateIndices(listOf("a", "b", "a", "c", "b"), currentIndex = 0))
    }

    @Test
    fun keepsCurrentSongEvenIfItComesLater() {
        // 再生中は 2 番目の "a"。前にある "a" のほうを消す
        assertEquals(listOf(0, 4), duplicateIndices(listOf("a", "b", "a", "c", "a"), currentIndex = 2))
    }

    @Test
    fun nothingToRemove() {
        assertEquals(emptyList(), duplicateIndices(listOf("a", "b", "c"), currentIndex = 1))
        assertEquals(emptyList(), duplicateIndices(emptyList(), currentIndex = -1))
        assertEquals(listOf(1), duplicateIndices(listOf("a", "a"), currentIndex = -1))
    }

    @Test
    fun releaseNotesWithoutMarkdownSymbols() {
        assertEquals("変更\n- `x` を **直した**".let { plainNotes("## $it") }, "変更\n- x を 直した")
    }
}
