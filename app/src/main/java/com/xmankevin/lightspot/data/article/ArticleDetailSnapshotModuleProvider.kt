package com.xmankevin.lightspot.data.article
import android.content.Context
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.FeedCacheDataStore
import com.xmankevin.lightspot.data.prefs.NativeArticleDataStore
import com.xmankevin.lightspot.data.prefs.PodcastDataStore
import com.xmankevin.lightspot.data.prefs.ShowOriginalDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.json.Json

data class ArticleDetailSnapshotModule(
    val rebuildDeps: DefaultArticleDetailSnapshotRebuildDeps,
    val repository: ArticleDetailSnapshotRepository,
)

object ArticleDetailSnapshotModuleProvider {
    fun create(
        context: Context,
        json: Json,
        appScope: CoroutineScope,
        feedCacheStore: FeedCacheDataStore,
        showOriginalDataStore: ShowOriginalDataStore,
        favoritesDataStore: FavoritesDataStore,
        favoriteAutoSummaryDataStore: FavoriteAutoSummaryDataStore,
        podcastDataStore: PodcastDataStore,
        nativeArticleDataStore: NativeArticleDataStore,
        uiPerformanceProtected: () -> Boolean,
    ): ArticleDetailSnapshotModule {
        val rebuildDeps = DefaultArticleDetailSnapshotRebuildDeps(
            feedCacheStore = feedCacheStore,
            showOriginalDataStore = showOriginalDataStore,
            favoritesDataStore = favoritesDataStore,
            favoriteAutoSummaryDataStore = favoriteAutoSummaryDataStore,
            podcastDataStore = podcastDataStore,
            nativeArticleDataStore = nativeArticleDataStore,
            uiPerformanceProtected = uiPerformanceProtected,
        )
        val repository = ArticleDetailSnapshotRepository(
            context = context,
            json = json,
            deps = rebuildDeps,
            appScope = appScope,
        )
        return ArticleDetailSnapshotModule(
            rebuildDeps = rebuildDeps,
            repository = repository,
        )
    }
}
