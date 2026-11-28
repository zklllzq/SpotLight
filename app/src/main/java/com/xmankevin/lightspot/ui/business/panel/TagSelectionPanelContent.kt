package com.xmankevin.lightspot.ui.business.panel

import android.annotation.SuppressLint
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.cli.cliHit
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.components.FollowTagSelectChipGrid
import com.xmankevin.lightspot.ui.components.PagedFlowTagLayout
import com.xmankevin.lightspot.ui.components.UnifiedPanelBody
import com.xmankevin.lightspot.ui.components.UnifiedPanelHeaderBar
import com.xmankevin.lightspot.ui.components.UnifiedPanelScrollMetrics
import com.xmankevin.lightspot.ui.components.rememberUnifiedPanelScrollableMaxHeight
import com.xmankevin.lightspot.ui.panel.HomeHeapIndexEntry
import com.xmankevin.lightspot.ui.business.feed.FeedCard
import com.xmankevin.lightspot.ui.screens.buildFollowTopicDisplayCounts
import com.xmankevin.lightspot.ui.screens.buildFollowTopicsOrdered
import com.xmankevin.lightspot.ui.screens.buildTagsForFollowTopic
import com.xmankevin.lightspot.ui.business.feed.rememberFeedSidecarDisplayCopy
import com.xmankevin.lightspot.ui.theme.LocalCardPanelBackground
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.ListItemPlacementAnimationSpec
import com.xmankevin.lightspot.ui.unified.LocalUnifiedCardElevatedShadow
import com.xmankevin.lightspot.ui.unified.ProvideDenseTagAppearMotionHold
import com.xmankevin.lightspot.ui.unified.UnifiedCapsuleButton
import com.xmankevin.lightspot.ui.unified.UnifiedCard
import com.xmankevin.lightspot.ui.unified.UnifiedCardRow
import com.xmankevin.lightspot.ui.unified.chrome.UnifiedInteractiveChromeClipEscapeHost
import com.xmankevin.lightspot.ui.unified.UnifiedMenu
import com.xmankevin.lightspot.ui.unified.UnifiedMenuItem
import com.xmankevin.lightspot.ui.unified.fade.UnifiedPanelLazyColumnWithFadeEdge
import com.xmankevin.lightspot.ui.unified.fade.UnifiedPanelScrollWithFadeEdge
import com.xmankevin.lightspot.ui.unified.UnifiedSectionLabel
import com.xmankevin.lightspot.ui.unified.UnifiedEmptyState
import com.xmankevin.lightspot.ui.unified.UnifiedSelectableLargeTag
import com.xmankevin.lightspot.ui.unified.groupPositionOf
import com.xmankevin.lightspot.ui.unified.chrome.performUnifiedMenuOpenHaptic
import com.xmankevin.lightspot.ui.unified.shouldComposeTagChipMenu
import com.xmankevin.lightspot.util.display.DisplayTextKind
/**
 * 标签选择面板内容：顶部取消/保存（左上/右上）、主题行 + 标签行。用于搜索框与摘要关键词「添加」。
 * 主题/标签使用 [PagedFlowTagLayout] 分页排布（每页最多 12 个），与关注主题页一致。
 * 主题单选、标签多选，确认后以逗号拼接传入 [onConfirm]。
 * [plainTags] 非空：AI 分类未完成/关闭，没有主题归属，只列这些标签（无主题区）。
 * 正文随面板第一帧组合：拉起前就知道最终高度，与其他统一面板一样一次升到位；禁止占位后再挂正文。
 */
@Composable
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
fun TagSelectionPanelContent(
    tagToTopic: Map<String, String>,
    onConfirm: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    tagMentionCounts: Map<String, Int> = emptyMap(),
    customTopics: Set<String> = emptySet(),
    hiddenTags: Set<String> = emptySet(),
    plainTags: List<String>? = null,
) {
    var selectedTopic by remember { mutableStateOf("全部") }
    var selectedTags by remember { mutableStateOf<Set<String>>(emptySet()) }
    val topics = remember(tagToTopic, customTopics, tagMentionCounts, hiddenTags) {
        buildFollowTopicsOrdered(
            tagToTopic = tagToTopic,
            customTopics = customTopics,
            hiddenTags = hiddenTags,
            tagMentionCounts = tagMentionCounts,
        )
    }
    val topicToCount = remember(tagToTopic, hiddenTags, customTopics, topics, tagMentionCounts) {
        buildFollowTopicDisplayCounts(
            topics = topics,
            tagToTopic = tagToTopic,
            customTopics = customTopics,
            hiddenTags = hiddenTags,
            tagMentionCounts = tagMentionCounts,
        )
    }
    val tagsForTopic = remember(tagToTopic, selectedTopic, tagMentionCounts, hiddenTags, customTopics, plainTags) {
        plainTags?.filterNot { it in hiddenTags } ?: buildTagsForFollowTopic(
            tagToTopic = tagToTopic,
            selectedTopic = selectedTopic,
            customTopics = customTopics,
            hiddenTags = hiddenTags,
            tagMentionCounts = tagMentionCounts,
        )
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
    ) {
        // 标题栏：左操作 + 居中标题 + 右操作；用统一组件避免视觉居中偏移
        UnifiedPanelHeaderBar(
            title = if (plainTags != null) "选择标签" else "选择主题或标签",
            leftAction = {
                UnifiedCapsuleButton(
                    onClick = onCancel,
                    icon = Icons.Default.Close,
                    text = "取消",
                    cliId = "panel.tag.cancel",
                )
            },
            rightAction = {
                UnifiedCapsuleButton(
                    onClick = {
                        val parts = selectedTags.toList() + (if (selectedTopic != "全部") listOf(selectedTopic) else emptyList())
                        val combined = parts.filter { it.isNotBlank() }.distinct().joinToString("，")
                        onConfirm(combined)
                    },
                    icon = Icons.Default.Save,
                    text = "保存",
                    enabled = selectedTags.isNotEmpty() || selectedTopic != "全部",
                    cliId = "panel.tag.confirm",
                )
            }
        )
        UnifiedPanelBody {
            Spacer(Modifier.height(16.dp))
            val scrollableMaxHeight = rememberUnifiedPanelScrollableMaxHeight(
                UnifiedPanelScrollMetrics.standardHeaderFixedHeight(),
            )
            val tagScrollState = rememberScrollState()
            // Host 必须在 clipToBounds 的 Scroll 渐隐区之外，否则分页上边缘仍裁切形变
            UnifiedInteractiveChromeClipEscapeHost(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { clip = false },
            ) {
                ProvideDenseTagAppearMotionHold {
                UnifiedPanelScrollWithFadeEdge(
                    scrollState = tagScrollState,
                    scrollableMaxHeight = scrollableMaxHeight,
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth()
                        // 高度交给分页跟高 + 面板壳（含最大高度）。这里再 animateContentSize 会裁掉指示器，并让壳量不到真实高度。
                    ) {
                    if (plainTags == null) {
                        UnifiedSectionLabel(
                            text = "选择主题",
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                        )
                        PagedFlowTagLayout(
                            items = topics,
                            maxPerPage = 12,
                            modifier = Modifier.fillMaxWidth(),
                            parentHorizontalPadding = 0.dp
                        ) { topic ->
                            UnifiedSelectableLargeTag(
                                text = topic,
                                selected = selectedTopic == topic,
                                trailingCount = topicToCount[topic]?.takeIf { it > 0 },
                                leadingIcon = if (topic != "全部" && topic in customTopics) Icons.Default.Star else null,
                                onClick = { selectedTopic = topic },
                                cliId = "panel.tag.topic.$topic",
                            )
                        }
                    }
                    if (plainTags != null && tagsForTopic.isEmpty()) {
                        UnifiedEmptyState(
                            text = "暂无标签",
                            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        )
                    }
                    if (tagsForTopic.isNotEmpty()) {
                        if (plainTags == null) Spacer(Modifier.height(16.dp))
                        FollowTagSelectChipGrid(
                            tags = tagsForTopic,
                            selectedTags = selectedTags,
                            tagMentionCounts = tagMentionCounts,
                            onTagClick = { tag ->
                                selectedTags = if (tag in selectedTags) selectedTags - tag else selectedTags + tag
                            },
                            cliIdPrefix = "panel.tag.item.",
                        )
                    }
                    }
                }
                }
            }
        }
    }
}
