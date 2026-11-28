package com.xmankevin.lightspot.ui.unified

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.xmankevin.lightspot.core.motion.FluxFrameMotionPolicy
import com.xmankevin.lightspot.ui.theme.LocalCardPanelBackground

/** 横屏设置父栏选中色。0 是卡片底色，1 是选中色。 */
internal fun settingsEntryContainerColor(base: Color, selectedTint: Color, amount: Float): Color =
    lerp(base, selectedTint, amount.coerceIn(0f, 1f))

/**
 * 横屏设置父栏一项的底色：选中与取消跟子页收回同一段时长渐变。
 * 完全没选中时返回 null，卡片用默认底色和默认入口色。
 */
@Composable
fun animatedSettingsEntryContainerColor(selected: Boolean): Color? {
    val amount by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(FluxFrameMotionPolicy.GROW_CLOSE_MS, easing = FastOutSlowInEasing),
        label = "settingsEntrySelected",
    )
    if (amount <= 0.001f) return null
    val tint = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
    return settingsEntryContainerColor(LocalCardPanelBackground.current, tint, amount)
}
