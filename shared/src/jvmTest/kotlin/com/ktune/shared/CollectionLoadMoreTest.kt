package com.ktune.shared

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.v2.runComposeUiTest
import com.ktune.shared.i18n.AppLanguage
import com.ktune.shared.i18n.I18n
import com.ktune.shared.model.CollectionChunk
import com.ktune.shared.model.CollectionPage
import com.ktune.shared.model.Song
import com.ktune.shared.ui.CollectionScreen
import com.ktune.shared.ui.Load
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** issue #12: 続きを読み込んでいる途中で末尾から離れても、読み込みが止まったままにならない。 */
@OptIn(ExperimentalTestApi::class)
class CollectionLoadMoreTest {
    @BeforeTest
    fun english() {
        I18n.language = AppLanguage.English
    }

    @Test
    fun scrollingAwayWhileLoadingDoesNotStopLaterPages() = runComposeUiTest {
        val first = (1..30).map { Song("v$it", "Song $it", "Artist") }
        val firstChunkGate = CompletableDeferred<Unit>()
        val requested = mutableListOf<String>()
        setContent {
            CollectionScreen(
                load = Load.Ready(CollectionPage("Big", "", null, first, continuation = "c1")),
                onRetry = {},
                loadMore = { token ->
                    requested += token
                    when (token) {
                        // 1ページ目の続きは、テストが許すまで終わらない
                        "c1" -> {
                            firstChunkGate.await()
                            CollectionChunk(listOf(Song("v31", "Song 31", "Artist")), continuation = "c2")
                        }
                        else -> CollectionChunk(listOf(Song("v32", "Song Last", "Artist")), continuation = null)
                    }
                },
                currentVideoId = null,
                onPlaySongs = { _, _ -> },
                onPlayAll = {},
                contentPadding = PaddingValues(),
            )
        }
        val list = onNode(hasScrollAction())
        // 末尾まで行って続きの読み込みを始め、読み込み中に先頭へ戻る
        list.performScrollToIndex(30)
        waitUntil(timeoutMillis = 5_000) { requested == listOf("c1") }
        list.performScrollToIndex(0)
        waitForIdle()
        firstChunkGate.complete(Unit)
        // もう一度末尾へ行くと、残りのページも読み込まれる
        waitUntil(timeoutMillis = 5_000) {
            runCatching { list.performScrollToNode(hasText("Song 31")) }.isSuccess
        }
        list.performScrollToNode(hasText("Song 31"))
        waitUntil(timeoutMillis = 5_000) { requested == listOf("c1", "c2") }
        list.performScrollToNode(hasText("Song Last"))
        assertEquals(listOf("c1", "c2"), requested)
    }
}
