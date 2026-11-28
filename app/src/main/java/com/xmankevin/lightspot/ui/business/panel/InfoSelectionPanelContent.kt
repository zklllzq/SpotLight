package com.xmankevin.lightspot.ui.business.panel

import com.xmankevin.lightspot.ui.business.feed.rememberForLink
import android.annotation.SuppressLint
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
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
import com.xmankevin.lightspot.ui.business.feed.FeedCoverViewportPrefetch
import com.xmankevin.lightspot.ui.business.feed.feedCoverPrefetchEntries
import com.xmankevin.lightspot.ui.screens.buildFollowTopicDisplayCounts
import com.xmankevin.lightspot.ui.screens.buildFollowTopicsOrdered
import com.xmankevin.lightspot.ui.screens.buildTagsForFollowTopic
import com.xmankevin.lightspot.ui.business.feed.rememberFeedSidecarDisplayCopy
import com.xmankevin.lightspot.ui.theme.LocalCardPanelBackground
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.ListItemPlacementAnimationSpec
import com.xmankevin.lightspot.ui.unified.ProvideListScrollFlags
import com.xmankevin.lightspot.ui.unified.LocalUnifiedCardElevatedShadow
import com.xmankevin.lightspot.ui.unified.ProvideDenseTagAppearMotionHold
import com.xmankevin.lightspot.ui.unified.ProvideFastScrolling
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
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
import com.xmankevin.lightspot.util.display.DisplayTextKind
/**
 * 选择资讯面板内容：标题栏（取消 / 选择资讯 / 创建）+ 资讯列表；数据由 [PanelCoordinatorViewModel] 提供。
 */
@Composable
@SuppressLint("ModifierParameter")
fun InfoSelectionPanelContent(
    items: List<FeedItem>,
    articleInsights: Map<String, ArticleInsight>,
    readLinks: Set<String> = emptySet(),
    singleSelect: Boolean = false,
    onConfirm: (List<FeedItem>) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollableMaxHeight = rememberUnifiedPanelScrollableMaxHeight(
        UnifiedPanelScrollMetrics.standardHeaderFixedHeight(),
    )
    var selectedLinks by remember { mutableStateOf<Set<String>>(emptySet()) }
    val selectedItems = remember(items, selectedLinks) { items.filter { it.link in selectedLinks } }
    LaunchedEffect(items) {
        val valid = items.map { it.link }.toSet()
        if (selectedLinks.any { it !in valid }) {
            selectedLinks = selectedLinks.filter { it in valid }.toSet()
        }
    }
    val displayCopy = rememberFeedSidecarDisplayCopy(items)

    CompositionLocalProvider(LocalUnifiedCardElevatedShadow provides true) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
    ) {
        UnifiedPanelHeaderBar(
            title = "选择资讯",
            leftAction = {
                UnifiedCapsuleButton(
                    onClick = onCancel,
                    icon = Icons.Default.Close,
                    text = "取消",
                    cliId = "panel.info.cancel",
                )
            },
            rightAction = {
                UnifiedCapsuleButton(
                    onClick = { onConfirm(selectedItems) },
                    icon = Icons.Default.Add,
                    text = "创建",
                    enabled = selectedItems.isNotEmpty(),
                    cliId = "panel.info.confirm",
                )
            }
        )
        UnifiedPanelBody {
        Spacer(Modifier.height(16.dp))
        if (items.size <= 8) {
            val scrollState = rememberScrollState()
            ProvideListScrollFlags(listScrolling = { scrollState.isScrollInProgress }) {
            UnifiedPanelScrollWithFadeEdge(
                scrollState = scrollState,
                scrollableMaxHeight = scrollableMaxHeight,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items.forEach { item ->
                    key(item.link) {
                        val selected = item.link in selectedLinks
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (selected) Modifier.border(
                                        2.dp,
                                        MaterialTheme.colorScheme.primary,
                                        RoundedCornerShape(20.dp)
                                    ) else Modifier
                                )
                        ) {
                            FeedCard(
                                item = item,
                                modifier = Modifier.cliHit("panel.info.item.${item.link}"),
                                groupPosition = UnifiedCardGroupPosition.Single,
                                isRead = item.link in readLinks,
                                quickReadSummary = articleInsights[item.link]?.quickConclusion,
                                relevanceReason = articleInsights[item.link]?.relevanceReason,
                                changeSummary = articleInsights[item.link]?.changeSummary,
                                formattedTitle = displayCopy.rememberForLink(item.link).formattedTitle,
                                onClick = {
                                    selectedLinks = if (singleSelect) {
                                        if (selected) emptySet() else setOf(item.link)
                                    } else {
                                        if (selected) selectedLinks - item.link else selectedLinks + item.link
                                    }
                                }
                            )
                        }
                    }
                    }
                }
            }
            }
        } else {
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
                    val selected = item.link in selectedLinks
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (selected) Modifier.border(
                                    2.dp,
                                    MaterialTheme.colorScheme.primary,
                                    RoundedCornerShape(20.dp)
                                ) else Modifier
                            )
                    ) {
                        FeedCard(
                            item = item,
                            modifier = Modifier.cliHit("panel.info.item.${item.link}"),
                            groupPosition = UnifiedCardGroupPosition.Single,
                            isRead = item.link in readLinks,
                            quickReadSummary = articleInsights[item.link]?.quickConclusion,
                            relevanceReason = articleInsights[item.link]?.relevanceReason,
                            changeSummary = articleInsights[item.link]?.changeSummary,
                            formattedTitle = displayCopy.rememberForLink(item.link).formattedTitle,
                            onClick = {
                                selectedLinks = if (singleSelect) {
                                    if (selected) emptySet() else setOf(item.link)
                                } else {
                                    if (selected) selectedLinks - item.link else selectedLinks + item.link
                                }
                            }
                        )
                    }
                }
            }
            }
        }
        }
    }
    }
}
