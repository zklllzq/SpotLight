package com.xmankevin.lightspot.ui.unified
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerScope
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

import com.xmankevin.lightspot.ui.unified.fade.clipVerticalAllowHorizontalOverflow
/**
 * 统一横向分页：静止时内容保持 [contentHorizontalPadding] 边距，横滑过渡时内容穿过边距区域。
 * 通过 [parentHorizontalPadding] 突破父容器水平 padding，使 Pager 占满屏幕宽度；
 * 每页内容外包 [contentHorizontalPadding] 水平内边距，保证定位后与屏幕左右各保持 16dp。
 *
 * 标准用法：
 * - parentHorizontalPadding：与父容器水平 padding 一致（如 LazyColumn contentPadding 16.dp）
 * - contentHorizontalPadding：默认 16.dp，每页与屏幕左右各 16dp 间距
 * - startViewportExtra：仅向 start 多伸的视口（横屏 Rail）。走 Pager contentPadding，禁止加进每一页 start 内边距，静止位置不得左移
 * - pageSpacing：默认 16.dp，分页之间间距
 * - beyondViewportPageCount：默认跟 Foundation；标签密集网格须传 [DenseTagPagerBeyondViewportPageCount]
 * - heightFollowsCurrentPage：只向父级报告当前页固有高度（横滑插值），禁止用 height() 回灌约束把各页卡片拉成一样高
 * - followHeightClipVerticalOverflow：跟高时上下裁切的放宽量。页内子项自带阴影（标签）时传入，避免首末行阴影被切；
 *   须小于下方指示器的上间距，横滑时较高页才不会压到圆点
 */
@Composable
fun UnifiedHorizontalPager(
    state: PagerState,
    modifier: Modifier = Modifier,
    parentHorizontalPadding: Dp = 0.dp,
    contentHorizontalPadding: Dp = 16.dp,
    startViewportExtra: Dp = 0.dp,
    pageSpacing: Dp = 16.dp,
    verticalAlignment: Alignment.Vertical = Alignment.Top,
    beyondViewportPageCount: Int = PagerDefaults.BeyondViewportPageCount,
    heightFollowsCurrentPage: Boolean = false,
    followHeightClipVerticalOverflow: Dp = 0.dp,
    pageContent: @Composable PagerScope.(page: Int) -> Unit
) {
    val density = LocalDensity.current
    val parentPx = with(density) { parentHorizontalPadding.roundToPx() }
    val startExtraPx = with(density) { startViewportExtra.roundToPx().coerceAtLeast(0) }
    val startBreakoutPx = parentPx + startExtraPx
    val endBreakoutPx = parentPx
    val pageHeights = remember { mutableStateMapOf<Int, Int>() }
    val followGate = LocalUnclippedContentHeightFollowGate.current
    if (heightFollowsCurrentPage && followGate != null) {
        DisposableEffect(followGate, state) {
            val inMotion = { state.unifiedPagerHeightInMotion() }
            followGate.register(inMotion)
            onDispose { followGate.unregister(inMotion) }
        }
    }
    val clipVerticalOverflowPx = with(density) { followHeightClipVerticalOverflow.toPx() }
    val followHeightPx by remember(state, heightFollowsCurrentPage) {
        derivedStateOf {
            if (!heightFollowsCurrentPage) 0
            else unifiedPagerFollowHeightPx(
                pageHeights = pageHeights,
                currentPage = state.currentPage,
                offsetFraction = state.currentPageOffsetFraction,
            )
        }
    }
    val breakoutModifier = if (startBreakoutPx > 0 || endBreakoutPx > 0) {
        Modifier
            .graphicsLayer { clip = false }
            .layout { measurable, constraints ->
                val placeable = measurable.measure(
                    constraints.copy(maxWidth = constraints.maxWidth + startBreakoutPx + endBreakoutPx)
                )
                // 报告父级允许的宽度，避免被强制裁剪；不裁剪绘制，使滑动时能突破左右边距
                layout(constraints.maxWidth, placeable.height) {
                    placeable.place(-startBreakoutPx, 0)
                }
            }
    } else Modifier
    val followHeightModifier = if (heightFollowsCurrentPage) {
        Modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(
                    constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity),
                )
                val reported = if (followHeightPx > 0) followHeightPx else placeable.height
                layout(placeable.width.coerceAtMost(constraints.maxWidth), reported.coerceAtLeast(0)) {
                    placeable.place(0, 0)
                }
            }
            .clipVerticalAllowHorizontalOverflow(verticalOverflowPx = clipVerticalOverflowPx)
    } else {
        Modifier
    }

    HorizontalPager(
        state = state,
        modifier = modifier
            .fillMaxWidth()
            .then(followHeightModifier)
            .graphicsLayer { clip = false }
            .then(breakoutModifier),
        // 穿 Rail 用 Pager contentPadding，不把 Rail 宽加进每一页 start 内边距：
        // 页宽仍是内容区宽，横滑距离不变；静止页停在内容区，滑动中的页能画进 start 视口。
        contentPadding = PaddingValues(start = startViewportExtra),
        pageSpacing = pageSpacing,
        verticalAlignment = verticalAlignment,
        beyondViewportPageCount = beyondViewportPageCount,
        pageContent = { page ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .padding(
                        start = contentHorizontalPadding,
                        end = contentHorizontalPadding,
                    )
                    .onSizeChanged { size ->
                        if (heightFollowsCurrentPage && size.height > 0) {
                            pageHeights[page] = size.height
                        }
                    },
                contentAlignment = Alignment.TopStart,
            ) {
                pageContent(page)
            }
        }
    )
}

/**
 * 分页高度是否正被手势驱动。指示器热区走 dispatchRawDelta，不会置 isScrollInProgress，须同时看页偏移。
 */
internal fun PagerState.unifiedPagerHeightInMotion(): Boolean =
    isScrollInProgress || abs(currentPageOffsetFraction) >= UnifiedPagerSettledOffsetFraction

private const val UnifiedPagerSettledOffsetFraction = 0.001f

internal fun unifiedPagerFollowHeightPx(
    pageHeights: Map<Int, Int>,
    currentPage: Int,
    offsetFraction: Float,
): Int {
    val current = pageHeights[currentPage]?.takeIf { it > 0 } ?: 0
    if (current <= 0) return 0
    val offset = offsetFraction
    if (abs(offset) < UnifiedPagerSettledOffsetFraction) return current
    val nextPage = if (offset >= 0f) currentPage + 1 else currentPage - 1
    val next = pageHeights[nextPage]?.takeIf { it > 0 } ?: current
    val t = abs(offset).coerceIn(0f, 1f)
    return (current + (next - current) * t).roundToInt().coerceAtLeast(0)
}
