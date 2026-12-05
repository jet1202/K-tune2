package com.ktune.shared

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.ktune.shared.ui.rememberStopAtItemFling
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class StopAtItemFlingTest {
    private fun run(target: Int, startIndex: Int, block: androidx.compose.ui.test.TouchInjectionScope.() -> Unit): LazyListState {
        lateinit var state: LazyListState
        runComposeUiTest {
            setContent {
                state = rememberLazyListState(startIndex)
                LazyColumn(
                    state = state,
                    flingBehavior = rememberStopAtItemFling(state, target),
                    modifier = Modifier.size(300.dp, 600.dp).testTag("list"),
                ) {
                    items(200) { i -> Box(Modifier.fillMaxWidth().height(60.dp)) { Text("$i") } }
                }
            }
            onNodeWithTag("list").performTouchInput(block)
            waitForIdle()
        }
        return state
    }

    @Test
    fun flingDownStopsAtCurrent() {
        val s = run(target = 30, startIndex = 0) { swipeUp(durationMillis = 80) }
        assertEquals(30, s.firstVisibleItemIndex)
        assertEquals(0, s.firstVisibleItemScrollOffset)
    }

    @Test
    fun flingUpStopsAtCurrent() {
        val s = run(target = 30, startIndex = 60) { swipeDown(durationMillis = 80) }
        assertEquals(30, s.firstVisibleItemIndex)
        assertEquals(0, s.firstVisibleItemScrollOffset)
    }

    @Test
    fun flingFromCurrentGoesOn() {
        val s = run(target = 30, startIndex = 30) { swipeUp(durationMillis = 80) }
        assertTrue(s.firstVisibleItemIndex > 32, "index=${s.firstVisibleItemIndex}")
    }

    @Test
    fun veryFastFlingAlsoStops() {
        val s = run(target = 80, startIndex = 0) { swipeUp(durationMillis = 20) }
        assertEquals(80, s.firstVisibleItemIndex)
        assertEquals(0, s.firstVisibleItemScrollOffset)
    }
}
