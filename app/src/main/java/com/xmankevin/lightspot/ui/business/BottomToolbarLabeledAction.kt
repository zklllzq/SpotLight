package com.xmankevin.lightspot.ui.business

import androidx.compose.foundation.layout.Arrangement
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIcon
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIconSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.cli.cliHitIf
import com.xmankevin.lightspot.ui.unified.AdaptiveTabLabel
import com.xmankevin.lightspot.ui.unified.BottomCapsuleIslandHeight
import com.xmankevin.lightspot.ui.unified.BottomToolbarCapsuleContentHeight
import com.xmankevin.lightspot.ui.unified.BottomToolbarMaxTabWidth
import com.xmankevin.lightspot.ui.unified.BottomToolbarMinTabWidth
import com.xmankevin.lightspot.ui.unified.UnifiedBottomCapsuleBarHitZoneSlot
import com.xmankevin.lightspot.ui.unified.adaptiveTabSelectedColor
import com.xmankevin.lightspot.ui.unified.unifiedDestructiveActionColor
import com.xmankevin.lightspot.ui.unified.unifiedDestructiveActionDisabledColor
import com.xmankevin.lightspot.ui.unified.chrome.unifiedInteractiveChromeHitZonePreviewed
/** [UnifiedBottomCapsuleBar] 内图标 + 文案操作项（槽位/字号与 [BottomToolbarTabRow] 一致）。
 * 非破坏性操作（全选等）默认用选中 TAB 色 [adaptiveTabSelectedColor]，玻璃背板上才可读。
 */
@Composable
fun RowScope.BottomToolbarLabeledAction(
    hitZoneKey: Any,
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean = true,
    destructive: Boolean = false,
    iconTint: Color = adaptiveTabSelectedColor(),
    labelColor: Color = adaptiveTabSelectedColor(),
    cliId: String? = null,
) {
    val isPreviewed = unifiedInteractiveChromeHitZonePreviewed(hitZoneKey) && enabled
    val previewTint = adaptiveTabSelectedColor().copy(alpha = 0.58f)
    val resolvedIconTint = when {
        destructive && enabled -> unifiedDestructiveActionColor()
        destructive && !enabled -> unifiedDestructiveActionDisabledColor()
        isPreviewed -> previewTint
        else -> iconTint
    }
    val resolvedLabelColor = when {
        destructive && enabled -> unifiedDestructiveActionColor()
        destructive && !enabled -> unifiedDestructiveActionDisabledColor()
        isPreviewed -> previewTint
        else -> labelColor
    }
    // 面板 pointerInput 通吃手势，子项 clickable 无效；必须靠热区松手激活，且闭包保持最新
    val latestOnClick by rememberUpdatedState(onClick)
    UnifiedBottomCapsuleBarHitZoneSlot(
        hitZoneKey = hitZoneKey,
        onActivate = { latestOnClick() },
        enabled = enabled,
        modifier = Modifier
            .weight(1f)
            .widthIn(
                min = BottomToolbarMinTabWidth,
                max = BottomToolbarMaxTabWidth,
            )
            .height(BottomToolbarCapsuleContentHeight)
            .cliHitIf(cliId),
    ) {
        Column(
            modifier = Modifier.fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        ) {
            UnifiedIcon(
                image = icon,
                contentDescription = null,
                tint = resolvedIconTint,
                size = UnifiedIconSize.Dp24,
            )
            AdaptiveTabLabel(
                text = label,
                isSelected = !destructive && enabled,
                isPreviewed = isPreviewed && !destructive,
                color = resolvedLabelColor,
                lockWeightForAlignment = true,
            )
        }
    }
}

/** 隐藏染色行：无热区，供编辑胶囊岛采样。 */
@Composable
fun RowScope.BottomToolbarLabeledTintItem(
    label: String,
    icon: ImageVector,
) {
    Column(
        modifier = Modifier
            .weight(1f)
            .widthIn(
                min = BottomToolbarMinTabWidth,
                max = BottomToolbarMaxTabWidth,
            )
            .height(BottomCapsuleIslandHeight),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        UnifiedIcon(
            image = icon,
            contentDescription = null,
            tint = adaptiveTabSelectedColor(),
            size = UnifiedIconSize.Dp24,
        )
        AdaptiveTabLabel(
            text = label,
            isSelected = true,
            isPreviewed = false,
            color = adaptiveTabSelectedColor(),
            lockWeightForAlignment = true,
        )
    }
}
