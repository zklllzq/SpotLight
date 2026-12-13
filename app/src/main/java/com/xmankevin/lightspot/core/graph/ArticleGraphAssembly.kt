package com.xmankevin.lightspot.core.graph

import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotModule
import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotModuleProvider
import com.xmankevin.lightspot.data.article.pdf.PdfArticleRepository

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

/** 文章域装配：PDF 原件与译本仓库；只依赖应用上下文，首次打开 PDF 或读收藏原件时创建。 */
internal fun assemblePdfArticleRepository(container: AppContainer): PdfArticleRepository =
    PdfArticleRepository(container.appContext)
