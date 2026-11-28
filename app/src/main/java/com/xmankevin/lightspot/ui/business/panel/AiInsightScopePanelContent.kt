package com.xmankevin.lightspot.ui.business.panel

import com.xmankevin.lightspot.ui.business.feed.rememberForLink
import android.annotation.SuppressLint
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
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
import com.xmankevin.lightspot.ui.components.buildAiInsightScopeTitle
import com.xmankevin.lightspot.ui.components.FollowTagSelectChipGrid
import com.xmankevin.lightspot.ui.components.PagedFlowTagLayout
import com.xmankevin.lightspot.ui.components.UnifiedPanelBody
import com.xmankevin.lightspot.ui.components.UnifiedPanelHeaderBar
import com.xmankevin.lightspot.ui.components.UnifiedPanelScrollMetrics
import com.xmankevin.lightspot.ui.components.rememberUnifiedPanelScrollableMaxHeight
import com.xmankevin.lightspot.ui.panel.HomeHeapIndexEntry
import com.xmankevin.lightspot.ui.business.feed.FeedCard
import com.xmankevin.lightspot.ui.business.feed.FeedCoverViewportPrefetch
import com.xmankevin.lightspot.ui.business.feed.feedCoverPrefetchEntries
import com.xmankevin.lightspot.ui.business.feed.rememberFeedSidecarDisplayCopy
import com.xmankevin.lightspot.ui.screens.buildFollowTopicDisplayCounts
import com.xmankevin.lightspot.ui.screens.buildFollowTopicsOrdered
import com.xmankevin.lightspot.ui.screens.buildTagsForFollowTopic
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.ProvideFastScrolling
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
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
import com.xmankevin.lightspot.ui.unified.UnifiedSelectableLargeTag
import com.xmankevin.lightspot.ui.unified.denseTagFlowContentSize
import com.xmankevin.lightspot.ui.unified.groupPositionOf
import com.xmankevin.lightspot.ui.unified.chrome.performUnifiedMenuOpenHaptic
import com.xmankevin.lightspot.ui.unified.shouldComposeTagChipMenu
/**
 * AI 速览范围披露面板：展示本次批量生成覆盖到的资讯卡片（样式对齐选择资讯面板），只读不选择。
 */
@Composable
fun AiInsightScopePanelContent(
    items: List<FeedItem>,
    articleInsights: Map<String, ArticleInsight>,
    articleLinks: List<String>,
    onOpenArticle: (FeedItem) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    readLinks: Set<String> = emptySet(),
) {
    val displayCopy = rememberFeedSidecarDisplayCopy(items)
    val missingCount = (articleLinks.size - items.size).coerceAtLeast(0)
    val scrollableMaxHeight = rememberUnifiedPanelScrollableMaxHeight(
        UnifiedPanelScrollMetrics.aiInsightScopeHeaderFixedHeight(missingCount > 0),
    )

    CompositionLocalProvider(LocalUnifiedCardElevatedShadow provides true) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
    ) {
        UnifiedPanelHeaderBar(
            title = buildAiInsightScopeTitle(items.size),
            leftAction = {
                UnifiedCapsuleButton(
                    onClick = onClose,
                    icon = Icons.Default.Close,
                    text = "关闭",
                    cliId = "panel.insight.close",
                )
            }
        )
        UnifiedPanelBody {
        Spacer(Modifier.height(8.dp))
        if (missingCount > 0) {
            Text(
                text = "有 $missingCount 条资讯已不在当前缓存中",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(Modifier.height(8.dp))
        }
        val listState = rememberLazyListState()
        val coverPrefetchEntries = remember(items) { { feedCoverPrefetchEntries(items) { it.link } } }
        FeedCoverViewportPrefetch(listState = listState, entries = coverPrefetchEntries)
        ProvideFastScrolling(listState = listState) {
        UnifiedPanelLazyColumnWithFadeEdge(
            listState = listState,
            scrollableMaxHeight = scrollableMaxHeight,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp),
        ) {
            itemsIndexed(items, key = { _, it -> it.link }) { _, item ->
                FeedCard(
                    item = item,
                    modifier = Modifier.cliHit("panel.insight.item.${item.link}"),
                    groupPosition = UnifiedCardGroupPosition.Single,
                    isRead = item.link in readLinks,
                    quickReadSummary = articleInsights[item.link]?.quickConclusion,
                    relevanceReason = articleInsights[item.link]?.relevanceReason,
                    changeSummary = articleInsights[item.link]?.changeSummary,
                    formattedTitle = displayCopy.rememberForLink(item.link).formattedTitle,
                    onClick = { onOpenArticle(item) }
                )
            }
        }
        }
        }
    }
    }
}
