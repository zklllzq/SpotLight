package com.xmankevin.lightspot.ui.unified

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.unit.IntRect
import com.xmankevin.lightspot.ui.unified.field.localToWindowByCoordinateChain

/** 父级锚点（触发控件外层 Box）：Robolectric 下 [LayoutCoordinates.boundsInWindow] 可能为 0，回退 localToWindow+size。 */
internal fun parentAnchorBoundsInWindow(parent: LayoutCoordinates?): IntRect {
    if (parent == null) return IntRect.Zero
    val windowRect = parent.boundsInWindow()
    if (windowRect.width > 0f && windowRect.height > 0f) {
        return windowRect.toIntRect()
    }
    val topLeft = parent.localToWindowByCoordinateChain(Offset.Zero)
    val w = parent.size.width
    val h = parent.size.height
    if (w <= 0 || h <= 0) return IntRect.Zero
    return IntRect(
        left = topLeft.x.toInt(),
        top = topLeft.y.toInt(),
        right = topLeft.x.toInt() + w,
        bottom = topLeft.y.toInt() + h,
    )
}

internal fun shouldUnifiedMenuPublish(expanded: Boolean, anchorInWindow: IntRect): Boolean =
    expanded && anchorInWindow.width > 0 && anchorInWindow.height > 0

/**
 * SideEffect / onGloballyPositioned 每帧都会组一份新 entry（lambda 身份不同）。
 * 快照未变时跳过写入，避免 entry 变更 → 重组 → 再 publish 的 ~10ms 互踢。
 */
internal fun shouldSkipRedundantUnifiedMenuPublish(
    current: UnifiedMenuOverlayEntry?,
    next: UnifiedMenuOverlayEntry,
): Boolean {
    if (current == null || current.owner !== next.owner) return false
    return current.anchorBoundsInWindow == next.anchorBoundsInWindow &&
        current.expanded == next.expanded &&
        current.popupOffset == next.popupOffset &&
        current.containerColor == next.containerColor &&
        current.maxHeightDp == next.maxHeightDp &&
        current.contentMaxWidthDp == next.contentMaxWidthDp &&
        current.contentHorizontalPadding == next.contentHorizontalPadding &&
        current.bottomMarginDp == next.bottomMarginDp &&
        current.chromeBackdrop === next.chromeBackdrop &&
        current.hdrSlotRegistry === next.hdrSlotRegistry &&
        current.menuSplitPaneSide == next.menuSplitPaneSide
}
