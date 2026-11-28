package com.xmankevin.lightspot.ui.unified

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassSolutionCStyle
import com.xmankevin.lightspot.ui.unified.glass.LocalInsidePageHazeSource
import com.xmankevin.lightspot.ui.unified.glass.LocalOnGradientCard
import com.xmankevin.lightspot.ui.unified.glass.LocalOnUnifiedCard
import com.xmankevin.lightspot.ui.unified.glass.LocalOverlayChromeHost
import com.xmankevin.lightspot.ui.unified.glass.LocalSkipNestedGlassSampling
import com.xmankevin.lightspot.ui.unified.glass.UnifiedChromeGlassBackground
import com.xmankevin.lightspot.ui.unified.icon.LivePhotoBadgeIcon
private val BadgeSpacing = 8.dp
private val BadgeShape = RoundedCornerShape(6.dp)

@Composable
fun MediaCapabilityBadgeRow(
    flags: MediaCapabilityBadgeFlags,
    modifier: Modifier = Modifier,
) {
    if (!flags.showHdr && !flags.showLive) return
    // 卡片/面板 SkipNested 只禁嵌套 LayerBackdrop，不得挡住 HDR 挖洞槽。
    // 角标统一清掉 SkipNested / OnUnifiedCard，与实况宿主同源，禁止各页各自包一层。
    CompositionLocalProvider(
        LocalSkipNestedGlassSampling provides false,
        LocalOnUnifiedCard provides false,
        LocalOnGradientCard provides false,
    ) {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(BadgeSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (flags.showHdr) {
                CapabilityBadgeChip(text = "HDR")
            }
            if (flags.showLive) {
                CapabilityBadgeChip(
                    text = "LIVE",
                    leading = {
                        LivePhotoBadgeIcon(
                            size = 11.dp,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    },
                )
            }
        }
    }
}

/**
 * 尺寸与原先一致（labelSmall + 6×2dp + 6dp 圆角）。
 * 背板走统一标签同款 CompactChrome 液态玻璃，禁止实色半透明方块。
 */
@Composable
private fun CapabilityBadgeChip(
    text: String,
    leading: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val overlayHost = LocalOverlayChromeHost.current
    Box {
        UnifiedChromeGlassBackground(
            modifier = Modifier.matchParentSize(),
            shape = BadgeShape,
            barColor = scheme.surface,
            borderColor = scheme.outlineVariant.copy(alpha = 0.7f),
            scrimAlpha = unifiedTagFrostedScrimAlpha(selected = false),
            useBackdropHazeChain = !LocalInsidePageHazeSource.current,
            style = if (overlayHost) {
                LiquidGlassSolutionCStyle.PanelTag
            } else {
                LiquidGlassSolutionCStyle.CompactChrome
            },
        )
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            leading?.invoke()
            DisplayText(
                text = text,
                kind = DisplayTextKind.Tag,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurface,
            )
        }
    }
}
