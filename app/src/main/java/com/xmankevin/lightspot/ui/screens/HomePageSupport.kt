package com.xmankevin.lightspot.ui.screens

import android.content.Context
import com.xmankevin.lightspot.core.startup.ColdStartInboxLayout
import com.xmankevin.lightspot.core.ui.UiPerformanceCoordinator
import com.xmankevin.lightspot.data.article.ArticleContentEngine
import com.xmankevin.lightspot.data.article.pdf.PdfArticleRepository
import com.xmankevin.lightspot.data.insight.store.ReadLaterEntry
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.DeepSeekDataStore
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.ImageCacheDataStore
import com.xmankevin.lightspot.data.prefs.InboxTriageDataStore
import com.xmankevin.lightspot.data.prefs.NativeArticleDataStore
import com.xmankevin.lightspot.data.prefs.PodcastDataStore
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.ReadLaterDataStore
import com.xmankevin.lightspot.data.prefs.ReadLinksDataStore
import com.xmankevin.lightspot.data.prefs.SearchHistoryDataStore
import com.xmankevin.lightspot.data.prefs.ShowOriginalDataStore
import com.xmankevin.lightspot.data.prefs.ShowOriginalTitleInListDataStore
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/** 首页收藏 / 稍后读 / 原文（含 PDF 原件与译本）/ 播客，真实读写方法，不是商店袋。 */
class HomeLibrarySupport(
    val favoritesDataStore: FavoritesDataStore,
    val favoriteAutoSummaryDataStore: FavoriteAutoSummaryDataStore,
    val readLaterDataStore: ReadLaterDataStore,
    val deepSeekDataStore: DeepSeekDataStore,
    val showOriginalDataStore: ShowOriginalDataStore,
    val showOriginalTitleInListDataStore: ShowOriginalTitleInListDataStore,
    val searchHistoryDataStore: SearchHistoryDataStore,
    val readLinksDataStore: ReadLinksDataStore,
    val imageCacheDataStore: ImageCacheDataStore,
    val podcastDataStore: PodcastDataStore,
    val pdfArticleRepository: PdfArticleRepository,
    val generatePodcast: suspend (PodcastEntry) -> Unit,
) {
    suspend fun addOrUpdateReadLaterEntry(entry: ReadLaterEntry) = readLaterDataStore.addOrUpdate(entry)
}

/** 首页文章引擎 / 进程门控 / 翻译刷新。 */
class HomeProcessSupport(
    val nativeArticleDataStore: NativeArticleDataStore,
    val articleContentEngine: ArticleContentEngine,
    val articleDetailSnapshotRepository: ArticleDetailSnapshotRepository,
    val inboxTriageDataStore: InboxTriageDataStore,
    val uiPerformanceProtected: StateFlow<Boolean>,
    val uiPerformanceCoordinator: UiPerformanceCoordinator,
    val translationCacheClearedEvents: SharedFlow<Unit>,
    val appContext: Context,
    val appScope: CoroutineScope,
    val appResumedFlow: SharedFlow<Unit>,
    val setArticleOpenForPreVectorization: (Boolean) -> Unit,
    val notifyTranslationCompletedForListRefresh: () -> Unit,
    val persistColdStartFirstScreen: (List<FeedItem>) -> Unit = {},
    val persistDisplayedHomeSnapshot: (List<FeedItem>, ColdStartInboxLayout) -> Unit = { _, _ -> },
    val consumeHomeFeedFiltersResetAfterCleanup: () -> Boolean = { false },
) {
    suspend fun isNativeArticleEnabled(): Boolean = nativeArticleDataStore.isNativeArticleEnabled()

    suspend fun mergeAndPersistFullTextIfBetter(
        link: String,
        title: String,
        currentBlocks: List<ArticleBlock>,
    ) = articleContentEngine.mergeAndPersistFullTextIfBetter(link, title, currentBlocks)

    fun notifyTranslationCompleted() = notifyTranslationCompletedForListRefresh()

    fun setArticleOpen(open: Boolean) = setArticleOpenForPreVectorization(open)
}
