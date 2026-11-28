package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp

/**
 * 输入框获焦时右侧「添加」按钮 morph 布局：搜索栏与摘要关键词栏共用。
 * - 输入区宽度随 [layoutProgress] 收缩
 * - 按钮 slot 宽度过渡 + alpha / translationX 滑入滑出（[BackToTopVisibilityDurationMs]）
 */
@Immutable
data class FocusAddButtonMorphLayout(
    val layoutProgress: Float,
    val slotWidth: Dp,
    val leadingGap: Dp,
    val reservedWidth: Dp,
    val buttonAlpha: Float,
    val buttonOffsetXPx: Float,
)

@Composable
fun rememberFocusAddButtonMorphLayout(
    addVisible: Boolean,
    actionSize: Dp = TopBarHomeSearchRowHeight,
    actionGap: Dp = TopBarFilterChipSpacing,
    label: String = "focusAddMorph",
): FocusAddButtonMorphLayout {
    val density = LocalDensity.current
    val morphTransition = updateTransition(addVisible, label = label)
    val layoutProgress by morphTransition.animateFloat(
        transitionSpec = {
            tween(durationMillis = BackToTopVisibilityDurationMs, easing = FastOutSlowInEasing)
        },
        label = "${label}LayoutProgress",
    ) { visible -> if (visible) 1f else 0f }
    val slotWidth = actionSize * layoutProgress
    val leadingGap = actionGap * layoutProgress
    val reservedWidth = (actionSize + actionGap) * layoutProgress
    val buttonOffsetXPx = with(density) { actionSize.toPx() * (1f - layoutProgress) }
    return FocusAddButtonMorphLayout(
        layoutProgress = layoutProgress,
        slotWidth = slotWidth,
        leadingGap = leadingGap,
        reservedWidth = reservedWidth,
        buttonAlpha = layoutProgress,
        buttonOffsetXPx = buttonOffsetXPx,
    )
}
