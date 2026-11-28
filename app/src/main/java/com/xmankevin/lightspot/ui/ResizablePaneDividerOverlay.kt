package com.xmankevin.lightspot.ui

import com.xmankevin.lightspot.ui.adaptive.LocalAdaptivePaneDrag
import com.xmankevin.lightspot.ui.adaptive.LocalPaneDragIdleEpoch
import com.xmankevin.lightspot.ui.adaptive.AdaptivePaneWidthHolder
import com.xmankevin.lightspot.ui.adaptive.adaptivePaneDividerOverlayOffset
import com.xmankevin.lightspot.ui.adaptive.PaneDividerTouchZoneCoordinatesHolder
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.xmankevin.lightspot.ui.unified.LocalAdaptivePaneDragging
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.material3.MaterialTheme
import com.xmankevin.lightspot.ui.unified.LocalLeftPaneSplitPx
import com.xmankevin.lightspot.ui.unified.LocalSplitPaneRowOriginWindowX
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedPaneDividerHandleChrome
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedPaneDividerSeam
import com.xmankevin.lightspot.ui.unified.chrome.mapPaneDividerFingerToHandleLocalAfterPaneMove
import com.xmankevin.lightspot.ui.unified.chrome.rememberUnifiedInteractiveChromeLayout
import com.xmankevin.lightspot.ui.unified.chrome.rememberUnifiedInteractiveChromeState
import com.xmankevin.lightspot.ui.unified.chrome.updatePaneDividerHandleChromeFinger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue



/** 叠加在双栏父容器 [Box] 内：不占 Row 槽位，左缘对齐左栏右边界；仅手柄条参与 hit-test。 */
@Composable
internal fun BoxScope.ResizablePaneDividerOverlay(
    widthHolder: AdaptivePaneWidthHolder,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var isDragging by remember { mutableStateOf(false) }
    var seamPressed by remember { mutableStateOf(false) }
    val touchWidth = 32.dp
    val handleVisualWidth = 12.dp
    val handleVisualHeight = 56.dp
    val dividerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val chromeState = rememberUnifiedInteractiveChromeState()
    val chromeLayout = rememberUnifiedInteractiveChromeLayout()
    val touchWidthPx = with(density) { touchWidth.roundToPx() }
    val handleWidthPx = with(density) { handleVisualWidth.roundToPx() }
    val handleHeightPx = with(density) { handleVisualHeight.roundToPx() }
    val handleSizePx = remember(handleWidthPx, handleHeightPx) {
        IntSize(handleWidthPx, handleHeightPx)
    }
    // 触控区随栏宽每帧平移；坐标走非 Snapshot holder，拖拽 delta 必须用 root 坐标。
    val touchZoneHolder = remember { PaneDividerTouchZoneCoordinatesHolder() }
    val paneDrag = LocalAdaptivePaneDrag.current
    androidx.compose.runtime.SideEffect {
        chromeLayout.contentSizePx = handleSizePx
    }

    CompositionLocalProvider(LocalAdaptivePaneDragging provides isDragging) {
    Box(
        modifier = Modifier
            .align(Alignment.CenterStart)
            .adaptivePaneDividerOverlayOffset(widthHolder, touchWidth)
            .fillMaxHeight()
            .width(touchWidth)
            .zIndex(20f)
            .onGloballyPositioned { touchZoneHolder.coordinates = it }
            .pointerInput(widthHolder, chromeState, chromeLayout, touchWidthPx, handleSizePx, paneDrag) {
                var lastIdleUpMs = 0L
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    isDragging = false
                    seamPressed = true
                    chromeState.resetDeformScale()
                    chromeState.scaleState.isPressed = true
                    val touchSize = IntSize(touchWidthPx, size.height)
                    chromeLayout.contentSizePx = handleSizePx
                    var dragging = false
                    try {
                    // 绝对跟手：按下时锁定视觉宽度与 root X；之后目标宽 = 起点宽 + (当前 rootX − 起点 rootX)。
                    // 不用逐帧局部 delta，避免触控区随栏宽平移时「吃掉」位移、必须拖很远才动。
                    fun rootXOf(local: Offset): Float {
                        val coords = touchZoneHolder.coordinates
                        return if (coords != null && coords.isAttached) {
                            coords.localToRoot(local).x
                        } else {
                            local.x
                        }
                    }
                    val gestureStartVisualWidth = widthHolder.visualWidthDp()
                    val gestureStartRootX = rootXOf(down.position)
                    val gestureStartTouchLeft = run {
                        val coords = touchZoneHolder.coordinates
                        if (coords != null && coords.isAttached) {
                            coords.localToRoot(Offset.Zero).x
                        } else {
                            0f
                        }
                    }
                    fun updateChromeFromFinger(pointerLocal: Offset) {
                        val coords = touchZoneHolder.coordinates
                        val fingerRoot = if (coords != null && coords.isAttached) {
                            coords.localToRoot(pointerLocal)
                        } else {
                            pointerLocal
                        }
                        val touchTop = if (coords != null && coords.isAttached) {
                            coords.localToRoot(Offset.Zero).y
                        } else {
                            0f
                        }
                        val startW = with(density) { gestureStartVisualWidth.toPx() }
                        val newW = with(density) { widthHolder.visualWidthDp().toPx() }
                        val handleLocal = mapPaneDividerFingerToHandleLocalAfterPaneMove(
                            fingerRoot = fingerRoot,
                            newTouchZoneRootTopLeft = Offset(
                                x = gestureStartTouchLeft + (newW - startW),
                                y = touchTop,
                            ),
                            touchSize = touchSize,
                            handleSize = handleSizePx,
                        )
                        updatePaneDividerHandleChromeFinger(chromeState, chromeLayout, handleLocal)
                    }
                    updateChromeFromFinger(down.position)
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        val rootX = rootXOf(change.position)
                        val totalDeltaPx = rootX - gestureStartRootX
                        if (!dragging &&
                            kotlin.math.abs(totalDeltaPx) > viewConfiguration.touchSlop
                        ) {
                            dragging = true
                            isDragging = true
                            paneDrag.setInProgress(true)
                            com.xmankevin.lightspot.util.perf.WindowRefreshRateCoordinator.acquireHigh()
                        }
                        if (dragging) {
                            change.consume()
                            val absoluteWidth =
                                gestureStartVisualWidth + with(density) { totalDeltaPx.toDp() }
                            widthHolder.setAbsoluteDragWidth(absoluteWidth) {
                                haptic.performHapticFeedback(
                                    androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress,
                                )
                            }
                        }
                        // 栏宽更新后再映射：光晕跟手指，不钉手柄中心；root 映射避免触控区平移把位移吃掉。
                        updateChromeFromFinger(change.position)
                    }
                    } finally {
                    isDragging = false
                    seamPressed = false
                    paneDrag.setInProgress(false)
                    if (dragging) {
                        com.xmankevin.lightspot.util.perf.WindowRefreshRateCoordinator.releaseHigh()
                    }
                    chromeState.scaleState.isPressed = false
                    chromeState.triggerReleaseRipple()
                    if (dragging) {
                        widthHolder.persistWidth(scope)
                    } else {
                        val now = android.os.SystemClock.uptimeMillis()
                        if (now - lastIdleUpMs in 1..280) {
                            widthHolder.resetToDefault(scope)
                            lastIdleUpMs = 0L
                        } else {
                            lastIdleUpMs = now
                        }
                    }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        UnifiedPaneDividerSeam(
            lit = seamPressed,
            atLimit = isDragging && widthHolder.seamAtLimit(),
            restColor = dividerColor,
            limitColor = androidx.compose.ui.graphics.Color(com.xmankevin.lightspot.core.motion.FluxFrameMotionPolicy.SEAM_LIMIT_ARGB),
            modifier = Modifier.zIndex(0f),
        )
        UnifiedPaneDividerHandleChrome(
            chromeState = chromeState,
            chromeLayout = chromeLayout,
            handleVisualWidth = handleVisualWidth,
            handleVisualHeight = handleVisualHeight,
            modifier = Modifier.zIndex(1f),
        )
    }
    }
}

@Composable
internal fun ProvideHomeTabPagerLocals(
    leftPaneSplitPx: Int,
    splitPaneRowOriginWindowX: Int,
    content: @Composable () -> Unit,
) {
    val epoch = LocalAdaptivePaneDrag.current.idleEpoch
    CompositionLocalProvider(
        LocalLeftPaneSplitPx provides leftPaneSplitPx,
        LocalSplitPaneRowOriginWindowX provides splitPaneRowOriginWindowX,
        LocalPaneDragIdleEpoch provides epoch,
        content = content,
    )
}

/** @deprecated 使用 [ResizablePaneDividerOverlay] 置于双栏 [Box] 内，不占 Row 宽度。 */
@Composable
internal fun BoxScope.ResizablePaneDivider(
    widthHolder: AdaptivePaneWidthHolder,
) {
    ResizablePaneDividerOverlay(
        widthHolder = widthHolder,
    )
}
