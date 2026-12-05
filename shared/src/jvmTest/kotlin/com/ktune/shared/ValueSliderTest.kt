package com.ktune.shared

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import com.ktune.shared.ui.ValueSlider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ValueSliderTest {
    @Test
    fun dragReportsValuesAndFinish() = runComposeUiTest {
        var value by mutableFloatStateOf(0f)
        var finished = 0
        setContent {
            ValueSlider(
                value = value,
                onValueChange = { value = it },
                onValueChangeFinished = { finished++ },
                modifier = Modifier.width(300.dp).testTag("s"),
            )
        }
        onNodeWithTag("s").performTouchInput { swipeRight(startX = left + 40f, endX = right - 5f) }
        waitForIdle()
        assertTrue(value > 0.9f, "value=$value")
        assertEquals(1, finished)
    }

    @Test
    fun stepsSnapValues() = runComposeUiTest {
        var value by mutableFloatStateOf(0.1f)
        setContent {
            ValueSlider(
                value = value,
                onValueChange = { value = it },
                valueRange = 0.1f..1f,
                steps = 8,
                modifier = Modifier.width(300.dp).testTag("s"),
            )
        }
        onNodeWithTag("s").performTouchInput { swipeRight(startX = left + 40f, endX = centerX) }
        waitForIdle()
        // 動いていて、0.1 刻みの値になっている
        assertTrue(value > 0.3f, "value=$value")
        assertEquals(0f, ((value * 10) - Math.round(value * 10)), 0.001f)
    }

    @Test
    fun followsValueFromOutside() = runComposeUiTest {
        var value by mutableFloatStateOf(0f)
        var seen = -1f
        setContent {
            ValueSlider(value = value, onValueChange = { seen = it; value = it }, modifier = Modifier.width(300.dp).testTag("s"))
        }
        value = 0.5f
        waitForIdle()
        // 外から値を変えても、onValueChange は呼ばれない
        assertEquals(-1f, seen)
        onNodeWithTag("s").performTouchInput { swipeRight(startX = centerX, endX = centerX + 30f) }
        waitForIdle()
        assertTrue(value > 0.5f, "value=$value")
    }
}
