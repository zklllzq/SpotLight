package com.xmankevin.lightspot.core.graph

import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.cleanup.FeedCacheCleanupGraph
import com.xmankevin.lightspot.data.cleanup.FeedCacheCleanupRuntime
import com.xmankevin.lightspot.data.cleanup.FeedCacheCleanupStores
import com.xmankevin.lightspot.util.cleanup.CacheCleanerGraph
import com.xmankevin.lightspot.util.cleanup.CacheCleanerRuntime

/*
 * 清理域（data/cleanup + util/cleanup）进程级 Graph 装配：Feed 缓存清理 / 磁盘缓存清理。
 */

internal fun bindFeedCacheCleanupRuntime(container: AppContainer) {
    FeedCacheCleanupGraph.runtime = FeedCacheCleanupRuntime(
        stores = FeedCacheCleanupStores(
            feedRepository = container.feedRepository,
            favoritesDataStore = container.favoritesDataStore,
            favoriteAutoSummaryDataStore = container.favoriteAutoSummaryDataStore,
            readLinksDataStore = container.readLinksDataStore,
            inboxTriageDataStore = container.inboxTriageDataStore,
            readLaterDataStore = container.readLaterDataStore,
            aiUserProfileDataStore = container.aiUserProfileDataStore,
            notInterestedDataStore = container.notInterestedDataStore,
            articleInsightDataStore = container.articleInsightDataStore,
            vectorStore = container.vectorStore,
            vectorizedLinksDataStore = container.vectorizedLinksDataStore,
            imageCacheRepository = container.imageCacheRepository,
            selectedSourceFilterDataStore = container.selectedSourceFilterDataStore,
        ),
        requestCancelAiInsightBatchFromCleanup = { container.cleanupCancel.requestCancelAiInsightBatchFromCleanup() },
        isPreVecSchedulerInitialized = { container.isPreVecSchedulerInitialized() },
        preVecSchedulerProvider = { container.preVecScheduler },
        clearFeedCacheWarmupAfterCleanup = { container.coldStartFeed.clearFeedCacheWarmupAfterCleanup() },
        markHomeFeedFiltersResetAfterCleanup = { container.coldStartFeed.markHomeFeedFiltersResetAfterCleanup() },
    )
}

internal fun bindCacheCleanerRuntime(container: AppContainer) {
    CacheCleanerGraph.runtime = CacheCleanerRuntime(
        favoritesDataStore = container.favoritesDataStore,
        favoriteAutoSummaryDataStore = container.favoriteAutoSummaryDataStore,
        readLaterDataStore = container.readLaterDataStore,
        readLinksDataStore = container.readLinksDataStore,
        feedRepository = container.feedRepository,
        semanticSearchHelper = container.semanticSearchHelper,
        vectorizedLinksDataStore = container.vectorizedLinksDataStore,
        inferenceTaskHistoryDataStore = container.inferenceTaskHistoryDataStore,
        articleDetailSnapshotRepository = container.articleDetailSnapshotRepository,
        inboxTriageDataStore = container.inboxTriageDataStore,
        articleInsightDataStore = container.articleInsightDataStore,
        podcastDataStore = container.podcastDataStore,
    )
}
