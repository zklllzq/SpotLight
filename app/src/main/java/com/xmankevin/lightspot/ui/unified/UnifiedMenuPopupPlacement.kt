package com.xmankevin.lightspot.ui.unified

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupPositionProvider
import com.xmankevin.lightspot.ui.unified.menu.MenuCorner
import com.xmankevin.lightspot.ui.unified.menu.menuTopLeftFor

/**
 * 统一菜单弹出定位（纯几何）：横屏分栏 pane 换算、一级 [MenuPopupPositionProvider]、
 * 二级 [SubmenuPopupPositionProvider]；由 [UnifiedMenuOverlayLayer] 内的宿主消费。
 */

/** 横屏父子级分栏：定位仍按 anchor 所在 pane；绘制走根级 overlay，避免落在页 layerBackdrop 内点不收。 */
enum class SplitPaneMenuHostSide { Left, Right }

internal fun resolveSplitPaneDividerWindowX(
    leftPaneWidthPx: Int,
    rowOriginWindowX: Int,
): Int = rowOriginWindowX + leftPaneWidthPx

internal fun resolveMenuSplitPaneSide(
    anchorInWindow: IntRect,
    leftPaneWidthPx: Int,
    rowOriginWindowX: Int = 0,
): SplitPaneMenuHostSide? {
    if (leftPaneWidthPx <= 0) return null
    val splitLineX = resolveSplitPaneDividerWindowX(leftPaneWidthPx, rowOriginWindowX)
    val anchorCenterX = anchorInWindow.left + anchorInWindow.width / 2
    return if (anchorCenterX < splitLineX) {
        SplitPaneMenuHostSide.Left
    } else {
        SplitPaneMenuHostSide.Right
    }
}

internal data class MenuPanePlacementForHost(
    val anchorInPane: IntRect,
    val paneSize: IntSize,
    val paneDeltaX: Int,
)

/** Row 级 menu host：anchor 先换算到所在 pane 坐标系，再转回 host offset 定位。 */
internal fun resolveMenuPanePlacementForHost(
    relativeAnchor: IntRect,
    containerOffset: IntOffset,
    windowPx: IntSize,
    paneSplitPx: Int,
    splitLineWindowX: Int,
    splitPaneRowOriginWindowX: Int,
    splitPaneHostSide: SplitPaneMenuHostSide?,
): MenuPanePlacementForHost {
    if (paneSplitPx <= 0 || splitPaneHostSide == null) {
        return MenuPanePlacementForHost(
            anchorInPane = relativeAnchor,
            paneSize = windowPx,
            paneDeltaX = 0,
        )
    }
    val paneOffsetX = when (splitPaneHostSide) {
        SplitPaneMenuHostSide.Left -> splitPaneRowOriginWindowX
        SplitPaneMenuHostSide.Right -> splitLineWindowX
    }
    val paneSize = when (splitPaneHostSide) {
        SplitPaneMenuHostSide.Left -> IntSize(paneSplitPx, windowPx.height)
        SplitPaneMenuHostSide.Right -> IntSize(
            (windowPx.width - splitLineWindowX).coerceAtLeast(0),
            windowPx.height,
        )
    }
    val paneDeltaX = paneOffsetX - containerOffset.x
    val anchorInPane = relativeAnchor.copy(
        left = relativeAnchor.left - paneDeltaX,
        right = relativeAnchor.right - paneDeltaX,
    )
    return MenuPanePlacementForHost(
        anchorInPane = anchorInPane,
        paneSize = paneSize,
        paneDeltaX = paneDeltaX,
    )
}

/**
 * Popup 首帧测量或菜单高于可视区时 [min] 可能大于 [max]；
 * 贴起始边放置，避免 [kotlin.ranges.coerceIn] 空区间崩溃。
 */
internal fun coercePopupAxis(value: Int, min: Int, max: Int): Int =
    if (min <= max) value.coerceIn(min, max) else min

/** 二级菜单与关联一级项之间的水平间距。 */
internal val SubmenuGapDp = 8.dp

/** 二级菜单用于空间判断的最小宽度（首次测量可能为 0，需用合理宽度判断左右哪侧可放下）。 */
internal val SubmenuMinWidthForPlacementDp = 200.dp

/**
 * 二级菜单可用高度（px）：与触发项顶对齐，从触发项顶到底边距；面板按它限高、内部滚动，
 * 不再整块被钳制往上推离触发项。触发项贴近底部时至少给半个可用高，余下仍由钳制往上让。
 */
internal fun submenuRoomBelowTrigger(
    triggerTop: Int,
    windowHeight: Int,
    marginPx: Int,
    bottomMarginPx: Int,
): Int {
    val bottom = windowHeight - maxOf(marginPx, bottomMarginPx)
    val below = bottom - triggerTop
    val halfUsable = (bottom - marginPx) / 2
    return maxOf(below, halfUsable).coerceAtLeast(0)
}

/**
 * 二级菜单位置：根据锚点与可用空间智能选择左侧或右侧弹出，优先末端外侧，超出则改另一侧，垂直顶对齐并限制在屏幕内。
 */
internal class SubmenuPopupPositionProvider(
    private val gapPx: Int,
    private val marginPx: Int,
    private val bottomMarginPx: Int = 0,
    private val minPopupWidthPx: Int,
    private val overrideWindowSize: IntSize? = null,
    private val overrideAnchorInWindow: IntRect? = null
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val w = overrideWindowSize?.width ?: windowSize.width
        val h = overrideWindowSize?.height ?: windowSize.height
        val anchor = overrideAnchorInWindow ?: anchorBounds
        val minX = marginPx
        val effectiveWidth = maxOf(popupContentSize.width, minPopupWidthPx)
        val maxXForFit = w - marginPx - effectiveWidth
        val maxXReal = w - marginPx - popupContentSize.width
        val (xOnEndSide, xOnStartSide) = if (layoutDirection == LayoutDirection.Ltr) {
            (anchor.right + gapPx) to (anchor.left - gapPx - popupContentSize.width)
        } else {
            (anchor.left - gapPx - popupContentSize.width) to (anchor.right + gapPx)
        }
        val endSideFits = xOnEndSide in minX..maxXForFit
        val startSideFits = xOnStartSide in minX..maxXForFit
        val anchorOnRightHalf = anchor.right > w / 2
        val x = when {
            anchorOnRightHalf && startSideFits -> xOnStartSide
            anchorOnRightHalf && endSideFits -> xOnEndSide
            anchorOnRightHalf -> coercePopupAxis(xOnStartSide, -popupContentSize.width, maxXReal)
                .takeIf { it <= maxXReal } ?: coercePopupAxis(xOnEndSide, minX, maxXReal)
            endSideFits -> xOnEndSide
            startSideFits -> xOnStartSide
            else -> coercePopupAxis(xOnStartSide, -popupContentSize.width, maxXReal)
                .takeIf { it <= maxXReal } ?: coercePopupAxis(xOnEndSide, minX, maxXReal)
        }
        val effectiveBottomMarginPx = maxOf(marginPx, bottomMarginPx)
        val minY = marginPx
        val maxY = h - effectiveBottomMarginPx - popupContentSize.height
        val y = coercePopupAxis(anchor.top, minY, maxY)
        return IntOffset(x, y)
    }
}

internal fun Rect.toIntRect(): IntRect = IntRect(
    left = left.toInt(),
    top = top.toInt(),
    right = right.toInt(),
    bottom = bottom.toInt()
)

/**
 * 提供统一菜单弹出位置：在 [alignment]+[offset] 基础上，将弹层限制在屏幕内，
 * 与上下左右边缘至少间隔 [marginPx]；底部可再取 [bottomMarginPx] 与 [marginPx] 的较大值，避免与系统导航区重叠。
 */
internal class MenuPopupPositionProvider(
    private val corner: MenuCorner,
    private val offset: IntOffset,
    private val marginPx: Int,
    private val gapPx: Int,
    private val bottomMarginPx: Int = 0,
    private val onPositionCalculated: (IntOffset) -> Unit = {}
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val topLeft = menuTopLeftFor(
            corner = corner,
            anchorRect = anchorBounds,
            menuSize = popupContentSize,
            gapPx = gapPx,
            layoutDirection = layoutDirection,
        )
        var x = topLeft.x + offset.x
        var y = topLeft.y + offset.y
        val minX = marginPx
        val maxX = windowSize.width - marginPx - popupContentSize.width
        x = coercePopupAxis(x, minX, maxX)
        val effectiveBottomMarginPx = maxOf(marginPx, bottomMarginPx)
        val minY = marginPx
        val maxY = windowSize.height - effectiveBottomMarginPx - popupContentSize.height
        y = coercePopupAxis(y, minY, maxY)
        return IntOffset(x, y).also(onPositionCalculated)
    }
}
