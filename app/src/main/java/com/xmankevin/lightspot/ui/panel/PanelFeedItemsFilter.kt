package com.xmankevin.lightspot.ui.panel

import com.xmankevin.lightspot.data.insight.article.ArticleInsightRepository
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.source.NotInterestedFeedItemRecovery

/** Pure feed filtering for GlobalPanel info/insight lists (no DataStore in UI). */
object PanelFeedItemsFilter {

    fun filterSelectableFeedItems(
        rawItems: List<FeedItem>,
        notInterestedLinks: Set<String>,
    ): List<FeedItem> =
        ArticleInsightRepository.sortFeedItemsByNewestFirst(rawItems).filter { item ->
            item.link !in notInterestedLinks &&
                !NotInterestedFeedItemRecovery.isPlaceholderFeedItem(item)
        }

    fun resolveInsightScopeItems(
        allItems: List<FeedItem>,
        articleLinks: List<String>,
    ): List<FeedItem> {
        val byLink = allItems.associateBy { it.link }
        return articleLinks.mapNotNull { byLink[it] }
    }
}
