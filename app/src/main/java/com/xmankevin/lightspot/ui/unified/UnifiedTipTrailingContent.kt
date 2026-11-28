package com.xmankevin.lightspot.ui.unified
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.unified.observe.unifiedHitIf

/**
 * [UnifiedTip] 右侧控件渲染（箭头 / 转圈 / 独立操作 / 状态 + 关闭）与其占位宽度；
 * 由 [UnifiedTip] 单点消费，禁止各调用方自维护 Close/Arrow/Loading 分支样式。
 */

/** 独立可点 trailing（执行 / 关闭 / 展开）须叠在 Host TouchOverlay 之上，避免被 tip 主点击吞掉。 */
internal fun UnifiedTipTrailing.hasIndependentActions(): Boolean = when (this) {
    is UnifiedTipTrailing.IconAction,
    is UnifiedTipTrailing.StatusAndDismiss,
    -> true
    UnifiedTipTrailing.None,
    UnifiedTipTrailing.NavigateArrow,
    UnifiedTipTrailing.Loading,
    -> false
}

internal fun UnifiedTipTrailing.trailingReserveWidth(): Dp = when (this) {
    UnifiedTipTrailing.None -> 0.dp
    UnifiedTipTrailing.NavigateArrow -> 20.dp
    UnifiedTipTrailing.Loading -> 18.dp
    is UnifiedTipTrailing.IconAction -> 20.dp
    is UnifiedTipTrailing.StatusAndDismiss -> {
        val statusW = when (val s = status) {
            UnifiedTipTrailing.None -> 0.dp
            UnifiedTipTrailing.NavigateArrow,
            is UnifiedTipTrailing.IconAction,
            -> 20.dp
            UnifiedTipTrailing.Loading -> 18.dp
            is UnifiedTipTrailing.StatusAndDismiss -> 0.dp
        }
        val gap = if (statusW > 0.dp) 8.dp else 0.dp
        statusW + gap + 20.dp
    }
}

@Composable
internal fun UnifiedTipTrailingContent(
    trailing: UnifiedTipTrailing,
    contentColor: Color,
    accentTint: Color,
) {
    when (trailing) {
        UnifiedTipTrailing.None -> Unit
        UnifiedTipTrailing.NavigateArrow -> {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = contentColor,
            )
        }
        UnifiedTipTrailing.Loading -> {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = accentTint,
            )
        }
        is UnifiedTipTrailing.IconAction -> {
            Icon(
                imageVector = trailing.icon,
                contentDescription = trailing.contentDescription,
                modifier = Modifier
                    .size(20.dp)
                    .unifiedHitIf(trailing.cliId)
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = trailing.onClick,
                    ),
                tint = accentTint,
            )
        }
        is UnifiedTipTrailing.StatusAndDismiss -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (val status = trailing.status) {
                    UnifiedTipTrailing.None -> Unit
                    is UnifiedTipTrailing.StatusAndDismiss -> Unit // 禁止嵌套
                    else -> UnifiedTipTrailingContent(
                        trailing = status,
                        contentColor = contentColor,
                        accentTint = accentTint,
                    )
                }
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = trailing.dismissContentDescription,
                    modifier = Modifier
                        .size(20.dp)
                        .unifiedHitIf(trailing.dismissCliId)
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                            onClick = trailing.onDismiss,
                        ),
                    tint = contentColor,
                )
            }
        }
    }
}
