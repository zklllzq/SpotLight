package com.xmankevin.lightspot.ui.unified.fade

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 页面下边缘渐隐高度。画在已有页面壳上，颜色取页面背景，不另挂 Backdrop 采样层。
 */
internal val PageBottomEdgeFadeHeight: Dp = 32.dp

internal class PageBottomEdgeFadeStore {
    var overflows by mutableStateOf(false)
}

internal val LocalPageBottomEdgeFadeStore =
    androidx.compose.runtime.compositionLocalOf<PageBottomEdgeFadeStore?> { null }

internal val LocalPageBottomEdgeClearance =
    androidx.compose.runtime.compositionLocalOf { 0.dp }

/** 列表滚到底时，末项要停在渐隐条上沿。没有溢出时为 0。 */
@Composable
internal fun pageBottomEdgeClearance(): Dp = LocalPageBottomEdgeClearance.current

internal fun pageContentOverflows(
    totalItems: Int,
    firstVisibleIndex: Int,
    lastVisibleIndex: Int,
    contentSpanPx: Int,
    viewportSpanPx: Int,
): Boolean {
    if (totalItems <= 0) return false
    if (firstVisibleIndex > 0 || lastVisibleIndex < totalItems - 1) return true
    return contentSpanPx > viewportSpanPx
}

internal fun scrollRangeOverflows(maxValue: Int, clearancePx: Int): Boolean = maxValue > clearancePx

/**
 * 顶栏、底栏留白算进内容高度。只比可见项本身，会把「加上顶栏才超出一屏」判成没溢出，
 * 切一次横竖屏布局重测才出现渐隐条。
 * [canScrollForward]/[canScrollBackward] 是 Lazy 布局自己的结论，优先用它。
 */
internal fun pageBottomEdgeShouldShow(
    totalItems: Int,
    firstVisibleIndex: Int,
    lastVisibleIndex: Int,
    itemSpanPx: Int,
    viewportSpanPx: Int,
    beforeContentPaddingPx: Int,
    afterContentPaddingPx: Int,
    canScrollForward: Boolean,
    canScrollBackward: Boolean,
): Boolean {
    if (totalItems <= 0) return false
    if (canScrollForward || canScrollBackward) return true
    return pageContentOverflows(
        totalItems = totalItems,
        firstVisibleIndex = firstVisibleIndex,
        lastVisibleIndex = lastVisibleIndex,
        contentSpanPx = itemSpanPx + beforeContentPaddingPx + afterContentPaddingPx,
        viewportSpanPx = viewportSpanPx,
    )
}

/** 调试日志：渐隐判定用到的全部输入，真机排查「首次进页不出现」时对照。 */
internal fun lazyListPageOverflowTrace(state: LazyListState): String {
    val info = state.layoutInfo
    val visible = info.visibleItemsInfo
    val span = if (visible.isEmpty()) 0 else (visible.last().offset + visible.last().size) - visible.first().offset
    return "total=${info.totalItemsCount} first=${visible.firstOrNull()?.index} last=${visible.lastOrNull()?.index} " +
        "itemSpan=$span viewport=${info.viewportEndOffset - info.afterContentPadding - info.viewportStartOffset - info.beforeContentPadding} " +
        "before=${info.beforeContentPadding} after=${info.afterContentPadding} " +
        "canFwd=${state.canScrollForward} canBack=${state.canScrollBackward}"
}

internal fun lazyListPageOverflows(state: LazyListState): Boolean {
    val info = state.layoutInfo
    val visible = info.visibleItemsInfo
    if (info.totalItemsCount <= 0 || visible.isEmpty()) return false
    val first = visible.first()
    val last = visible.last()
    val viewportSpan = (info.viewportEndOffset - info.afterContentPadding) -
        (info.viewportStartOffset + info.beforeContentPadding)
    return pageBottomEdgeShouldShow(
        totalItems = info.totalItemsCount,
        firstVisibleIndex = first.index,
        lastVisibleIndex = last.index,
        itemSpanPx = (last.offset + last.size) - first.offset,
        viewportSpanPx = viewportSpan,
        beforeContentPaddingPx = info.beforeContentPadding,
        afterContentPaddingPx = info.afterContentPadding,
        canScrollForward = state.canScrollForward,
        canScrollBackward = state.canScrollBackward,
    )
}

@Composable
internal fun PageBottomEdgeFadeOverlay(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .fillMaxWidth()
            .height(PageBottomEdgeFadeHeight)
            .pointerInteropFilter { false },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.Transparent,
                    1f to color,
                ),
            )
        }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(1.dp)
                .background(color),
        )
    }
}
