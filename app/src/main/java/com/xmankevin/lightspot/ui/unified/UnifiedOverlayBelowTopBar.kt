package com.xmankevin.lightspot.ui.unified

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

import com.xmankevin.lightspot.ui.unified.chrome.LocalAdaptiveShellChromeState
/**
 * Dialog / Panel 根级 overlay 布局 dead intercept（mem-080）：
 * - 顶边 ≥ [AdaptiveShellChromeState.measuredTopBarHeight]
 * - 横屏 split：start ≥ 左 pane 分割线（window X）
 *
 * 用布局 clamp，禁止靠 blur 遮罩画过界。
 */
@Composable
fun Modifier.unifiedOverlayBelowTopBarDeadZone(): Modifier {
    val shell = LocalAdaptiveShellChromeState.current
    val topBarHeight = shell?.measuredTopBarHeight ?: 0.dp
    val leftPaneSplitPx = LocalLeftPaneSplitPx.current
    val splitRowOriginX = LocalSplitPaneRowOriginWindowX.current
    val density = LocalDensity.current
    val startInset = if (leftPaneSplitPx > 0) {
        with(density) {
            resolveSplitPaneDividerWindowX(leftPaneSplitPx, splitRowOriginX).toDp()
        }
    } else {
        0.dp
    }
    return padding(top = topBarHeight, start = startInset)
}
