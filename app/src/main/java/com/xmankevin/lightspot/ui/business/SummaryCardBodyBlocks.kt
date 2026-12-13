package com.xmankevin.lightspot.ui.business

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.ExpandableContentMotion
import com.xmankevin.lightspot.ui.unified.fluxExpandStagger
import com.xmankevin.lightspot.ui.unified.UnifiedExpandableViewport
import com.xmankevin.lightspot.ui.unified.UnifiedCircleButton
import com.xmankevin.lightspot.ui.unified.chrome.rememberGradientCardButtonChrome
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.util.summary.sanitizeSummaryMarkdown
import com.xmankevin.lightspot.util.summary.stripLeadingOrdinal

/** 收起态下约 3 行可显示字符数；超过则视为可展开（避免少行但长段无展开按钮） */
private const val SummaryExpandableCharThreshold = 120

/** 三类摘要共用的正文区。卡片与下方分页、列表直接跟随正文视口的实测高度。 */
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
    SummaryContentCardBox(
        points = points,
        isExpanded = expanded,
        canExpand = canExpand,
        onExpandedChange = onExpandedChange,
        onClearFocusAndKeyboard = onClearFocusAndKeyboard,
        instantCollapse = instantHeightCollapseWhenCollapsed,
    )
}

/** 圆角、底色、描边都挂在视口本身，不能挂在固有高度的全文或预览上。 */
@Composable
private fun SummaryContentCardBox(
    points: List<String>,
    isExpanded: Boolean,
    canExpand: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onClearFocusAndKeyboard: () -> Unit,
    instantCollapse: Boolean,
) {
    val gradientBtn = rememberGradientCardButtonChrome()
    val shape = RoundedCornerShape(ExpandableContentMotion.viewportCornerRadius)
    UnifiedExpandableViewport(
        expanded = isExpanded,
        collapsedHeight = SummaryContentCollapsedHeight,
        contentPadding = ExpandableContentMotion.viewportContentPadding,
        instantCollapse = instantCollapse,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = ExpandableContentMotion.viewportFillAlpha))
            .border(
                if (isExpanded) ExpandableContentMotion.expandedBorderWidth else ExpandableContentMotion.collapsedBorderWidth,
                Color.White.copy(
                    alpha = if (isExpanded) ExpandableContentMotion.expandedBorderAlpha else ExpandableContentMotion.collapsedBorderAlpha,
                ),
                shape,
            ),
        preview = {
            SummaryLines(points, preview = true, canExpand = canExpand, stagger = false)
        },
        body = {
            Column {
                SummaryLines(points, preview = false, canExpand = canExpand, stagger = isExpanded)
                Spacer(Modifier.height(ExpandableContentMotion.summaryBodyEndSpacing))
            }
        },
        action = {
            if (canExpand || isExpanded) {
                UnifiedCircleButton(
                    modifier = if (isExpanded) {
                        Modifier.padding(end = ExpandableContentMotion.expandButtonInset, bottom = ExpandableContentMotion.expandButtonInset)
                    } else {
                        Modifier.padding(top = ExpandableContentMotion.expandButtonInset, end = ExpandableContentMotion.expandButtonInset)
                    },
                    onClick = { onClearFocusAndKeyboard(); onExpandedChange(!isExpanded) },
                    icon = Icons.Default.ExpandMore,
                    contentDescription = if (isExpanded) "收起" else "展开",
                    containerColor = gradientBtn.containerColor,
                    borderColor = gradientBtn.borderColor,
                    iconTint = gradientBtn.iconTint,
                    iconRotationZ = if (isExpanded) 180f else 0f,
                    useShadow = gradientBtn.useShadow,
                    cliId = "home.summary.expand",
                )
            }
        },
    )
}

@Composable
private fun SummaryLines(points: List<String>, preview: Boolean, canExpand: Boolean, stagger: Boolean) {
    val displayPoints = if (preview) points.take(3) else points
    val buttonAvoidPadding = ExpandableContentMotion.summaryTextExpandButtonAvoidEndPadding
    Column(
        modifier = Modifier.fillMaxWidth().then(if (preview) Modifier.clip(RoundedCornerShape(ExpandableContentMotion.previewCornerRadius)) else Modifier),
        verticalArrangement = Arrangement.spacedBy(ExpandableContentMotion.summaryLineSpacing),
    ) {
        displayPoints.forEachIndexed { index, line ->
            val stripped = stripLeadingOrdinal(line)
            val isTopicIntroLine = stripped.startsWith("以下摘要以") && stripped.contains("为主题")
            val isSummaryLine = stripped.startsWith("总结：") || stripped.startsWith("未来展望：")
            if (!preview && (isTopicIntroLine || isSummaryLine) && index > 0) Spacer(Modifier.height(ExpandableContentMotion.summaryGroupGap))
            val display = when {
                isTopicIntroLine || isSummaryLine || stripped.startsWith("【") -> stripped
                stripped.startsWith("•") || stripped.startsWith("-") || stripped.startsWith("·") -> stripped
                else -> "• $stripped"
            }
            val needAvoid = preview && canExpand && index >= displayPoints.size - 2
            val more = preview && canExpand && index == displayPoints.lastIndex
            DisplayText(
                text = if (more) "$display ⋯" else display,
                kind = DisplayTextKind.Body,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = ExpandableContentMotion.summaryTextAlpha),
                maxLines = if (preview) 1 else Int.MAX_VALUE,
                overflow = if (preview) TextOverflow.Ellipsis else TextOverflow.Visible,
                modifier = Modifier
                    .then(if (preview) Modifier else Modifier.fluxExpandStagger(index, stagger))
                    .then(if (needAvoid) Modifier.padding(end = buttonAvoidPadding) else Modifier),
            )
            if (!preview && isTopicIntroLine && index < displayPoints.lastIndex) Spacer(Modifier.height(ExpandableContentMotion.summaryGroupGap))
        }
    }
}
