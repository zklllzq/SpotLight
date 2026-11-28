package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.ui.business.feed.rememberForLink
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import com.xmankevin.lightspot.cli.cliHit
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.theme.contentAreaBackground
import com.xmankevin.lightspot.ui.unified.fade.pageBottomEdgeClearance
import com.xmankevin.lightspot.ui.unified.UnifiedPageBackHandler
import com.xmankevin.lightspot.ui.screens.home.ProvideNewsFeedListScroll
import com.xmankevin.lightspot.ui.unified.cardListSoftAnimateItemModifier
import com.xmankevin.lightspot.ui.unified.rememberCardListSoftMotionPolicy
import com.xmankevin.lightspot.ui.screens.home.rememberNewsFeedBackToTopSession
import com.xmankevin.lightspot.ui.screens.home.topFeedCoverUrlsForPrefetchItems
import com.xmankevin.lightspot.ui.business.feed.feedCoverPrefetchEntries
import com.xmankevin.lightspot.ui.unified.glass.SettingsSubpageFirstContentTopGap
import com.xmankevin.lightspot.ui.unified.TopBarMode
import com.xmankevin.lightspot.ui.unified.UnifiedBackToTop
import com.xmankevin.lightspot.ui.unified.UnifiedCardGroupPosition
import com.xmankevin.lightspot.ui.unified.UnifiedTopBar
import com.xmankevin.lightspot.ui.unified.glass.UnifiedTopBarPageShell
import com.xmankevin.lightspot.ui.unified.glass.topBarBackplateAlpha
import com.xmankevin.lightspot.ui.unified.glass.topBarBackplateThresholdPx
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.util.display.DisplayTextKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
/**
 * AI 搜索全量结果页：订 Activity 级 [HomeSearchViewModel]，
 * 自己认搜索会话，不吃父级塞进来的列表。已读/收藏/洞察仍走首页 Feed 切片。
 */
@Composable
fun AiSearchResultScreen(
    articleSession: com.xmankevin.lightspot.ui.article.ArticleSessionViewModel,
    homeFeedState: StateFlow<FeedState>,
    articlePodcastLinksState: StateFlow<Set<String>>,
    articleInsightsFlow: Flow<Map<String, ArticleInsight>>,
    onBack: () -> Unit,
    onOpenArticle: (FeedItem) -> Unit,
    listState: LazyListState,
    coveredByUpperLayer: Boolean = false,
) {
    val homeSearch = rememberHomeSearchViewModel()
    val search by homeSearch.state.collectAsStateWithLifecycle()
    val feed by homeFeedState.collectAsStateWithLifecycle()
    val articlePodcastLinks by articlePodcastLinksState.collectAsStateWithLifecycle()
    val articleInsights by articleInsightsFlow.collectAsStateWithLifecycle(initialValue = emptyMap())
    val sessionState by articleSession.session.collectAsStateWithLifecycle()
    val items = search.aiSearchResults
    val readLinks = feed.readLinks
    val favoriteLinks = feed.favoriteLinks
    val itemTranslations = sessionState.article.itemTranslations
    val itemTitleShowOriginal = sessionState.article.itemTitleShowOriginal
    val lowRelevanceHint = search.aiSearchLowRelevance
    val resultMode = search.aiSearchResultMode
    val searchQuery = search.searchQuery
    val displayCopy = rememberFeedSidecarDisplayCopy(
        items,
        itemTranslations,
        itemTitleShowOriginal,
        searchQuery,
    )
    val searchListState = listState
    val newsFeedScroll = rememberNewsFeedBackToTopSession()
    val feedLazyKeys = remember(items) {
        if (items.isEmpty()) listOf("empty") else items.map { "item_${it.link}" }
    }
    val feedMotionPolicy = rememberCardListSoftMotionPolicy(
        lazyKeys = feedLazyKeys,
        firstAppearanceIsEnter = true,
        listState = searchListState,
    )
    val topBarBackplateAlphaValue = topBarBackplateAlpha(
        contentOffsetPx = 0,
        thresholdPx = topBarBackplateThresholdPx(),
    )
    // 系统返回键/手势：仅关闭本页并回到进入前的搜索结果页，不触发首页的「退出搜索」BackHandler。
    // 跟手返回；被文章详情等更高层叠层覆盖时不消费返回键，
    // 否则因 AdaptiveScaffold 延迟子组合导致本页 BackHandler 抢先于顶层文章返回（问题2）。
    UnifiedPageBackHandler(enabled = !coveredByUpperLayer, onBack = onBack)
    UnifiedTopBarPageShell(
        backplateAlpha = topBarBackplateAlphaValue,
        modifier = Modifier.fillMaxSize(),
        topBar = {
            UnifiedTopBar(
                mode = TopBarMode.SETTINGS,
                title = (resultMode ?: com.xmankevin.lightspot.data.llm.aisearch.historyModeWithoutMarker()).toSectionLabel(),
                onBack = onBack,
                backCliHitId = "nav.settings.back",
                applyStatusBarInsets = true,
            )
        },
        overlay = { _ ->
            UnifiedBackToTop(
                listState = searchListState,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp),
                cliId = "list.top.ai_search_result",
                itemSizeLedgerKey = resultMode ?: "",
                onShowToolbar = {},
                onBackToTopScrollInProgressChange = { inProgress ->
                    newsFeedScroll.onBackToTopProgress(
                        inProgress,
                        if (inProgress) topFeedCoverUrlsForPrefetchItems(items) else emptyList(),
                    )
                },
            )
        },
        content = { topBarHeight ->
            val coverPrefetchEntries = remember(items) {
                { feedCoverPrefetchEntries(items) { "item_${it.link}" } }
            }
            ProvideNewsFeedListScroll(
                listState = searchListState,
                session = newsFeedScroll,
                coverPrefetchEntries = coverPrefetchEntries,
                surface = "ai_search_result",
            ) {
                com.xmankevin.lightspot.ui.unified.RevealEntryOnReturn(searchListState) { link ->
                    items.indexOfFirst { it.link == link }.takeIf { it >= 0 }
                }
                LazyColumn(
                    state = searchListState,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(contentAreaBackground()),
                    contentPadding = PaddingValues(
                        start = 0.dp,
                        top = topBarHeight + SettingsSubpageFirstContentTopGap,
                        end = 0.dp,
                        bottom = 16.dp + pageBottomEdgeClearance(),
                    ),
                ) {
                    if (items.isEmpty()) {
                        item(key = "empty", contentType = "empty") {
                            Box(
                                modifier = cardListSoftAnimateItemModifier(
                                    motion = feedMotionPolicy.motionForKey("empty"),
                                    motionSuppress = newsFeedScroll.motionSuppress,
                                    base = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 48.dp),
                                ),
                                contentAlignment = Alignment.Center,
                            ) {
                                DisplayText(
                                    text = "暂无语义搜索结果",
                                    kind = DisplayTextKind.Description,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        itemsIndexed(
                            items,
                            key = { _, item -> "item_${item.link}" },
                            contentType = { _, _ -> "feed_card" },
                        ) { _, feedItem ->
                            val feedCardCopy = displayCopy.rememberForLink(feedItem.link)
                            FeedCard(
                                item = feedItem,
                                modifier = cardListSoftAnimateItemModifier(
                                    motion = feedMotionPolicy.motionForKey("item_${feedItem.link}"),
                                    motionSuppress = newsFeedScroll.motionSuppress,
                                    base = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp)
                                        .cliHit("article.card.${feedItem.link}"),
                                ),
                                isRead = feedItem.link in readLinks,
                                isFavorited = feedItem.link in favoriteLinks,
                                isHasPodcast = feedItem.link in articlePodcastLinks,
                                searchKeyword = searchQuery.takeIf { it.isNotBlank() },
                                translatedTitle = itemTranslations[feedItem.link]?.translatedTitle?.takeIf { it.isNotBlank() },
                                showOriginalTitleInList = itemTitleShowOriginal[feedItem.link],
                                formattedTitle = feedCardCopy.formattedTitle,
                                formattedDescSnippet = feedCardCopy.formattedDescSnippet,
                                lowRelevanceHint = lowRelevanceHint,
                                quickReadSummary = articleInsights[feedItem.link]?.quickConclusion,
                                relevanceReason = articleInsights[feedItem.link]?.relevanceReason,
                                changeSummary = articleInsights[feedItem.link]?.changeSummary,
                                groupPosition = UnifiedCardGroupPosition.Single,
                                onClick = { onOpenArticle(feedItem) },
                            )
                        }
                    }
                }
            }
        },
    )
}
