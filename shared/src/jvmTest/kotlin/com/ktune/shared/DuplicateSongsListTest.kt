package com.ktune.shared

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import com.ktune.shared.i18n.AppLanguage
import com.ktune.shared.i18n.I18n
import com.ktune.shared.model.CollectionChunk
import com.ktune.shared.model.CollectionPage
import com.ktune.shared.model.Song
import com.ktune.shared.model.SongSort
import com.ktune.shared.storage.LocalPlaylist
import com.ktune.shared.ui.CollectionScreen
import com.ktune.shared.ui.Load
import com.ktune.shared.ui.LocalPlaylistScreen
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** issue #11: 同じ曲が2回以上入ったプレイリストを開いても落ちず、どの行も表示する。 */
@OptIn(ExperimentalTestApi::class)
class DuplicateSongsListTest {
    private val a = Song("aaa", "Song A", "Artist")
    private val b = Song("bbb", "Song B", "Artist")

    @BeforeTest
    fun english() {
        I18n.language = AppLanguage.English
    }

    private fun collection(editable: Boolean, setVideoIds: List<String?>, sort: SongSort) = runComposeUiTest {
        setContent {
            CollectionScreen(
                load = Load.Ready(CollectionPage("Mix", "", null, listOf(a, b, a), null, editable = editable, setVideoIds = setVideoIds)),
                onRetry = {},
                loadMore = { CollectionChunk(emptyList(), null) },
                currentVideoId = null,
                onPlaySongs = { _, _ -> },
                onPlayAll = {},
                contentPadding = PaddingValues(),
                sort = sort,
                reordering = editable,
            )
        }
        assertEquals(2, onAllNodesWithText("Song A").fetchSemanticsNodes().size)
        assertEquals(1, onAllNodesWithText("Song B").fetchSemanticsNodes().size)
    }

    @Test
    fun someoneElsesPlaylistWithoutSetVideoIds() = collection(editable = false, setVideoIds = emptyList(), sort = SongSort.Default)

    @Test
    fun myPlaylistWhileReordering() = collection(editable = true, setVideoIds = listOf("S1", "S2", "S3"), sort = SongSort.Default)

    @Test
    fun sortedByTitle() = collection(editable = false, setVideoIds = emptyList(), sort = SongSort.Title)

    @Test
    fun localPlaylistWithDuplicates() = runComposeUiTest {
        setContent {
            LocalPlaylistScreen(
                playlist = LocalPlaylist("p", "Local", listOf(a, b, a)),
                currentVideoId = null,
                onPlay = { _, _, _ -> },
                sort = SongSort.Default,
                onSortChange = {},
                onMove = { _, _ -> },
                onRemove = {},
                contentPadding = PaddingValues(),
                reordering = true,
            )
        }
        assertEquals(2, onAllNodesWithText("Song A").fetchSemanticsNodes().size)
    }
}
