package com.ktune.shared

import com.ktune.shared.youtube.Parsers
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlaylistParseTest {
    @Test
    fun continuationKeepsPlaylistSetVideoIds() {
        // 自分のプレイリストの曲は、削除や並べ替えに使う playlistSetVideoId を持っている
        val json = Json.parseToJsonElement(
            """
            {"onResponseReceivedActions":[{"appendContinuationItemsAction":{"continuationItems":[
              {"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"aaa","playlistSetVideoId":"SET1"}}},
              {"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"bbb"}}}
            ]}}]}
            """,
        )
        val chunk = Parsers.collectionContinuation(json)
        assertEquals(mapOf("aaa" to "SET1"), chunk.setVideoIds)
        assertNull(chunk.continuation)
    }
}
