package com.ktune.shared.ui

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import kotlin.math.abs

/**
 * 勢いをつけたスクロールが、[targetIndex] の項目がいちばん上に来る位置を通り過ぎようとしたら、そこで止める。
 * 止まったあとにもう一度スクロールすれば、そのまま先へ進める。指で動かしている間は止めない。
 */
@Composable
fun rememberStopAtItemFling(listState: LazyListState, targetIndex: Int): FlingBehavior {
    val decay = rememberSplineBasedDecay<Float>()
    val target by rememberUpdatedState(targetIndex)
    return remember(listState, decay) {
        object : FlingBehavior {
            /** 今の位置が、目標の項目がいちばん上に来る位置より前(-1)・ちょうど(0)・後(1)のどれか。 */
            fun side(t: Int): Int {
                val i = listState.firstVisibleItemIndex
                val o = listState.firstVisibleItemScrollOffset
                return when {
                    i < t -> -1
                    i > t -> 1
                    o > 0 -> 1
                    else -> 0
                }
            }

            /** 目標の項目の上端が一覧の上端からどれだけ下にあるか（見えていなければ null）。 */
            fun distanceToTarget(t: Int): Float? {
                val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == t } ?: return null
                return (info.offset - listState.layoutInfo.viewportStartOffset).toFloat()
            }

            override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
                val t = target
                if (abs(initialVelocity) < 1f) return initialVelocity
                val start = if (t >= 0) side(t) else 0
                // 今ちょうど目標の位置にいる、または目標から離れていく向きなら、止めない
                val watch = t >= 0 && ((initialVelocity > 0 && start < 0) || (initialVelocity < 0 && start > 0))
                var remaining = initialVelocity
                var last = 0f
                var stopped = false
                AnimationState(initialValue = 0f, initialVelocity = initialVelocity).animateDecay(decay) {
                    var delta = value - last
                    last = value
                    remaining = velocity
                    if (watch) {
                        // この1コマで目標を通り過ぎるなら、ちょうど目標のところまでにする
                        val d = distanceToTarget(t)
                        if (d != null && ((delta > 0 && d in 0f..delta) || (delta < 0 && d in delta..0f))) {
                            delta = d
                            stopped = true
                        }
                    }
                    val consumed = scrollBy(delta)
                    if (watch && !stopped) {
                        // 見えないほど大きく動いて通り過ぎたときの保険
                        val now = side(t)
                        if ((initialVelocity > 0 && now >= 0) || (initialVelocity < 0 && now <= 0)) stopped = true
                    }
                    if (stopped || abs(delta - consumed) > 0.5f) cancelAnimation()
                }
                if (stopped) {
                    distanceToTarget(t)?.let { if (it != 0f) scrollBy(it) }
                    return 0f
                }
                return remaining
            }
        }
    }
}
