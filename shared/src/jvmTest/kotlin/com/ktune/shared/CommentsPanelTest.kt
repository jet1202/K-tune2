package com.ktune.shared

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import com.ktune.shared.i18n.AppLanguage
import com.ktune.shared.i18n.I18n
import com.ktune.shared.model.Comment
import com.ktune.shared.model.CommentPage
import com.ktune.shared.ui.CommentsPanel
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** コメント欄の続きの読み込み。 */
@OptIn(ExperimentalTestApi::class)
class CommentsPanelTest {
    @BeforeTest
    fun english() {
        I18n.language = AppLanguage.English
    }

    private fun comment(id: String) = Comment(id, "Someone", null, "Comment $id", "1 day ago", null, null, isPinned = false, isCreator = false)

    @Test
    fun shortPagesKeepLoadingAndDuplicatesDoNotCrash() = runComposeUiTest {
        val requested = mutableListOf<String>()
        setContent {
            CommentsPanel(
                videoId = "v",
                // 同じコメントが2回届いても落ちない
                load = { CommentPage(listOf(comment("1"), comment("1"), comment("2")), continuation = "c1") },
                loadMore = { token ->
                    requested += token
                    when (token) {
                        "c1" -> CommentPage(listOf(comment("2"), comment("3")), continuation = "c2")
                        else -> CommentPage(listOf(comment("4")), continuation = null)
                    }
                },
            )
        }
        // 続きが短くて末尾から動かなくても、最後まで読み込む
        waitUntil(timeoutMillis = 5_000) { requested.size == 2 }
        waitForIdle()
        onNodeWithText("Comment 4").assertExists()
        assertEquals(listOf("c1", "c2"), requested)
    }
}
