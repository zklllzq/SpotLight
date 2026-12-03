package com.xmankevin.lightspot.ui.article

import androidx.compose.foundation.pager.PagerState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * 全屏画廊实况播放中，播放层盖住 Pager：横向拖动时先撤掉播放（[onHorizontalDragStart]），
 * 同一根手指继续把 Pager 拉开，松手按 0.15 页阈值吸附。竖向拖动不接管。
 */
internal fun Modifier.livePhotoPlayingPagerSwipe(
    pagerState: PagerState,
    pageCount: Int,
    scope: CoroutineScope,
    active: () -> Boolean,
    onHorizontalDragStart: () -> Unit,
): Modifier = pointerInput(pageCount) {
    val slop = viewConfiguration.touchSlop
    awaitPointerEventScope {
        var tracking = false
        var dragging = false
        var totalX = 0f
        var totalY = 0f
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull() ?: continue
            if (change.changedToDownIgnoreConsumed()) {
                tracking = active()
                dragging = false
                totalX = 0f
                totalY = 0f
            }
            if (!tracking) continue
            if (!change.pressed) {
                if (dragging) {
                    val fraction = pagerState.currentPageOffsetFraction
                    val base = pagerState.currentPage
                    val target = when {
                        fraction > 0.15f -> base + 1
                        fraction < -0.15f -> base - 1
                        else -> base
                    }.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
                    scope.launch { pagerState.animateScrollToPage(target) }
                }
                tracking = false
                dragging = false
                continue
            }
            val delta = change.positionChange()
            totalX += delta.x
            totalY += delta.y
            if (!dragging && (abs(totalX) > slop || abs(totalY) > slop)) {
                dragging = abs(totalX) > abs(totalY)
                if (!dragging) {
                    tracking = false
                    continue
                }
                onHorizontalDragStart()
            }
            if (dragging) {
                change.consume()
                pagerState.dispatchRawDelta(-delta.x)
            }
        }
    }
}
