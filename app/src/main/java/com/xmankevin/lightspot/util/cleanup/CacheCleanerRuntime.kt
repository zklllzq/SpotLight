package com.xmankevin.lightspot.util.cleanup
import com.xmankevin.lightspot.data.llm.aisearch.SemanticSearchHelper
import com.xmankevin.lightspot.data.prefs.ArticleInsightDataStore
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.InboxTriageDataStore
import com.xmankevin.lightspot.data.prefs.InferenceTaskHistoryDataStore
import com.xmankevin.lightspot.data.prefs.PodcastDataStore
import com.xmankevin.lightspot.data.prefs.ReadLaterDataStore
import com.xmankevin.lightspot.data.prefs.ReadLinksDataStore
import com.xmankevin.lightspot.data.prefs.VectorizedLinksDataStore
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRepository
import com.xmankevin.lightspot.data.source.FeedRepository

internal object CacheCleanerGraph {
    @Volatile
    var runtime: CacheCleanerRuntime? = null

    fun require(): CacheCleanerRuntime =
        checkNotNull(runtime) { "CacheCleanerGraph 尚未装配" }
}

class CacheCleanerRuntime(
    val favoritesDataStore: FavoritesDataStore,
    val favoriteAutoSummaryDataStore: FavoriteAutoSummaryDataStore,
    val readLaterDataStore: ReadLaterDataStore,
    val readLinksDataStore: ReadLinksDataStore,
    val feedRepository: FeedRepository,
    val semanticSearchHelper: SemanticSearchHelper,
    val vectorizedLinksDataStore: VectorizedLinksDataStore,
    val inferenceTaskHistoryDataStore: InferenceTaskHistoryDataStore,
    val articleDetailSnapshotRepository: ArticleDetailSnapshotRepository,
    val inboxTriageDataStore: InboxTriageDataStore,
    val articleInsightDataStore: ArticleInsightDataStore,
    val podcastDataStore: PodcastDataStore,
)
