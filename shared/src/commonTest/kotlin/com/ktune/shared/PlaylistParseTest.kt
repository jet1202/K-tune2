package com.ktune.shared

import com.ktune.shared.youtube.Parsers
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlaylistParseTest {
    private fun row(videoId: String, title: String, setVideoId: String?): String {
        val set = setVideoId?.let { ""","playlistSetVideoId":"$it"""" }.orEmpty()
        return """{"musicResponsiveListItemRenderer":{
            "playlistItemData":{"videoId":"$videoId"$set},
            "flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"$title"}]}}}]
        }}"""
    }

    @Test
    fun continuationKeepsPlaylistSetVideoIdsInOrder() {
        // 自分のプレイリストの曲は、削除や並べ替えに使う playlistSetVideoId を持っている
        val json = Json.parseToJsonElement(
            """
            {"onResponseReceivedActions":[{"appendContinuationItemsAction":{"continuationItems":[
              ${row("aaa", "A", "SET1")},
              ${row("bbb", "B", null)}
            ]}}]}
            """,
        )
        val chunk = Parsers.collectionContinuation(json)
        assertEquals(listOf("aaa", "bbb"), chunk.songs.map { it.videoId })
        assertEquals(listOf("SET1", null), chunk.setVideoIds)
        assertNull(chunk.continuation)
    }

    @Test
    fun sameSongTwiceKeepsBothRows() {
        // issue #11: 同じ曲が2回入ったプレイリスト。どちらの行も残し、それぞれの setVideoId を持つ
        val json = Json.parseToJsonElement(
            """
            {"onResponseReceivedActions":[{"appendContinuationItemsAction":{"continuationItems":[
              ${row("aaa", "A", "SET1")},
              ${row("bbb", "B", "SET2")},
              ${row("aaa", "A", "SET3")}
            ]}}]}
            """,
        )
        val chunk = Parsers.collectionContinuation(json)
        assertEquals(listOf("aaa", "bbb", "aaa"), chunk.songs.map { it.videoId })
        assertEquals(listOf("SET1", "SET2", "SET3"), chunk.setVideoIds)
    }
}
