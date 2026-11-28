package com.xmankevin.lightspot.ui.business

import androidx.compose.foundation.background
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIcon
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIconSize
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.SelectableCopyText
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.UnifiedTag
import com.xmankevin.lightspot.ui.unified.UnifiedTagSize
import com.xmankevin.lightspot.ui.unified.unifiedAntiAliasedClip
import com.xmankevin.lightspot.util.display.DisplayTextKind

private val AiInsightCardGradientRadius = 20.dp
private val AiInsightCardGradientWidth = 2.dp
private val InsightBulletGap = 8.dp
private val InsightBulletIndent = 10.dp

@Composable
private fun InsightBulletTextBlock(
    lines: List<String>,
    style: TextStyle,
    color: Color,
) {
    if (lines.isEmpty()) return
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(InsightBulletGap)
    ) {
        lines.filter { it.isNotBlank() }.forEach { line ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                DisplayText(
                    text = "\u2022",
                    kind = DisplayTextKind.Raw,
                    style = style,
                    color = color,
                    modifier = Modifier.width(InsightBulletIndent),
                )
                DisplayText(
                    text = line.trim(),
                    kind = DisplayTextKind.Body,
                    style = style,
                    color = color,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/**
 * 文章页 AI 速览：外层主题色渐变描边（与选中态播客卡片一致），内层 [UnifiedInsightCard] 内容区。
 * 首帧即使用最终描边宽度与透明度，避免进入页面时高度/透明度动画导致正文位移或「渐入」观感。
 */
@Composable
fun UnifiedAiInsightCard(
    title: String,
    titleIcon: ImageVector,
    modifier: Modifier = Modifier,
    body: String = "",
    groupPosition: UnifiedCardGroupPosition = UnifiedCardGroupPosition.Single,
    footer: (@Composable () -> Unit)? = null,
    /** 阅读时长、适读方式等短标签，与标题同行右对齐（可横向滚动） */
    metaTags: List<String> = emptyList(),
    /** 导读与要点：≥2 条时分点展示；仅 1 条时为正文无项目符号（优先于 [body] 整段）。若与相关性同时有内容，则与相关性合并为统一分点。 */
    bodyLines: List<String>? = null,
    /** 相关性/增量：≥2 条时分点；1 条时无项目符号（优先于 [relevanceLine]）。若与正文同时有内容，则与正文合并为统一分点。 */
    relevanceLines: List<String>? = null,
    /** 相关性/增量，单独一段（无 [relevanceLines] 时使用） */
    relevanceLine: String? = null,
) {
    val gradientBrush = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.secondary,
            MaterialTheme.colorScheme.tertiary
        ),
        start = Offset(0f, 0f),
        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
    )
    val shape = RoundedCornerShape(AiInsightCardGradientRadius)
    Box(modifier = modifier.fillMaxWidth().unifiedAntiAliasedClip(shape)) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(gradientBrush)
        )
        Box(modifier = Modifier.padding(AiInsightCardGradientWidth).fillMaxWidth()) {
            UnifiedInsightCard(
                title = title,
                titleIcon = titleIcon,
                body = body,
                groupPosition = groupPosition,
                footer = footer,
                usePlainTitleRow = true,
                metaTags = metaTags,
                bodyLines = bodyLines,
                relevanceLines = relevanceLines,
                relevanceLine = relevanceLine,
            )
        }
    }
}

@Composable
fun UnifiedInsightCard(
    title: String,
    modifier: Modifier = Modifier,
    body: String = "",
    groupPosition: UnifiedCardGroupPosition = UnifiedCardGroupPosition.Single,
    footer: (@Composable () -> Unit)? = null,
    titleIcon: ImageVector? = null,
    usePlainTitleRow: Boolean = false,
    metaTags: List<String> = emptyList(),
    bodyLines: List<String>? = null,
    relevanceLines: List<String>? = null,
    relevanceLine: String? = null,
) {
    UnifiedCard(
        onClick = {},
        modifier = modifier.fillMaxWidth(),
        groupPosition = groupPosition
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val titleStyle = MaterialTheme.typography.titleSmall
            val titleColor = MaterialTheme.colorScheme.onSurface
            @Composable
            fun MetaTagsTrailing() {
                if (metaTags.isEmpty()) return
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    metaTags.filter { it.isNotBlank() }.take(8).forEach { tag ->
                        UnifiedTag(
                            text = tag.take(32),
                            size = UnifiedTagSize.Normal,
                            displayOnly = true,
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }
            if (titleIcon != null && usePlainTitleRow) {
                DisableSelection {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        UnifiedIcon(
                            image = titleIcon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            size = UnifiedIconSize.Dp22,
                        )
                        DisplayText(
                            text = title,
                            kind = DisplayTextKind.Title,
                            style = titleStyle,
                            color = titleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    MetaTagsTrailing()
                }
                }
            } else {
                DisableSelection {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    DisplayText(
                        text = title,
                        kind = DisplayTextKind.Title,
                        style = titleStyle,
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    MetaTagsTrailing()
                }
                }
            }
            val mainLinesFromParam = bodyLines?.filter { it.isNotBlank() }.orEmpty()
            val mainLines = if (mainLinesFromParam.isNotEmpty()) {
                mainLinesFromParam
            } else {
                body.trim().lines().map { it.trim() }.filter { it.isNotBlank() }
            }
            val relFromParam = relevanceLines?.filter { it.isNotBlank() }.orEmpty()
            val relLines = if (relFromParam.isNotEmpty()) {
                relFromParam
            } else {
                relevanceLine?.trim().orEmpty().lines().map { it.trim() }.filter { it.isNotBlank() }
            }
            val bodyStyle = MaterialTheme.typography.bodyMedium
            val bodyColor = MaterialTheme.colorScheme.onSurfaceVariant
            val hasMain = mainLines.isNotEmpty()
            val hasRel = relLines.isNotEmpty()
            if (hasMain || hasRel) {
                SelectableCopyText {
                    when {
                        hasMain && hasRel -> {
                            val combined = mainLines + relLines
                            InsightBulletTextBlock(
                                lines = combined,
                                style = bodyStyle,
                                color = bodyColor
                            )
                        }
                        hasMain -> when {
                            mainLines.size > 1 -> InsightBulletTextBlock(
                                lines = mainLines,
                                style = bodyStyle,
                                color = bodyColor
                            )
                            else -> DisplayText(
                                text = mainLines[0].trim(),
                                kind = DisplayTextKind.Body,
                                style = bodyStyle,
                                color = bodyColor
                            )
                        }
                        else -> when {
                            relLines.size > 1 -> InsightBulletTextBlock(
                                lines = relLines,
                                style = bodyStyle,
                                color = bodyColor
                            )
                            else -> DisplayText(
                                text = relLines[0].trim(),
                                kind = DisplayTextKind.Body,
                                style = bodyStyle,
                                color = bodyColor
                            )
                        }
                    }
                }
            }
            footer?.let { DisableSelection { it() } }
        }
    }
}

@Composable
fun UnifiedTimelineCard(title: String, timeline: List<String>, modifier: Modifier = Modifier) {
    UnifiedInsightCard(
        title = title,
        body = timeline.take(3).joinToString("\n"),
        modifier = modifier
    )
}

@Composable
fun UnifiedCompareCard(
    title: String,
    consensus: List<String>,
    disagreements: List<String>,
    unknowns: List<String>,
    modifier: Modifier = Modifier
) {
    val text = buildString {
        append("共识：")
        append(consensus.joinToString("；").ifBlank { "暂无" })
        append("\n分歧：")
        append(disagreements.joinToString("；").ifBlank { "暂无" })
        append("\n未决：")
        append(unknowns.joinToString("；").ifBlank { "暂无" })
    }
    UnifiedInsightCard(title = title, body = text, modifier = modifier)
}
