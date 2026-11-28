package com.xmankevin.lightspot.data.insight.favorite

import android.util.Log
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.data.llm.prevec.NotInterestedTagContext
import com.xmankevin.lightspot.data.llm.prevec.NotInterestedVectorRepository
import com.xmankevin.lightspot.data.llm.prevec.NotInterestedVectorTextBuilder
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.NotInterestedEntry
import com.xmankevin.lightspot.data.prefs.TopicClassificationDataStore
import com.xmankevin.lightspot.data.source.HomeFeedCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 「不感兴趣」向量入库协调器：标记后把该篇向量复制进 NI 库、缺向量时交后台预向量化，并刷新整理 UI。
 * 由 Home 持有一份并交给 [FavoriteActionsCoordinator]；不读 HomeUiState，列表/文章态经回调注入。
 */
class NotInterestedIngestCoordinator(
    private val feed: HomeFeedCoordinator,
    private val favoriteAutoSummaryDataStore: FavoriteAutoSummaryDataStore,
    private val topicClassificationDataStore: TopicClassificationDataStore,
    private val resolveLocalFeedItem: (link: String) -> FeedItem?,
    private val hasPodcast: (link: String) -> Boolean,
) {
    /**
     * 标记不感兴趣后的向量入库：主库有向量则立刻复制；否则按 custom 文本 encode 或交给后台预向量化。
     */
    suspend fun scheduleVectorIngest(
        entry: NotInterestedEntry,
        feedItem: FeedItem?,
    ): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("NotInterestedIngestCoordinator.scheduleVectorIngest") {
        val link = entry.link
        // 快照与向量文本要用 RSS 正文：资讯列表条目不带 HTML，先按 link 补回。
        val resolvedItem = (
            feedItem
                ?: resolveLocalFeedItem(link)
                ?: withContext(Dispatchers.IO) {
                    feed.feedRepository.getCachedItemByLink(link)
                }
            )?.let { feed.feedRepository.withDescriptionHtml(it) }
        resolvedItem?.let { item ->
            withContext(Dispatchers.IO) {
                feed.notInterestedFeedItemSnapshotStore.save(link, item)
            }
        }
        val tagContext = resolveTagContext(link, resolvedItem ?: feedItem)
        val vectorText = NotInterestedVectorTextBuilder.buildVectorText(
            feedItem = resolvedItem ?: feedItem ?: FeedItem(
                title = "",
                link = link,
                description = "",
                pubDate = "",
                source = "",
            ),
            types = entry.reasonTypes,
            note = entry.note,
            tagContext = tagContext,
        )
        val result = NotInterestedVectorRepository.copyOrEncodeForLink(
            link = link,
            feedItem = resolvedItem ?: feedItem,
            vectorText = vectorText,
        )
        Log.i(
            PREVEC_TAG,
            "scheduleNotInterestedVectorIngest: link=${link.take(48)} result=$result hasFeedItem=${feedItem != null}",
        )
        when (result) {
            NotInterestedVectorRepository.NotInterestedCopyResult.NeedsBackgroundPreVectorization -> {
                feed.preVecScheduler.registerNiPreVectorizationPriority(link, resolvedItem ?: feedItem)
                val item = resolvedItem ?: feedItem
                    ?: feed.getFeedCacheForUi().firstOrNull { it.link == link }
                    ?: withContext(Dispatchers.IO) {
                        feed.feedRepository.recoverNotInterestedFeedItemsForPreVectorization(setOf(link))
                            .firstOrNull()
                    }
                if (item != null) {
                    feed.preVecScheduler.scheduleForNotInterestedItems(listOf(item))
                } else {
                    feed.preVecScheduler.ensureNiAwaitingPreVectorizationScheduled("ingest-no-item")
                    if (BuildConfig.DEBUG) {
                        Log.d(PREVEC_TAG, "scheduleNotInterestedVectorIngest: no FeedItem for prevec link=${link.take(48)}")
                    }
                }
            }
            NotInterestedVectorRepository.NotInterestedCopyResult.Copied,
            NotInterestedVectorRepository.NotInterestedCopyResult.AlreadyPresent,
            NotInterestedVectorRepository.NotInterestedCopyResult.EncodedCustom,
            -> {
                Log.i(
                    PREVEC_TAG,
                    "scheduleNotInterestedVectorIngest: 主库已有向量或未缺 NI 副本，无需预向量化批次优先 encode",
                )
            }
            else -> Unit
        }
        feed.notInterestedVectorPendingDataStore.setPendingConsolidation(true)
        feed.preVecScheduler.refreshNotInterestedConsolidationUi()
        feed.preVecScheduler.wakeNotInterestedConsolidation()
    }

    suspend fun resolveTagContext(
        link: String,
        feedItem: FeedItem?,
    ): NotInterestedTagContext = withContext(Dispatchers.IO) {
        val favEntry = favoriteAutoSummaryDataStore.get(link)
        val favTags = favEntry?.tags.orEmpty().map { it.trim() }.filter { it.isNotBlank() }
        val tagToTopic = topicClassificationDataStore.getTagToTopic()
        val matchedTopics = favTags.mapNotNull { tag -> tagToTopic[tag]?.trim()?.takeIf { it.isNotBlank() } }.distinct()
        NotInterestedTagContext(
            matchedTopics = matchedTopics,
            matchedTags = favTags,
            favoriteSummaryTags = favTags,
            hasPodcast = hasPodcast(link),
            favoriteSummaryEntry = favEntry,
        )
    }

    private companion object {
        const val PREVEC_TAG = "LightSpot/VectorPrecompute"
    }
}
