package com.xmankevin.lightspot.core.graph

import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.insight.article.ArticleInsightRepositoryGraph
import com.xmankevin.lightspot.data.insight.article.ArticleInsightRepositoryRuntime
import com.xmankevin.lightspot.data.insight.store.InsightStoreGraph
import com.xmankevin.lightspot.data.insight.store.InsightStoreRuntime

/*
 * 洞察域（data/insight）进程级 Graph 装配：洞察存储 / 文章洞察仓库。
 */

internal fun bindInsightStoreRuntime(container: AppContainer) {
    InsightStoreGraph.runtime = InsightStoreRuntime(
        aiUserProfileDataStore = container.aiUserProfileDataStore,
        topicClassificationDataStore = container.topicClassificationDataStore,
        notInterestedDataStore = container.notInterestedDataStore,
        vectorStore = container.vectorStore,
        notInterestedVectorStore = container.notInterestedVectorStore,
        favoritesDataStore = container.favoritesDataStore,
        favoriteAutoSummaryDataStore = container.favoriteAutoSummaryDataStore,
        notInterestedFeedItemSnapshotStore = container.notInterestedFeedItemSnapshotStore,
        feedRepositoryProvider = { container.feedRepository },
    )
}

internal fun bindArticleInsightRepositoryRuntime(container: AppContainer): ArticleInsightRepositoryRuntime {
    val runtime = ArticleInsightRepositoryRuntime(
        llmTaskRouterProvider = { container.llmTaskRouter },
        feedRepositoryProvider = { container.feedRepository },
        aiRunnersProvider = { container.aiRunners },
        topicClassificationDataStore = container.topicClassificationDataStore,
        favoritesDataStore = container.favoritesDataStore,
        favoriteAutoSummaryDataStore = container.favoriteAutoSummaryDataStore,
        inboxTriageDataStore = container.inboxTriageDataStore,
    )
    ArticleInsightRepositoryGraph.runtime = runtime
    return runtime
}
