package com.xmankevin.lightspot.ui.unified.field

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates

/**
 * 组件在窗口坐标系下的包围盒 + 触点中心。
 *
 * 由 [computeInteractiveChromeWindowQuad] 产出：四角各做一次窗口变换后取 min/max，天然含各层
 * `graphicsLayer` 完整矩阵（scale / translation / transformOrigin），与 pivot 与仿射折算无关。
 */
@Immutable
data class InteractiveChromeWindowQuad(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val centerX: Float,
    val centerY: Float,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/**
 * 组件局部坐标 → 窗口坐标，沿坐标链逐层换算（含每层 graphicsLayer 形变）。
 *
 * 树外渲染层（窗口 HDR 光晕、HDR 玻璃采样槽）只能用这个，不能用 [LayoutCoordinates.localToWindow] /
 * `positionInRoot()`：Compose 1.12 的 `localToRoot` 在祖先没有位置类图层变换时读「到根偏移」缓存，
 * 布局阶段把内容放到负偏移（横屏列表 / 分页伸进侧栏带的 `place(-侧栏宽)`）不进这份缓存，
 * 每经过一层多算一个侧栏宽——光晕画到组件右边。`localPositionOf` 逐层走坐标链，与实际绘制位置一致。
 */
fun LayoutCoordinates.localToWindowByCoordinateChain(local: Offset): Offset {
    val root = findRootCoordinates()
    return root.localToWindow(root.localPositionOf(this, local))
}

/** 同 [localToWindowByCoordinateChain] 取左上角；替代 `positionInWindow()`。 */
fun LayoutCoordinates.positionInWindowByCoordinateChain(): Offset = localToWindowByCoordinateChain(Offset.Zero)

/**
 * 整个组件在窗口里的包围盒，不被祖先裁剪。与 `boundsInWindow()` 同一次逐层遍历（只是不裁），
 * 列表卡每次重新摆放都会调，不要拆成每个角各走一遍坐标链。
 */
fun LayoutCoordinates.unclippedBoundsInWindowByCoordinateChain(): Rect {
    val root = findRootCoordinates()
    val box = root.localBoundingBoxOf(this, clipBounds = false)
    val topLeft = root.localToWindow(box.topLeft)
    val bottomRight = root.localToWindow(box.bottomRight)
    return Rect(topLeft.x, topLeft.y, bottomRight.x, bottomRight.y)
}

/** 同 [localToWindowByCoordinateChain]，结果在根坐标系（HDR 玻璃采样槽与玻璃同用根坐标对齐）。 */
fun LayoutCoordinates.positionInRootByCoordinateChain(): Offset =
    findRootCoordinates().localPositionOf(this, Offset.Zero)

/**
 * 把组件局部尺寸与触点变换到窗口坐标系。
 *
 * 原先这段（四次 `localToWindow` + min/max）写在 [UnifiedInteractiveChromePressGlow] 的 composition
 * 体里，滚动期每次布局都会跑一遍；抽成纯函数后由**需求门开后**的调用点驱动（design D17 / tasks 2.6），
 * 并可在纯 JVM 下断言形变、位移、剪切下的包围盒是否正确。
 *
 * @param localToWindow 局部→窗口变换；生产传 [localToWindowByCoordinateChain]
 */
internal fun computeInteractiveChromeWindowQuad(
    widthPx: Float,
    heightPx: Float,
    touchPx: Offset,
    localToWindow: (Offset) -> Offset,
): InteractiveChromeWindowQuad {
    val topLeft = localToWindow(Offset(0f, 0f))
    val topRight = localToWindow(Offset(widthPx, 0f))
    val bottomLeft = localToWindow(Offset(0f, heightPx))
    val bottomRight = localToWindow(Offset(widthPx, heightPx))
    val center = localToWindow(touchPx)
    return InteractiveChromeWindowQuad(
        left = minOf(topLeft.x, topRight.x, bottomLeft.x, bottomRight.x),
        top = minOf(topLeft.y, topRight.y, bottomLeft.y, bottomRight.y),
        right = maxOf(topLeft.x, topRight.x, bottomLeft.x, bottomRight.x),
        bottom = maxOf(topLeft.y, topRight.y, bottomLeft.y, bottomRight.y),
        centerX = center.x,
        centerY = center.y,
    )
}

/**
 * 是否要把「布局坐标首次附着」写进 Snapshot。
 *
 * D17：滚动期每次 [onGloballyPositioned] 不得写 Snapshot。
 * 但按压光晕是按下才组合；禁形变路径（横屏 NavigationRail）没有 OuterTransform 动画帧，
 * 若不在 **未附着 → 已附着** 翻转时补一次重组，HDR overlay 会停在 `windowQuad == null` 的 unregister。
 */
internal fun shouldPublishFirstLayoutAttach(
    previouslyAttached: Boolean,
    nowAttached: Boolean,
): Boolean = !previouslyAttached && nowAttached

/**
 * 持有视觉 Box 的 [LayoutCoordinates] 引用（**非 Snapshot**）。
 *
 * 布局回调默认只写普通字段，避免滚动期逐组件重组；窗口几何在光晕需求门开后现算。
 * [record] 仅在首次附着时返回 true，供调用方写一次世代计数。
 */
internal class InteractiveFieldCoordinatesHolder {
    var coordinates: LayoutCoordinates? = null
        private set

    /**
     * 登记布局坐标。仅当从未附着变为 [LayoutCoordinates.isAttached] 时返回 true。
     */
    fun record(coords: LayoutCoordinates): Boolean {
        val wasAttached = coordinates?.isAttached == true
        coordinates = coords
        return shouldPublishFirstLayoutAttach(wasAttached, coords.isAttached)
    }
}
