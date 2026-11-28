package com.xmankevin.lightspot.data.cleanup

import com.xmankevin.lightspot.data.llm.prevec.VectorStore
import com.xmankevin.lightspot.data.llm.prevec.PreVecScheduler
import com.xmankevin.lightspot.data.prefs.AiUserProfileDataStore
import com.xmankevin.lightspot.data.prefs.ArticleInsightDataStore
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.InboxTriageDataStore
import com.xmankevin.lightspot.data.prefs.NotInterestedDataStore
import com.xmankevin.lightspot.data.prefs.ReadLaterDataStore
import com.xmankevin.lightspot.data.prefs.ReadLinksDataStore
import com.xmankevin.lightspot.data.prefs.SelectedSourceFilterDataStore
import com.xmankevin.lightspot.data.prefs.VectorizedLinksDataStore
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.data.image.ImageCacheRepository
internal object FeedCacheCleanupGraph {
    @Volatile
    var runtime: FeedCacheCleanupRuntime? = null

    fun require(): FeedCacheCleanupRuntime =
        checkNotNull(runtime) { "FeedCacheCleanupGraph 尚未装配" }
}

data class FeedCacheCleanupStores(
    val feedRepository: FeedRepository,
    val favoritesDataStore: FavoritesDataStore,
    val favoriteAutoSummaryDataStore: FavoriteAutoSummaryDataStore,
    val readLinksDataStore: ReadLinksDataStore,
    val inboxTriageDataStore: InboxTriageDataStore,
    val readLaterDataStore: ReadLaterDataStore,
    val aiUserProfileDataStore: AiUserProfileDataStore,
    val notInterestedDataStore: NotInterestedDataStore,
    val articleInsightDataStore: ArticleInsightDataStore,
    val vectorStore: VectorStore,
    val vectorizedLinksDataStore: VectorizedLinksDataStore,
    val imageCacheRepository: ImageCacheRepository,
    val selectedSourceFilterDataStore: SelectedSourceFilterDataStore,
)

class FeedCacheCleanupRuntime(
    val stores: FeedCacheCleanupStores,
    val requestCancelAiInsightBatchFromCleanup: suspend () -> Unit,
    val isPreVecSchedulerInitialized: () -> Boolean,
    private val preVecSchedulerProvider: () -> PreVecScheduler,
    val clearFeedCacheWarmupAfterCleanup: () -> Unit,
    val markHomeFeedFiltersResetAfterCleanup: () -> Unit,
) {
    val preVecScheduler get() = preVecSchedulerProvider()
}
