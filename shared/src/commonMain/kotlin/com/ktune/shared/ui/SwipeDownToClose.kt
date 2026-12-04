package com.ktune.shared.ui

import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * 下にスワイプして閉じられるようにする。画面全体が指について下がり、
 * 離したときに 1/4 以上下げていたか、素早く下に払っていたら [onClose] を呼ぶ。そうでなければ元に戻る。
 * 中にスクロールする一覧があるときは、一覧がいちばん上まで来てから下げると、画面が下がる。
 */
@Composable
fun Modifier.swipeDownToClose(onClose: () -> Unit): Modifier {
    val scope = rememberCoroutineScope()
    val close by rememberUpdatedState(onClose)
    var offset by remember { mutableFloatStateOf(0f) }
    var height by remember { mutableIntStateOf(1) }
    val flingVelocity = with(LocalDensity.current) { 1200.dp.toPx() }

    fun settle(velocity: Float) {
        if (offset <= 0f) return
        val dismiss = offset > height * 0.25f || velocity > flingVelocity
        scope.launch {
            val target = if (dismiss) height.toFloat() else 0f
            animate(offset, target, initialVelocity = velocity) { v, _ -> offset = v }
            if (dismiss) close()
        }
    }

    val connection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // 画面を下げている途中で上に戻したら、一覧より先に画面を戻す
                if (available.y < 0 && offset > 0f) {
                    val used = maxOf(available.y, -offset)
                    offset += used
                    return Offset(0f, used)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                // 一覧がいちばん上で、まだ下に引いているぶんを画面に回す（指で引いたときだけ）
                if (available.y > 0 && source == NestedScrollSource.UserInput) {
                    offset += available.y
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (offset > 0f) {
                    settle(available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }

    return this
        .onSizeChanged { height = it.height.coerceAtLeast(1) }
        .graphicsLayer { translationY = offset }
        .nestedScroll(connection)
        .draggable(
            state = rememberDraggableState { delta -> offset = (offset + delta).coerceAtLeast(0f) },
            orientation = Orientation.Vertical,
            onDragStopped = { velocity -> settle(velocity) },
        )
}
