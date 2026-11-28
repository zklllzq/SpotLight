package com.xmankevin.lightspot.ui.unified
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.launch

/** 指示器横滑热区最小高度（圆点很小，扩大可点/可滑区域，不改变圆点视觉尺寸）。 */
private val UnifiedPagerIndicatorSwipeHotspotMinHeight = 32.dp

/** 指示器松手后按速度切页的阈值（px/s）；低于此则按 offsetFraction 吸附。 */
private const val PagerIndicatorFlingVelocityThreshold = 400f

/**
 * 统一分页指示器：最多显示 [maxVisibleDots] 个点。
 * - 不超过 8 页：静态圆点 + 选中/边缘缩小动画。
 * - 超过 8 页且在正数 1～3 页或倒数 1～3 页：静态窗口，选中可在第 1～4 或倒数 1～4 位。
 * - 超过 8 页且在中间段（从第 4 页到倒数第 4 页）：
 *   - 往下一页：整行左移（最左消失、右边圆点左移并选中、最右新点进入并缩小），直到当前在倒数 1～3 页；
 *   - 往上一页：整行右移（最右消失、左边圆点右移并选中、最左新点进入并缩小），直到当前在正数 1～3 页。
 * 所有移动与变形带过渡动画。
 * 圆点为实色（不接入方案 B/C 液态玻璃）。
 *
 * @param pagerState 非 null 且多页时，指示器整行区域可作为横滑热区，驱动同一 [PagerState] 切页；
 * 方向与内容区 [UnifiedHorizontalPager] 一致（手指左滑 → 下一页），松手后 [animateScrollToPage] 强制整页吸附。
 */
@Composable
fun UnifiedPagerIndicator(
    pageCount: Int,
    currentPage: Int,
    modifier: Modifier = Modifier,
    pagerState: PagerState? = null,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
    activeDotSize: Dp = 7.dp,
    inactiveDotSize: Dp = 5.dp,
    shrunkDotSize: Dp = 3.dp,
    dotSpacing: Dp = 2.dp,
    maxVisibleDots: Int = 8,
    transitionDurationMs: Int = 250,
) {
    if (pageCount <= 0) return
    val safeCurrent = currentPage.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
    val activeCapsuleWidth = activeDotSize * 1.5f
    val slotWidth = activeCapsuleWidth + dotSpacing

    val swipePagerState = pagerState?.takeIf { pageCount > 1 }
    val swipeHotspotModifier = if (swipePagerState != null) {
        Modifier.pagerIndicatorSwipeHotspot(
            pagerState = swipePagerState,
            pageCount = pageCount,
        )
    } else {
        Modifier
    }

    val maxWindowStart = (pageCount - maxVisibleDots).coerceAtLeast(0)
    val windowStart = if (pageCount <= maxVisibleDots) {
        0
    } else {
        when {
            safeCurrent <= 2 -> 0
            safeCurrent >= pageCount - 3 -> pageCount - maxVisibleDots
            else -> safeCurrent - 3
        }.coerceIn(0, maxWindowStart)
    }

    var previousPage by remember { mutableIntStateOf(safeCurrent) }
    var previousWindowStart by remember { mutableIntStateOf(windowStart) }
    var fromStart by remember { mutableIntStateOf(0) }
    var toStart by remember { mutableIntStateOf(0) }
    var isAnimating by remember { mutableStateOf(false) }
    val transitionProgress = remember { Animatable(1f) }

    LaunchedEffect(safeCurrent, pageCount, windowStart) {
        when {
            safeCurrent == previousPage -> {
                previousWindowStart = windowStart
            }
            abs(safeCurrent - previousPage) > 1 -> {
                previousPage = safeCurrent
                previousWindowStart = windowStart
                isAnimating = false
                transitionProgress.snapTo(1f)
            }
            windowStart != previousWindowStart -> {
                fromStart = previousWindowStart
                toStart = windowStart
                isAnimating = true
                transitionProgress.snapTo(0f)
                transitionProgress.animateTo(
                    1f,
                    animationSpec = tween(transitionDurationMs, easing = FastOutSlowInEasing)
                )
                previousWindowStart = windowStart
                previousPage = safeCurrent
                isAnimating = false
            }
            else -> {
                previousPage = safeCurrent
                previousWindowStart = windowStart
            }
        }
    }

    val showSlidingRow = pageCount > maxVisibleDots && isAnimating
    val progress = transitionProgress.value
    val rootModifier = modifier.then(swipeHotspotModifier)

    if (showSlidingRow) {
        val direction = toStart - fromStart
        val pageRange = if (direction > 0) {
            fromStart..minOf(fromStart + 8, pageCount - 1)
        } else {
            (fromStart - 1).coerceAtLeast(0)..(fromStart + 7).coerceAtMost(pageCount - 1)
        }
        Box(
            modifier = rootModifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Box(modifier = Modifier.width(slotWidth * maxVisibleDots)) {
                for (pageIndex in pageRange) {
                    val startSlot = (pageIndex - fromStart).toFloat()
                    val endSlot = (pageIndex - toStart).toFloat()
                    val currentSlot = startSlot + (endSlot - startSlot) * progress
                    if (currentSlot < -0.5f || currentSlot > 7.5f) continue
                    val isSelected = pageIndex == safeCurrent
                    val isLeftEdge = currentSlot <= 0.5f
                    val isRightEdge = currentSlot >= 6.5f
                    val targetHeight = when {
                        isSelected -> activeDotSize
                        isLeftEdge -> shrunkDotSize
                        isRightEdge -> shrunkDotSize
                        else -> inactiveDotSize
                    }
                    val targetWidth = if (isSelected) activeCapsuleWidth else targetHeight
                    val animatedWidth by animateDpAsState(
                        targetValue = targetWidth,
                        animationSpec = tween(transitionDurationMs, easing = FastOutSlowInEasing),
                        label = "slidingDotWidth"
                    )
                    val animatedHeight by animateDpAsState(
                        targetValue = targetHeight,
                        animationSpec = tween(transitionDurationMs / 2, easing = FastOutSlowInEasing),
                        label = "slidingDotHeight"
                    )
                    val offsetDp = (currentSlot * slotWidth.value).dp
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .offset(x = offsetDp)
                            .width(slotWidth),
                        contentAlignment = Alignment.Center
                    ) {
                        UnifiedPagerIndicatorDot(
                            width = animatedWidth,
                            height = animatedHeight,
                            color = if (isSelected) activeColor else inactiveColor,
                            selected = isSelected,
                        )
                    }
                }
            }
        }
    } else {
        val dotIndices = if (pageCount <= maxVisibleDots) {
            (0 until pageCount).toList()
        } else {
            val visibleCount = minOf(maxVisibleDots, pageCount - windowStart)
            (0 until visibleCount).map { windowStart + it }
        }
        Row(
            modifier = rootModifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            dotIndices.forEachIndexed { dotPosition, pageForDot ->
                val isSelected = pageForDot == safeCurrent
                val isLeftEdge = dotPosition == 0 && pageCount > maxVisibleDots && pageForDot > 0
                val isRightEdge = dotPosition == dotIndices.lastIndex && pageCount > maxVisibleDots && pageForDot < pageCount - 1
                val targetHeight = when {
                    isSelected -> activeDotSize
                    isLeftEdge -> shrunkDotSize
                    isRightEdge -> shrunkDotSize
                    else -> inactiveDotSize
                }
                val targetWidth = if (isSelected) activeCapsuleWidth else targetHeight
                val animatedWidth by animateDpAsState(
                    targetValue = targetWidth,
                    animationSpec = tween(200, easing = FastOutSlowInEasing),
                    label = "pagerDotWidth"
                )
                val animatedHeight by animateDpAsState(
                    targetValue = targetHeight,
                    animationSpec = tween(200, easing = FastOutSlowInEasing),
                    label = "pagerDotHeight"
                )
                Box(
                    modifier = Modifier
                        .padding(horizontal = dotSpacing / 2)
                        .size(width = activeCapsuleWidth, height = activeDotSize),
                    contentAlignment = Alignment.Center
                ) {
                    UnifiedPagerIndicatorDot(
                        width = animatedWidth,
                        height = animatedHeight,
                        color = if (isSelected) activeColor else inactiveColor,
                        selected = isSelected,
                    )
                }
            }
        }
    }
}

/**
 * 指示器横滑热区：方向对齐内容区 HorizontalPager（LTR 手指左滑 → 下一页），
 * 松手后 [PagerState.animateScrollToPage] 强制整页吸附，避免停在半页。
 */
@Composable
private fun Modifier.pagerIndicatorSwipeHotspot(
    pagerState: PagerState,
    pageCount: Int,
): Modifier {
    val scope = rememberCoroutineScope()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // 用户手势（LTR）：右→左（delta<0）→ 下一页；左→右（delta>0）→ 上一页。
    // 与 HorizontalPager 一致：dispatchRawDelta(-delta)。
    val dragToScrollSign = if (isRtl) 1f else -1f
    val draggableState = rememberDraggableState { delta ->
        pagerState.dispatchRawDelta(delta * dragToScrollSign)
    }
    return this
        .heightIn(min = UnifiedPagerIndicatorSwipeHotspotMinHeight)
        .draggable(
            state = draggableState,
            orientation = Orientation.Horizontal,
            onDragStopped = { velocity ->
                // 转到 Pager 前进坐标系：正 = 朝向更大 pageIndex
                val scrollForwardVelocity = velocity * dragToScrollSign
                scope.launch {
                    settlePagerAfterIndicatorDrag(
                        pagerState = pagerState,
                        pageCount = pageCount,
                        scrollForwardVelocity = scrollForwardVelocity,
                    )
                }
            },
        )
}

/**
 * 指示器拖拽结束后整页吸附。
 * [scrollForwardVelocity]：正 = 朝向更大 pageIndex（与 [PagerState.dispatchRawDelta] 正方向一致）。
 */
private suspend fun settlePagerAfterIndicatorDrag(
    pagerState: PagerState,
    pageCount: Int,
    scrollForwardVelocity: Float,
) {
    val lastIndex = (pageCount - 1).coerceAtLeast(0)
    val page = pagerState.currentPage.coerceIn(0, lastIndex)
    val offset = pagerState.currentPageOffsetFraction
    val target = when {
        scrollForwardVelocity >= PagerIndicatorFlingVelocityThreshold ->
            (page + 1).coerceAtMost(lastIndex)
        scrollForwardVelocity <= -PagerIndicatorFlingVelocityThreshold ->
            (page - 1).coerceAtLeast(0)
        offset >= 0.5f -> (page + 1).coerceAtMost(lastIndex)
        offset <= -0.5f -> (page - 1).coerceAtLeast(0)
        else -> page
    }
    // 半页残留或目标页不同时一律 animate，避免停在 offsetFraction 中间
    if (target != page || abs(offset) > 0.001f) {
        pagerState.animateScrollToPage(target)
    }
}

/** 指示器单点：实色圆点（不接入方案 B/C）。 */
@Composable
private fun UnifiedPagerIndicatorDot(
    width: Dp,
    height: Dp,
    color: Color,
    @Suppress("UNUSED_PARAMETER") selected: Boolean,
) {
    val shape: Shape = RoundedCornerShape(height / 2)
    Box(
        modifier = Modifier
            .size(width = width, height = height)
            .unifiedAntiAliasedClip(shape)
            .background(color, shape),
    )
}
