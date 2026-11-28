package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.core.startup.FeedCacheWarmupCoordinator
import com.xmankevin.lightspot.data.llm.prevec.PreVecScheduler
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.NotInterestedDataStore
import com.xmankevin.lightspot.data.prefs.NotInterestedFeedItemSnapshotStore
import com.xmankevin.lightspot.data.prefs.NotInterestedVectorPendingDataStore
import com.xmankevin.lightspot.data.prefs.SelectedSourceFilterDataStore
import com.xmankevin.lightspot.data.prefs.VectorizedLinksDataStore
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/** 首页 Feed / 预向量化 / 不感兴趣 的注入面，不是商店袋。 */
class HomeFeedCoordinator(
    val feedRepository: FeedRepository,
    val selectedSourceFilterDataStore: SelectedSourceFilterDataStore,
    val preVecScheduler: PreVecScheduler,
    val feedCacheWarmupMeta: StateFlow<FeedCacheWarmupCoordinator.WarmupMeta>,
    val vectorizedLinksDataStore: VectorizedLinksDataStore,
    val getFeedCacheForUi: suspend () -> List<FeedItem>,
    val preVectorizationForegroundResume: SharedFlow<Unit>,
    val notInterestedDataStore: NotInterestedDataStore,
    val notInterestedFeedItemSnapshotStore: NotInterestedFeedItemSnapshotStore,
    val notInterestedVectorPendingDataStore: NotInterestedVectorPendingDataStore,
    val isCpuResidencyEffective: () -> Boolean = { false },
) {
    fun triggerIncremental() = preVecScheduler.triggerIncremental()

    fun triggerAfterFavoriteSummary(links: Set<String> = emptySet()) =
        preVecScheduler.triggerAfterFavoriteSummary(links)

    fun scheduleForItems(items: List<FeedItem>) = preVecScheduler.scheduleForItems(items)

    suspend fun getCachedItemByLink(link: String) = feedRepository.getCachedItemByLink(link)

    suspend fun recoverNotInterestedFeedItemsForPreVectorization(links: Set<String>) =
        feedRepository.recoverNotInterestedFeedItemsForPreVectorization(links)

    fun registerNiPreVectorizationPriority(link: String, item: FeedItem) =
        preVecScheduler.registerNiPreVectorizationPriority(link, item)

    fun scheduleForNotInterestedItems(items: List<FeedItem>) =
        preVecScheduler.scheduleForNotInterestedItems(items)

    suspend fun ensureNiAwaitingPreVectorizationScheduled(reason: String) =
        preVecScheduler.ensureNiAwaitingPreVectorizationScheduled(reason)

    suspend fun markNotInterestedConsolidationPending(): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("HomeFeedCoordinator.markNotInterestedConsolidationPending") {
        notInterestedVectorPendingDataStore.setPendingConsolidation(true)
        preVecScheduler.refreshNotInterestedConsolidationUi()
        preVecScheduler.wakeNotInterestedConsolidation()
    }
}
