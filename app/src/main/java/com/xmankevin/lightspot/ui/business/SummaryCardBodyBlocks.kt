package com.xmankevin.lightspot.ui.business

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.ExpandableContentMotion
import com.xmankevin.lightspot.ui.unified.fluxExpandStagger
import com.xmankevin.lightspot.ui.unified.LocalHomeFeedSkipInitialListAnimations
import com.xmankevin.lightspot.ui.unified.UnifiedCircleButton
import com.xmankevin.lightspot.ui.unified.chrome.rememberGradientCardButtonChrome
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.util.summary.sanitizeSummaryMarkdown
import com.xmankevin.lightspot.util.summary.stripLeadingOrdinal

/** 收起态下约 3 行可显示字符数；超过则视为可展开（避免少行但长段无展开按钮） */
private const val SummaryExpandableCharThreshold = 120

/**
 * 摘要内容区：单一高度动画源 + 内容淡变。高度由测量后的 [expandedHeightPx] 与 [collapsedPx] 经 [animateIntAsState] 驱动，避免与 LazyColumn 外层尺寸动画叠加导致形变丢失与二次位移。
 */
@Composable
internal fun SummaryContentArea(
    summaryText: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onClearFocusAndKeyboard: () -> Unit,
    /** 与回到顶部等外部收起一致：收起时高度瞬时对齐，避免与列表回顶动画叠加出现「展开→收起」观感 */
    instantHeightCollapseWhenCollapsed: Boolean = false,
) {
    val sanitized = remember(summaryText) { sanitizeSummaryMarkdown(summaryText).trim() }
    val points = remember(sanitized) {
        sanitized.lines().map { it.trim() }.filter { it.isNotEmpty() }
    }
    val canExpand = points.size > 3 || sanitized.length > SummaryExpandableCharThreshold
    val density = LocalDensity.current
    val skipHomeInitialMotion = LocalHomeFeedSkipInitialListAnimations.current
    val collapsedPx = with(density) { SummaryContentCollapsedHeight.roundToPx() }
    var expandedHeightPx by remember { mutableIntStateOf(collapsedPx) }
    val heightAnimationSpec: AnimationSpec<Int> = when {
        skipHomeInitialMotion -> tween(durationMillis = 0)
        !expanded && instantHeightCollapseWhenCollapsed -> tween(durationMillis = 0)
        else -> ExpandableContentMotion.heightSpec
    }
    val animatedHeightPx by animateIntAsState(
        targetValue = if (expanded) expandedHeightPx else collapsedPx,
        animationSpec = heightAnimationSpec,
        label = "summaryHeight"
    )
    val expandButtonAlpha by animateFloatAsState(
        targetValue = if (!expanded && canExpand) 1f else 0f,
        animationSpec = if (skipHomeInitialMotion) {
            tween(durationMillis = 0)
        } else {
            tween(ExpandableContentMotion.expandButtonFadeDurationMillis, easing = ExpandableContentMotion.expandEasing)
        },
        label = "expandButtonAlpha"
    )
    SubcomposeLayout(modifier = Modifier.fillMaxWidth().graphicsLayer { clip = false }) { constraints ->
        val expandedPlaceable = subcompose("expanded") {
            SummaryContentCardBox(
                points = points,
                isExpanded = true,
                canExpand = canExpand,
                onExpandedChange = onExpandedChange,
                onClearFocusAndKeyboard = onClearFocusAndKeyboard,
                expandButtonAlpha = 1f
            )
        }.first().measure(constraints.copy(maxHeight = Int.MAX_VALUE))
        if (expandedPlaceable.height != expandedHeightPx) {
            expandedHeightPx = expandedPlaceable.height
        }
        val mainPlaceable = subcompose("main") {
            SummaryContentCardBox(
                points = points,
                isExpanded = expanded,
                canExpand = canExpand,
                onExpandedChange = onExpandedChange,
                onClearFocusAndKeyboard = onClearFocusAndKeyboard,
                expandButtonAlpha = expandButtonAlpha
            )
        }.first().measure(constraints.copy(maxHeight = Int.MAX_VALUE))
        layout(constraints.maxWidth, animatedHeightPx) {
            mainPlaceable.place(0, 0)
        }
    }
}

/**
 * 摘要卡片内容盒：仅负责视觉（圆角/背景/边框/内边距）与正文+按钮，不参与高度动画；高度由外层 [SubcomposeLayout] 与 [animateIntAsState] 控制。
 */
@Composable
private fun SummaryContentCardBox(
    points: List<String>,
    isExpanded: Boolean,
    canExpand: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onClearFocusAndKeyboard: () -> Unit,
    expandButtonAlpha: Float
) {
    val gradientBtn = rememberGradientCardButtonChrome()
    val displayPoints = if (isExpanded) points else points.take(3)
    val showMoreHintInner = !isExpanded && canExpand
    val buttonAvoidPadding = ExpandableContentMotion.summaryTextExpandButtonAvoidEndPadding
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.15f))
            .border(
                if (isExpanded) ExpandableContentMotion.expandedBorderWidth else 1.dp,
                Color.White.copy(alpha = if (isExpanded) ExpandableContentMotion.expandedBorderAlpha else 0.3f),
                RoundedCornerShape(16.dp),
            )
            .padding(8.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (!isExpanded) Modifier.clip(RoundedCornerShape(12.dp)) else Modifier),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                displayPoints.forEachIndexed { index, line ->
                    val stripped = stripLeadingOrdinal(line)
                    val isTopicIntroLine = stripped.startsWith("以下摘要以") && stripped.contains("为主题")
                    val isSummaryLine = stripped.startsWith("总结：") || stripped.startsWith("未来展望：")

                    if (isTopicIntroLine && index > 0) Spacer(Modifier.height(8.dp))
                    if (isSummaryLine && index > 0) Spacer(Modifier.height(8.dp))

                    val isCategoryTag = stripped.startsWith("【")
                    val display = when {
                        isTopicIntroLine || isSummaryLine || isCategoryTag -> stripped
                        stripped.startsWith("•") || stripped.startsWith("-") || stripped.startsWith("·") -> stripped
                        else -> "• $stripped"
                    }

                    val needAvoid = !isExpanded && showMoreHintInner && index >= displayPoints.size - 2
                    DisplayText(
                        text = display,
                        kind = DisplayTextKind.Body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.95f),
                        maxLines = if (isExpanded) Int.MAX_VALUE else 1,
                        overflow = if (isExpanded) TextOverflow.Visible else TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fluxExpandStagger(index, isExpanded)
                            .then(if (needAvoid) Modifier.padding(end = buttonAvoidPadding) else Modifier),
                    )

                    if (isTopicIntroLine && index < displayPoints.size - 1) Spacer(Modifier.height(8.dp))
                }
                if (showMoreHintInner) {
                    Text(
                        "⋯",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.95f),
                        modifier = Modifier.padding(end = buttonAvoidPadding)
                    )
                }
            }
            if (isExpanded) {
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = ExpandableContentMotion.expandButtonInset, bottom = ExpandableContentMotion.expandButtonInset),
                    horizontalArrangement = Arrangement.End
                ) {
                    UnifiedCircleButton(
                        onClick = { onClearFocusAndKeyboard(); onExpandedChange(false) },
                        icon = Icons.Default.ExpandMore,
                        contentDescription = "收起",
                        containerColor = gradientBtn.containerColor,
                        borderColor = gradientBtn.borderColor,
                        iconTint = gradientBtn.iconTint,
                        iconRotationZ = 180f,
                        useShadow = gradientBtn.useShadow,
                        cliId = "home.summary.expand",
                    )
                }
            }
        }
        if (!isExpanded) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = ExpandableContentMotion.expandButtonInset, end = ExpandableContentMotion.expandButtonInset)
                        .graphicsLayer { alpha = expandButtonAlpha }
                ) {
                    UnifiedCircleButton(
                        onClick = { onClearFocusAndKeyboard(); onExpandedChange(true) },
                        icon = Icons.Default.ExpandMore,
                        contentDescription = "展开",
                        containerColor = gradientBtn.containerColor,
                        borderColor = gradientBtn.borderColor,
                        iconTint = gradientBtn.iconTint,
                        useShadow = gradientBtn.useShadow,
                        cliId = "home.summary.expand",
                    )
                }
            }
        }
    }
}
