package com.xmankevin.lightspot.ui.unified

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.unified.chrome.FrostedBarBackgroundLayer
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedButtonEdgeLightingOverlay
import com.xmankevin.lightspot.ui.unified.chrome.frostedChromeBarColor
import com.xmankevin.lightspot.ui.unified.chrome.unifiedChromeFloatingShadow
import com.xmankevin.lightspot.ui.unified.glass.GlassSampleRole
import com.xmankevin.lightspot.ui.unified.glass.LiquidGlassSolutionCStyle
import com.xmankevin.lightspot.ui.unified.glass.resolveGlassSampleBackdrop
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIcon
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIconSize
import com.xmankevin.lightspot.util.display.DisplayTextKind

private val GlassCardInset = 8.dp
private val GlassCardCollapsedHeight = UnifiedCircleButtonHitSize + GlassCardInset * 2
private val GlassCardIconSize = UnifiedIconSize.Dp22
private val GlassCardIconSlot = GlassCardIconSize.points.dp + GlassCardInset

/** 标签为非交互色块，浅底黑字、深底白字时都让下方玻璃作为主色。 */
internal fun glassCardTagTint(foreground: Color): Color = foreground.copy(alpha = 0.12f)

/**
 * 浮在列表采样源之外。整张背板跟随摘要视口高度，开合共用一个采样消费者和一颗圆钮。
 * 内容超出可用高度时只滚动正文，保证短窗格也能读到末尾并收起。
 */
@Composable
internal fun UnifiedExpandableGlassCard(
    title: String,
    icon: ImageVector,
    preview: String,
    body: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    toggleDescription: String,
    cliId: String?,
    contentColor: Color,
    modifier: Modifier = Modifier,
    footer: @Composable () -> Unit,
) {
    BoxWithConstraints(
        modifier = modifier.fillMaxWidth()
            .unifiedChromeFloatingShadow(UnifiedCardShape)
            .unifiedAntiAliasedClip(UnifiedCardShape),
    ) {
        FrostedBarBackgroundLayer(
            barColor = frostedChromeBarColor(),
            modifier = Modifier.matchParentSize(),
            shape = UnifiedCardShape,
            backdrop = resolveGlassSampleBackdrop(GlassSampleRole.TopBarList),
            style = LiquidGlassSolutionCStyle.BottomBar,
        )
        UnifiedButtonEdgeLightingOverlay(shape = UnifiedCardShape)
        // 与正文洞察卡一样，标题标记使用主题主色，不参与背后页面的前景亮暗过渡。
        Box(
            Modifier.padding(GlassCardInset).height(UnifiedCircleButtonHitSize),
            contentAlignment = Alignment.CenterStart,
        ) {
            UnifiedIcon(image = icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, size = GlassCardIconSize)
        }
        // 为圆钮及内边距留出整行，再给下方阅读面留一个可起滑的区域。
        val available = (maxHeight - GlassCardCollapsedHeight).coerceAtLeast(0.dp)
        val bodyLimit = available - minOf(available / 2, UnifiedCircleButtonHitSize)
        val bounded = constraints.hasBoundedHeight
        UnifiedExpandableViewport(
            expanded = expanded,
            collapsedHeight = GlassCardCollapsedHeight,
            contentPadding = GlassCardInset,
            instantCollapse = false,
            preview = {
                GlassCardHeading(
                    text = preview,
                    preview = true,
                    contentColor = contentColor,
                    modifier = Modifier.padding(
                        start = GlassCardIconSlot, end = ExpandableContentMotion.expandButtonAvoidEndPadding,
                    ),
                )
            },
            body = {
                // 短窗格连标题一起滚，整列避开图标；普通高度只让正文和标签滚动。
                val short = bounded && bodyLimit < UnifiedCircleButtonHitSize * 2
                val scroll = rememberScrollState()
                val whole = if (short) {
                    Modifier.padding(start = GlassCardIconSlot).heightIn(max = bodyLimit).verticalScroll(scroll)
                } else Modifier
                Column(Modifier.fillMaxWidth().then(whole)) {
                    GlassCardHeading(
                        text = title,
                        preview = false,
                        contentColor = contentColor,
                        modifier = if (short) Modifier else Modifier.padding(start = GlassCardIconSlot),
                    )
                    val textScroll = if (bounded && !short) {
                        Modifier.heightIn(max = bodyLimit - UnifiedCircleButtonHitSize).verticalScroll(scroll)
                    } else Modifier
                    Column(
                        modifier = Modifier.fillMaxWidth().then(textScroll).padding(horizontal = GlassCardInset),
                        verticalArrangement = Arrangement.spacedBy(GlassCardInset),
                    ) {
                        if (body.isNotBlank()) {
                            SelectableCopyText(Modifier.fluxExpandStagger(0, expanded)) {
                                DisplayText(
                                    text = body,
                                    kind = DisplayTextKind.Body,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = contentColor,
                                )
                            }
                        }
                        Box(Modifier.fluxExpandStagger(1, expanded)) { footer() }
                    }
                }
            },
            action = {
                UnifiedCircleButton(
                    onClick = onToggle,
                    icon = Icons.Default.ExpandMore,
                    iconTint = contentColor,
                    iconRotationZ = if (expanded) 180f else 0f,
                    contentDescription = toggleDescription,
                    cliId = cliId,
                    modifier = Modifier.padding(ExpandableContentMotion.expandButtonInset),
                )
            },
        )
    }
}

@Composable
private fun GlassCardHeading(
    text: String,
    preview: Boolean,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxWidth().height(UnifiedCircleButtonHitSize),
        contentAlignment = Alignment.CenterStart,
    ) {
        DisplayText(
            text = text,
            kind = if (preview) DisplayTextKind.Body else DisplayTextKind.Title,
            style = if (preview) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleSmall,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
