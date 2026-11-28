package com.xmankevin.lightspot.data.insight.article
import com.xmankevin.lightspot.data.llm.AiCapabilityRunners
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.InboxTriageDataStore
import com.xmankevin.lightspot.data.prefs.TopicClassificationDataStore
import com.xmankevin.lightspot.data.source.FeedRepository

internal object ArticleInsightRepositoryGraph {
    @Volatile
    var runtime: ArticleInsightRepositoryRuntime? = null

    fun require(): ArticleInsightRepositoryRuntime =
        checkNotNull(runtime) { "ArticleInsightRepositoryGraph 尚未装配" }
}

class ArticleInsightRepositoryRuntime(
    private val llmTaskRouterProvider: () -> LlmTaskRouter,
    private val feedRepositoryProvider: () -> FeedRepository,
    private val aiRunnersProvider: () -> AiCapabilityRunners,
    val topicClassificationDataStore: TopicClassificationDataStore,
    val favoritesDataStore: FavoritesDataStore,
    val favoriteAutoSummaryDataStore: FavoriteAutoSummaryDataStore,
    val inboxTriageDataStore: InboxTriageDataStore,
) {
    val llmTaskRouter get() = llmTaskRouterProvider()
    val feedRepository get() = feedRepositoryProvider()
    val aiRunners get() = aiRunnersProvider()
}
