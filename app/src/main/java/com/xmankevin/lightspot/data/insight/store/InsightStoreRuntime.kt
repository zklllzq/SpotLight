package com.xmankevin.lightspot.data.insight.store
import com.xmankevin.lightspot.data.llm.prevec.VectorStore
import com.xmankevin.lightspot.data.prefs.AiUserProfileDataStore
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.NotInterestedDataStore
import com.xmankevin.lightspot.data.prefs.NotInterestedFeedItemSnapshotStore
import com.xmankevin.lightspot.data.prefs.TopicClassificationDataStore
import com.xmankevin.lightspot.data.source.FeedRepository

internal object InsightStoreGraph {
    @Volatile
    var runtime: InsightStoreRuntime? = null

    fun require(): InsightStoreRuntime =
        checkNotNull(runtime) { "InsightStoreGraph 尚未装配" }
}

class InsightStoreRuntime(
    val aiUserProfileDataStore: AiUserProfileDataStore,
    val topicClassificationDataStore: TopicClassificationDataStore,
    val notInterestedDataStore: NotInterestedDataStore,
    val vectorStore: VectorStore,
    val notInterestedVectorStore: VectorStore,
    val favoritesDataStore: FavoritesDataStore,
    val favoriteAutoSummaryDataStore: FavoriteAutoSummaryDataStore,
    val notInterestedFeedItemSnapshotStore: NotInterestedFeedItemSnapshotStore,
    private val feedRepositoryProvider: () -> FeedRepository,
) {
    val feedRepository get() = feedRepositoryProvider()
}
