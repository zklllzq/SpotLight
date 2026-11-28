package com.xmankevin.lightspot.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.cli.cliHit
import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.insight.store.ReadLaterEntry
import com.xmankevin.lightspot.data.model.FeedItem

/** 稍后阅读列表单行：ReadLaterEntry → FeedItem，套「不感兴趣」左滑动作的 [SwipeActionCard]。 */
@Composable
internal fun ReadLaterFeedRow(
    index: Int,
    entry: ReadLaterEntry,
    /** 与首页资讯缓存同源，用于封面 URL / imageUrls / sourceUrl，与 [FeedCard] 共用 Coil 缓存。 */
    cachedFeedOverlay: FeedItem?,
    isDark: Boolean,
    isFavorited: Boolean,
    insight: ArticleInsight?,
    isHasPodcast: Boolean,
    expandedSwipeKey: () -> String?,
    onSwipeExpandStable: (String?, Boolean) -> Unit,
    collapseEpoch: () -> Int,
    onOpenArticle: (FeedItem, Boolean) -> Unit,
    onToggleFavorite: (String, Boolean) -> Unit,
    onMarkNotInterested: (String, FeedItem) -> Unit,
    formattedTitle: String? = null,
) {
    val feedItem = remember(entry.link, entry.title, entry.summary, entry.pubDate, entry.imageUrl, cachedFeedOverlay) {
        readLaterEntryToFeedItem(entry, cachedFeedOverlay)
    }
    val latestOpenArticle by androidx.compose.runtime.rememberUpdatedState(onOpenArticle)
    val onClickStable = remember(feedItem.link, isDark) { { latestOpenArticle(feedItem, isDark) } }
    val notInterestedConfig = SwipeActionConfig(
        label = "不感兴趣",
        icon = Icons.Outlined.ThumbDown,
        containerColor = Color(0xFFE8F5E9),
        contentColor = Color(0xFF2E7D32),
        onAction = { onMarkNotInterested(feedItem.link, feedItem) },
    )
    Column(modifier = Modifier.fillMaxWidth()) {
        if (index > 0) Spacer(Modifier.height(12.dp))
        SwipeActionCard(
            modifier = Modifier
                .fillMaxWidth()
                .cliHit("article.card.${feedItem.link}"),
            item = feedItem,
            isFavoritesOnly = false,
            isFavorited = isFavorited,
            // 三.2：稍后阅读不表意已读。
            isRead = false,
            isHasPodcast = isHasPodcast,
            translatedTitle = null,
            showOriginalTitleInList = true,
            formattedTitle = formattedTitle,
            onFavorite = { onToggleFavorite(feedItem.link, true) },
            onUnfavorite = { onToggleFavorite(feedItem.link, false) },
            swipeHitId = "settings.read_later.not_interested.${feedItem.link}",
            collapseEpoch = collapseEpoch,
            expandedSwipeKey = expandedSwipeKey,
            onSwipeExpand = onSwipeExpandStable,
            onClick = onClickStable,
            quickReadSummary = insight?.quickConclusion,
            relevanceReason = insight?.relevanceReason,
            changeSummary = insight?.changeSummary,
            swipeActionOverride = notInterestedConfig,
        )
    }
}
