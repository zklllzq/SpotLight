package com.xmankevin.lightspot.core.graph

import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.data.insight.article.ArticleInsightRepositoryGraph
import com.xmankevin.lightspot.data.insight.article.ArticleInsightRepositoryRuntime
import com.xmankevin.lightspot.data.insight.profile.ReadingInsightCentroidCoordinator
import com.xmankevin.lightspot.data.insight.profile.ReadingInsightMatchStores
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
    container.processLifecycleCoordinator.startReadingInsightCentroids(
        gate = container.startupGate,
        centroids = ReadingInsightCentroidCoordinator(
            profileStore = container.aiUserProfileDataStore,
            stores = readingInsightMatchStores(container),
        ),
    )
}

/** 阅读洞察匹配要读的库；画像任务、对照平均、书房和习惯页都从这里取。 */
internal fun readingInsightMatchStores(container: AppContainer) = ReadingInsightMatchStores(
    favorites = container.favoritesDataStore,
    favoriteSummaries = container.favoriteAutoSummaryDataStore,
    topicClassification = container.topicClassificationDataStore,
    inboxTriage = container.inboxTriageDataStore,
    vectors = container.vectorStore,
)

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
