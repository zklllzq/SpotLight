package com.xmankevin.lightspot.core.graph

import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.article.ArticleWafUnlockGraph
import com.xmankevin.lightspot.data.article.ArticleWafUnlockRuntime
import com.xmankevin.lightspot.data.article.autocache.ArticleContentAutoCacheGraph
import com.xmankevin.lightspot.data.article.autocache.ArticleContentAutoCacheRuntime
import com.xmankevin.lightspot.data.llm.prevec.PreVecKeepAliveGraph
import com.xmankevin.lightspot.data.llm.prevec.PreVecRunModeGate

/*
 * 文章域（data/article）进程级 Graph 装配：WAF 解锁 / 正文自动缓存。
 */

internal fun bindArticleWafUnlockRuntime(container: AppContainer) {
    ArticleWafUnlockGraph.runtime = ArticleWafUnlockRuntime(
        appScope = container.appScope,
        appContext = container.appContext,
        articleContentEngineProvider = { container.articleContentEngine },
        feedRepositoryProvider = { container.feedRepository },
    )
}

internal fun bindArticleContentAutoCacheRuntime(container: AppContainer) {
    ArticleContentAutoCacheGraph.runtime = ArticleContentAutoCacheRuntime(
        appScope = container.appScope,
        uiPerformanceProtected = container.uiPerformanceProtected,
        appForeground = PreVecRunModeGate.appForeground,
        resourcePressureState = container.resourcePressureState,
        articleAutoCacheSettingsDataStore = container.articleAutoCacheSettingsDataStore,
        imageCacheCoordinator = container.imageCacheCoordinator,
        isArticleOpenForPreVectorization = { PreVecKeepAliveGraph.require().isArticleOpenForPreVectorization() },
        imageCacheRepository = container.imageCacheRepository,
        feedRepositoryProvider = { container.feedRepository },
        articleContentEngineProvider = { container.articleContentEngine },
        aiInsightBatchSchedulerProvider = { container.aiInsightBatchScheduler },
    )
}
