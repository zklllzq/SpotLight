package com.xmankevin.lightspot.data.source

import android.content.Context
import com.xmankevin.lightspot.data.article.ArticleContentEngine
import com.xmankevin.lightspot.data.prefs.ArticleInsightDataStore
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.InferenceTaskHistoryDataStore
import com.xmankevin.lightspot.data.prefs.NotInterestedDataStore
import com.xmankevin.lightspot.data.prefs.NotInterestedFeedItemSnapshotStore
import com.xmankevin.lightspot.data.prefs.PodcastDataStore

class FeedRepositoryRuntime(
    val notInterestedDataStore: NotInterestedDataStore,
    val articleInsightDataStore: ArticleInsightDataStore,
    val favoriteAutoSummaryDataStore: FavoriteAutoSummaryDataStore,
    val inferenceTaskHistoryDataStore: InferenceTaskHistoryDataStore,
    val podcastDataStore: PodcastDataStore,
    val appContext: Context,
    val notInterestedFeedItemSnapshotStore: NotInterestedFeedItemSnapshotStore,
    private val articleContentEngineProvider: () -> ArticleContentEngine,
) {
    val articleContentEngine get() = articleContentEngineProvider()
}
