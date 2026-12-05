package com.ktune.shared

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.ktune.shared.ui.swipeDownToClose
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SwipeDownToCloseTest {
    /** 下にスワイプして閉じた直後（閉じるアニメーションの途中）に開き直しても、画面が見える。 */
    @Test
    fun reopenRightAfterSwipeCloseShowsScreen() = runComposeUiTest {
        var open by mutableStateOf(true)
        var openCount by mutableIntStateOf(0)
        setContent {
            // アプリ（KtuneApp）と同じ作り：開くたびに作り直す
            Box(Modifier.size(400.dp, 800.dp)) {
                AnimatedVisibility(open, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
                    key(openCount) {
                        Box(Modifier.fillMaxSize().swipeDownToClose { open = false }.testTag("sheet"))
                    }
                }
            }
        }
        onNodeWithTag("sheet").performTouchInput { swipeDown(startY = top + 10f, endY = bottom - 10f, durationMillis = 150) }
        mainClock.autoAdvance = false
        repeat(200) { if (open) mainClock.advanceTimeByFrame() }
        assertEquals(false, open)
        openCount++
        open = true // 閉じるアニメーションが終わる前に、ミニプレーヤーを押した
        mainClock.advanceTimeBy(2_000)
        onNodeWithTag("sheet").assertIsDisplayed()
        assertEquals(0f, onNodeWithTag("sheet").getBoundsInRoot().top.value, 1f)
    }

    /** 閉じるアニメーションが終わってから開き直しても、画面が見える。 */
    @Test
    fun reopenAfterCloseShowsScreen() = runComposeUiTest {
        var open by mutableStateOf(true)
        var openCount by mutableIntStateOf(0)
        setContent {
            // アプリ（KtuneApp）と同じ作り：開くたびに作り直す
            Box(Modifier.size(400.dp, 800.dp)) {
                AnimatedVisibility(open, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
                    key(openCount) {
                        Box(Modifier.fillMaxSize().swipeDownToClose { open = false }.testTag("sheet"))
                    }
                }
            }
        }
        onNodeWithTag("sheet").performTouchInput { swipeDown(startY = top + 10f, endY = bottom - 10f, durationMillis = 150) }
        waitForIdle()
        assertEquals(false, open)
        openCount++
        open = true
        waitForIdle()
        assertEquals(0f, onNodeWithTag("sheet").getBoundsInRoot().top.value, 1f)
    }
}
