package com.xmankevin.lightspot.ui.unified.fade
/**
 * 按压溢出滚动：无 Foundation [horizontalScroll]/[verticalScroll] 主轴硬 clip 的 [PressOverflowScrollState]
 * 与主轴放宽 clip 的横/纵滑 Modifier，供 [UnifiedCapsuleButton] / FormField 等按压形变穿出视口。
 * 渐隐遮罩见 [HorizontalScrollFade.kt]。
 */

import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastRoundToInt

/** 与 Foundation 横滑 clip 副轴扩 30dp 一致；主轴额外扩 [mainAxisOverflowPx] 供按压缩放/拖出。 */
private class PressOverflowHorizontalScrollClipShape(
    private val mainAxisOverflowPx: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val crossInflatePx = with(density) { ScrollableCrossAxisClipPadding.roundToPx().toFloat() }
        return Outline.Rectangle(
            Rect(
                left = -mainAxisOverflowPx,
                top = -crossInflatePx,
                right = size.width + mainAxisOverflowPx,
                bottom = size.height + crossInflatePx,
            ),
        )
    }
}

/** 纵滑：主轴上下可分别放宽，副轴左右放宽；弹窗 FixedHeight 底边须 0，避免超长盖住 footer。 */
private class PressOverflowVerticalScrollClipShape(
    private val topOverflowPx: Float,
    private val bottomOverflowPx: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val crossInflatePx = with(density) { ScrollableCrossAxisClipPadding.roundToPx().toFloat() }
        return Outline.Rectangle(
            Rect(
                left = -crossInflatePx,
                top = -topOverflowPx,
                right = size.width + crossInflatePx,
                bottom = size.height + bottomOverflowPx,
            ),
        )
    }
}

/** 对齐 Foundation [MaxSupportedElevation]（横滑 clip 副轴 padding）。 */
private val ScrollableCrossAxisClipPadding = 30.dp

/** 横滑筛选行：主轴 clip 放宽，避免 [UnifiedCapsuleButton] 拖出/形变时被 viewport 硬裁切。 */
private val FilterBarPressOverflowMainAxisPadding = 40.dp

/** 纵滑内容区：主轴 clip 放宽，避免弹窗/面板内 FormField 等按压形变被硬裁切。 */
internal val VerticalPressOverflowMainAxisPadding = 56.dp

/**
 * 无 Foundation [horizontalScroll]/[verticalScroll] 主轴硬 clip 的滚动 state；
 * [maxValue] 由内容/视口在主轴上的尺寸差计算。
 */
@Stable
class PressOverflowScrollState(initial: Int = 0) : ScrollableState {
    var value by mutableIntStateOf(initial)
        private set
    var contentWidthPx by mutableIntStateOf(0)
    var viewportWidthPx by mutableIntStateOf(0)
    var contentHeightPx by mutableIntStateOf(0)
    var viewportHeightPx by mutableIntStateOf(0)
    val maxValue: Int
        get() {
            val horizontal = (contentWidthPx - viewportWidthPx).coerceAtLeast(0)
            val vertical = (contentHeightPx - viewportHeightPx).coerceAtLeast(0)
            return maxOf(horizontal, vertical)
        }

    /** 弹窗打开时复位；禁止 focus bringIntoView 把内容顶到标题/弹窗上缘。 */
    fun snapTo(newValue: Int) {
        value = newValue.coerceIn(0, maxValue.coerceAtLeast(0))
        accumulator = 0f
    }

    private var accumulator by mutableFloatStateOf(0f)
    private val scrollableState = ScrollableState {
        val absolute = value + it + accumulator
        val newValue = absolute.coerceIn(0f, maxValue.toFloat())
        val consumed = newValue - value
        val consumedInt = consumed.fastRoundToInt()
        value += consumedInt
        accumulator = consumed - consumedInt
        if (absolute != newValue) consumed else it
    }

    override suspend fun scroll(
        scrollPriority: MutatePriority,
        block: suspend ScrollScope.() -> Unit,
    ) = scrollableState.scroll(scrollPriority, block)

    override fun dispatchRawDelta(delta: Float): Float = scrollableState.dispatchRawDelta(delta)

    override val isScrollInProgress: Boolean
        get() = scrollableState.isScrollInProgress

    override val canScrollForward: Boolean
        get() = value < maxValue

    override val canScrollBackward: Boolean
        get() = value > 0

    override val lastScrolledForward: Boolean
        get() = scrollableState.lastScrolledForward

    override val lastScrolledBackward: Boolean
        get() = scrollableState.lastScrolledBackward
}

@Composable
fun rememberPressOverflowScrollState(initial: Int = 0): PressOverflowScrollState =
    remember { PressOverflowScrollState(initial) }

@Composable
internal fun Modifier.pressOverflowHorizontalScroll(
    state: PressOverflowScrollState,
    mainAxisOverflow: Dp = FilterBarPressOverflowMainAxisPadding,
): Modifier {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val overflowPx = with(density) { mainAxisOverflow.toPx() }
    val reverseDirection = ScrollableDefaults.reverseDirection(
        layoutDirection = layoutDirection,
        orientation = Orientation.Horizontal,
        reverseScrolling = false,
    )
    return this
        .graphicsLayer { clip = false }
        .onSizeChanged { state.viewportWidthPx = it.width }
        .clip(PressOverflowHorizontalScrollClipShape(overflowPx))
        .scrollable(
            state = state,
            orientation = Orientation.Horizontal,
            reverseDirection = reverseDirection,
            flingBehavior = ScrollableDefaults.flingBehavior(),
        )
}

@Composable
internal fun Modifier.pressOverflowVerticalScroll(
    state: PressOverflowScrollState,
    mainAxisOverflow: Dp = VerticalPressOverflowMainAxisPadding,
    /** 底边外扩；弹窗固定视口传 0.dp，禁止超长内容画出 footer。 */
    bottomOverflow: Dp = mainAxisOverflow,
): Modifier {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val topOverflowPx = with(density) { mainAxisOverflow.toPx() }
    val bottomOverflowPx = with(density) { bottomOverflow.toPx() }
    val reverseDirection = ScrollableDefaults.reverseDirection(
        layoutDirection = layoutDirection,
        orientation = Orientation.Vertical,
        reverseScrolling = false,
    )
    return this
        .graphicsLayer { clip = false }
        .onSizeChanged {
            if (state.viewportHeightPx != it.height) {
                state.viewportHeightPx = it.height
            }
        }
        .clip(PressOverflowVerticalScrollClipShape(topOverflowPx, bottomOverflowPx))
        .scrollable(
            state = state,
            orientation = Orientation.Vertical,
            reverseDirection = reverseDirection,
            flingBehavior = ScrollableDefaults.flingBehavior(),
        )
}
