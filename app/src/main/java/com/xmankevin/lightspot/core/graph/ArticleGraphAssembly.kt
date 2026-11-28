package com.xmankevin.lightspot.core.graph

import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotModule
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotModuleProvider

/** 文章域装配：文章详情快照模块（重建依赖 + 仓库）；须在 feedCacheStore / 各 DataStore 赋值之后、`feedRepository` 之前调用。 */
internal fun assembleArticleDetailSnapshotModule(container: AppContainer): ArticleDetailSnapshotModule =
    ArticleDetailSnapshotModuleProvider.create(
        context = container.appContext,
        json = container.appJson,
        appScope = container.appScope,
        feedCacheStore = container.feedCacheStore,
        showOriginalDataStore = container.showOriginalDataStore,
        favoritesDataStore = container.favoritesDataStore,
        favoriteAutoSummaryDataStore = container.favoriteAutoSummaryDataStore,
        podcastDataStore = container.podcastDataStore,
        nativeArticleDataStore = container.nativeArticleDataStore,
        uiPerformanceProtected = { container.uiPerformanceProtected.value },
    )
