package com.xmankevin.lightspot.ui.unified

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIcon
import com.xmankevin.lightspot.ui.unified.icon.UnifiedIconSize
import com.xmankevin.lightspot.util.display.DisplayTextKind

data class UnifiedInsightRelationCluster(
    val topic: String,
    val tags: List<String>,
)

data class UnifiedInsightRelationEdge(
    val from: String,
    val to: String,
)

/**
 * 关注和排斥倾向：主题当枢纽，标签按行挂在主题下。
 * 主题到标签走左侧折线；同一行里有关系的标签用箭头相连。
 * 排斥主题单独成组，不连线。不感兴趣样例不进这张卡。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UnifiedInsightDisclosureCard(
    clusters: List<UnifiedInsightRelationCluster>,
    orphanTags: List<String>,
    topicTagEdges: List<UnifiedInsightRelationEdge>,
    tagEdges: List<UnifiedInsightRelationEdge>,
    niThemes: List<String>,
    modifier: Modifier = Modifier,
) {
    if (clusters.isEmpty() && orphanTags.isEmpty() && niThemes.isEmpty()) return
    val topicColor = UnifiedInsightWarmAccent
    val tagColor = UnifiedAuroraBlobTeal
    val avoidColor = UnifiedInsightBlindAccent
    val linked = clusters.filter { it.tags.isNotEmpty() }
    val bare = clusters.filter { it.tags.isEmpty() }
    UnifiedCard(
        onClick = {},
        modifier = modifier.fillMaxWidth(),
        groupPosition = UnifiedCardGroupPosition.Single,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            linked.forEach { cluster ->
                InsightRelationClusterTree(
                    cluster = cluster,
                    topicTagEdges = topicTagEdges.filter { it.from == cluster.topic },
                    tagEdges = tagEdges,
                    topicColor = topicColor,
                    tagColor = tagColor,
                )
            }
            if (bare.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    bare.forEach { cluster ->
                        InsightRelationNode(
                            text = cluster.topic,
                            icon = insightTopicIcon(cluster.topic),
                            accent = topicColor,
                            emphasized = true,
                        )
                    }
                }
            }
            if (orphanTags.isNotEmpty()) {
                InsightRelationTagWrap(tags = orphanTags, tagColor = tagColor)
            }
            if (niThemes.isNotEmpty()) {
                InsightRelationAvoidBlock(niThemes = niThemes, avoidColor = avoidColor)
            }
            InsightRelationLegend(
                showTopics = clusters.isNotEmpty(),
                showTags = linked.isNotEmpty() || orphanTags.isNotEmpty(),
                showAvoids = niThemes.isNotEmpty(),
            )
        }
    }
}

@Composable
private fun InsightRelationClusterTree(
    cluster: UnifiedInsightRelationCluster,
    topicTagEdges: List<UnifiedInsightRelationEdge>,
    tagEdges: List<UnifiedInsightRelationEdge>,
    topicColor: Color,
    tagColor: Color,
) {
    val rows = remember(cluster, topicTagEdges, tagEdges) {
        insightRelationClusterRows(topicTagEdges.map { it.to }.ifEmpty { cluster.tags }, tagEdges)
    }
    val rowMids = remember(rows) { mutableStateMapOf<Int, Float>() }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        InsightRelationNode(
            text = cluster.topic,
            icon = insightTopicIcon(cluster.topic),
            accent = topicColor,
            emphasized = true,
        )
        Box(modifier = Modifier.fillMaxWidth()) {
            Canvas(modifier = Modifier.matchParentSize()) {
                if (rows.isEmpty()) return@Canvas
                val x = 6.dp.toPx()
                val lastMid = rowMids[rows.lastIndex] ?: return@Canvas
                drawLine(
                    color = topicColor.copy(alpha = 0.7f),
                    start = Offset(x, 0f),
                    end = Offset(x, lastMid),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                rows.indices.forEach { index ->
                    val mid = rowMids[index] ?: return@forEach
                    drawLine(
                        color = topicColor.copy(alpha = 0.7f),
                        start = Offset(x, mid),
                        end = Offset(18.dp.toPx(), mid),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rows.forEachIndexed { index, row ->
                    InsightRelationTagChain(
                        tags = row,
                        tagEdges = tagEdges,
                        tagColor = tagColor,
                        modifier = Modifier.onGloballyPositioned { coordinates ->
                            rowMids[index] = coordinates.positionInParent().y + coordinates.size.height / 2f
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InsightRelationTagChain(
    tags: List<String>,
    tagEdges: List<UnifiedInsightRelationEdge>,
    tagColor: Color,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        tags.forEachIndexed { index, tag ->
            InsightRelationNode(
                text = tag,
                icon = Icons.AutoMirrored.Filled.Label,
                accent = tagColor,
                emphasized = false,
            )
            val next = tags.getOrNull(index + 1)
            if (next != null && insightRelationTagsLinked(tag, next, tagEdges)) {
                UnifiedIcon(
                    image = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    size = UnifiedIconSize.Dp20,
                    tint = tagColor,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InsightRelationTagWrap(
    tags: List<String>,
    tagColor: Color,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tags.forEach { tag ->
            InsightRelationNode(
                text = tag,
                icon = Icons.AutoMirrored.Filled.Label,
                accent = tagColor,
                emphasized = false,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InsightRelationAvoidBlock(
    niThemes: List<String>,
    avoidColor: Color,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(avoidColor.copy(alpha = 0.10f))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DisplayText(
            text = "排斥主题",
            kind = DisplayTextKind.Tag,
            style = MaterialTheme.typography.labelMedium,
            color = avoidColor,
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            niThemes.forEach { theme ->
                InsightRelationNode(
                    text = theme,
                    icon = Icons.Outlined.ThumbDown,
                    accent = avoidColor,
                    emphasized = false,
                )
            }
        }
    }
}

@Composable
private fun InsightRelationNode(
    text: String,
    icon: ImageVector,
    accent: Color,
    emphasized: Boolean,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(accent.copy(alpha = if (emphasized) 0.18f else 0.12f))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        UnifiedIcon(
            image = icon,
            contentDescription = null,
            size = UnifiedIconSize.Dp16,
            tint = accent,
        )
        DisplayText(
            text = text,
            kind = DisplayTextKind.Title,
            style = if (emphasized) {
                MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
            } else {
                MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
            },
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

@Composable
private fun InsightRelationLegend(
    showTopics: Boolean,
    showTags: Boolean,
    showAvoids: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showTopics) InsightRelationLegendItem("关注主题", UnifiedInsightWarmAccent)
        if (showTags) InsightRelationLegendItem("关注标签", UnifiedAuroraBlobTeal)
        if (showAvoids) InsightRelationLegendItem("排斥主题", UnifiedInsightBlindAccent)
    }
}

@Composable
private fun InsightRelationLegendItem(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(color),
        )
        DisplayText(
            text = label,
            kind = DisplayTextKind.Tag,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

internal fun insightRelationClusterRows(
    tags: List<String>,
    tagEdges: List<UnifiedInsightRelationEdge>,
): List<List<String>> {
    if (tags.isEmpty()) return emptyList()
    val unused = tags.toMutableList()
    val rows = mutableListOf<List<String>>()
    while (unused.isNotEmpty()) {
        val head = unused.removeAt(0)
        val row = mutableListOf(head)
        var cursor = head
        while (row.size < 3) {
            val next = unused.firstOrNull { insightRelationTagsLinked(cursor, it, tagEdges) } ?: break
            unused.remove(next)
            row += next
            cursor = next
        }
        rows += row
    }
    return rows
}

internal fun insightRelationTagsLinked(
    a: String,
    b: String,
    tagEdges: List<UnifiedInsightRelationEdge>,
): Boolean = tagEdges.any { edge ->
    (edge.from == a && edge.to == b) || (edge.from == b && edge.to == a)
}
