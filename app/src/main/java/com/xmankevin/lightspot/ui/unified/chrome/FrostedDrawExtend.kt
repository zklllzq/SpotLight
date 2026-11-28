package com.xmankevin.lightspot.ui.unified.chrome
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 横屏父子级 / 贴 NavigationRail：采样层水平 bleed 量。
 * 取方案 B [FrostedChromeBlurRadius]（≥ 方案 C TopBar blur），保证贴侧栏与分割线时
 * blur 核仍落在不透明像素上，避免边缘「渐隐」。
 */
internal val FrostedPaneEdgeBlurBleed: Dp = FrostedChromeBlurRadius

/**
 * frosted 绘制向左扩 [extra]（仅 placeable 层，**不改**父级 layout 宽）。
 * 解决 `offset(-rail) + fillMaxWidth()` 导致顶栏底板右侧缺 rail 宽的问题。
 */
internal fun Modifier.frostedDrawExtendStart(extra: Dp): Modifier {
    if (extra <= 0.dp) return this
    return this.layout { measurable, constraints ->
        val extraPx = extra.roundToPx().coerceAtLeast(0)
        val placeable = measurable.measure(
            constraints.copy(
                minWidth = (constraints.minWidth + extraPx).coerceAtLeast(0),
                maxWidth = if (constraints.hasBoundedWidth) {
                    (constraints.maxWidth + extraPx).coerceAtLeast(0)
                } else {
                    constraints.maxWidth
                },
            ),
        )
        layout(
            placeable.width.coerceAtMost(constraints.maxWidth).coerceAtLeast(0),
            placeable.height.coerceAtMost(constraints.maxHeight).coerceAtLeast(0),
        ) {
            placeable.place(-extraPx, 0)
        }
    }
}

/**
 * frosted 绘制向右扩 [extra]（仅 placeable，**不改**父级 layout 宽）。
 * 与 [frostedDrawExtendStart] 对称；顶栏玻璃贴分割线侧用。
 */
internal fun Modifier.frostedDrawExtendEnd(extra: Dp): Modifier {
    if (extra <= 0.dp) return this
    return this.layout { measurable, constraints ->
        val extraPx = extra.roundToPx().coerceAtLeast(0)
        val placeable = measurable.measure(
            constraints.copy(
                minWidth = (constraints.minWidth + extraPx).coerceAtLeast(0),
                maxWidth = if (constraints.hasBoundedWidth) {
                    (constraints.maxWidth + extraPx).coerceAtLeast(0)
                } else {
                    constraints.maxWidth
                },
            ),
        )
        layout(
            placeable.width.coerceAtMost(constraints.maxWidth).coerceAtLeast(0),
            placeable.height.coerceAtMost(constraints.maxHeight).coerceAtLeast(0),
        ) {
            placeable.place(0, 0)
        }
    }
}

/**
 * 采样层左右扩 [start]/[end]（仅 placeable，**不改**父级 layout 宽）。
 * 用于横屏贴侧栏 / 分割线：layerBackdrop 边缘有不透明 bleed，
 * blur 核不再 Clamp 到透明。子内容须再 [padding] 等量水平内边距抵消，避免布局被拉开。
 */
internal fun Modifier.frostedDrawExtendHorizontal(
    start: Dp,
    end: Dp = start,
): Modifier {
    if (start <= 0.dp && end <= 0.dp) return this
    return this.layout { measurable, constraints ->
        val startPx = start.roundToPx().coerceAtLeast(0)
        val endPx = end.roundToPx().coerceAtLeast(0)
        val placeable = measurable.measure(
            constraints.copy(
                minWidth = (constraints.minWidth + startPx + endPx).coerceAtLeast(0),
                maxWidth = if (constraints.hasBoundedWidth) {
                    (constraints.maxWidth + startPx + endPx).coerceAtLeast(0)
                } else {
                    constraints.maxWidth
                },
            ),
        )
        layout(
            placeable.width.coerceAtMost(constraints.maxWidth).coerceAtLeast(0),
            placeable.height.coerceAtMost(constraints.maxHeight).coerceAtLeast(0),
        ) {
            placeable.place(-startPx, 0)
        }
    }
}

/**
 * frosted / 液态玻璃绘制向上扩 [extra]（仅 placeable，**不改**父级 layout 高）。
 * 方案 C 顶栏贴屏幕顶边时，Backdrop blur 的 Clamp 核落在节点上缘 → 状态栏整条「丢 blur」。
 * 调用方须传 **statusBars 高度 + blurRadius**（见 [UnifiedTopBar]）：仅扩 blurRadius
 * 时伪影仍落在状态栏可见区；加上 statusBars 后伪影才到屏外。
 */
internal fun Modifier.frostedDrawExtendTop(extra: Dp): Modifier {
    if (extra <= 0.dp) return this
    return this.layout { measurable, constraints ->
        val extraPx = extra.roundToPx().coerceAtLeast(0)
        val placeable = measurable.measure(
            constraints.copy(
                minHeight = (constraints.minHeight + extraPx).coerceAtLeast(0),
                maxHeight = if (constraints.hasBoundedHeight) {
                    (constraints.maxHeight + extraPx).coerceAtLeast(0)
                } else {
                    constraints.maxHeight
                },
            ),
        )
        layout(placeable.width.coerceAtMost(constraints.maxWidth), constraints.maxHeight) {
            placeable.place(0, -extraPx)
        }
    }
}

/**
 * frosted / 液态玻璃绘制向下扩 [extra]（仅 placeable，**不改**父级 layout 高）。
 * 顶栏已取消下扩羽化；其它 chrome 若需下扩仍可用本 modifier。
 */
internal fun Modifier.frostedDrawExtendBottom(extra: Dp): Modifier {
    if (extra <= 0.dp) return this
    return this.layout { measurable, constraints ->
        val extraPx = extra.roundToPx().coerceAtLeast(0)
        val placeable = measurable.measure(
            constraints.copy(
                minHeight = (constraints.minHeight + extraPx).coerceAtLeast(0),
                maxHeight = if (constraints.hasBoundedHeight) {
                    (constraints.maxHeight + extraPx).coerceAtLeast(0)
                } else {
                    constraints.maxHeight
                },
            ),
        )
        layout(placeable.width.coerceAtMost(constraints.maxWidth), constraints.maxHeight) {
            // 上沿对齐 layout；多出的高度垂到栏底之下
            placeable.place(0, 0)
        }
    }
}

/**
 * 统一顶栏玻璃 / hazeSource：上扩 [top] + 下扩 [bottom]，**上报含扩展的高度**，
 * 再 [offset] 上移 [top]，使全局 bounds 覆盖状态栏上方。
 *
 * 与 [frostedDrawExtendTop] 不同：后者上报原高且仅绘制上移。
 * 父级须 `clip = false`。
 */
internal fun Modifier.frostedDrawExtendVerticalReported(top: Dp, bottom: Dp): Modifier {
    if (top <= 0.dp && bottom <= 0.dp) return this
    return this
        .layout { measurable, constraints ->
            val topPx = top.roundToPx().coerceAtLeast(0)
            val bottomPx = bottom.roundToPx().coerceAtLeast(0)
            val extraPx = topPx + bottomPx
            val placeable = measurable.measure(
                constraints.copy(
                    minHeight = (constraints.minHeight + extraPx).coerceAtLeast(0),
                    maxHeight = if (constraints.hasBoundedHeight) {
                        (constraints.maxHeight + extraPx).coerceAtLeast(0)
                    } else {
                        constraints.maxHeight
                    },
                ),
            )
            layout(
                placeable.width.coerceAtMost(constraints.maxWidth),
                placeable.height,
            ) {
                placeable.place(0, 0)
            }
        }
        .offset(y = -top)
}
