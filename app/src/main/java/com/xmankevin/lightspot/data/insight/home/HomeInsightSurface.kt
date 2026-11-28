package com.xmankevin.lightspot.data.insight.home
import com.xmankevin.lightspot.data.insight.topic.TopicCoordinator
import com.xmankevin.lightspot.data.llm.orchestration.AiInsightBatchScheduler
import com.xmankevin.lightspot.data.llm.aiprofile.AiProfileScheduler
import com.xmankevin.lightspot.data.llm.orchestration.HomeForegroundSchedulingContextBridge
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.AiProfileDailyGateDataStore
import com.xmankevin.lightspot.data.prefs.AiUserProfileDataStore
import com.xmankevin.lightspot.data.prefs.AnomalyDismissStore
import com.xmankevin.lightspot.data.prefs.ArticleInsightDataStore
import com.xmankevin.lightspot.data.prefs.QuestionBoxDataStore
import com.xmankevin.lightspot.data.prefs.TopicClassificationDataStore

import com.xmankevin.lightspot.data.insight.anomaly.AnomalyWebEnricher
import com.xmankevin.lightspot.data.insight.article.ArticleInsightRepository
import com.xmankevin.lightspot.data.insight.profile.AiProfileReadingFactsWriter
import com.xmankevin.lightspot.data.insight.store.QuestionBoxEntry
/** 首页主题 / 速览 / 画像 / 提问箱，不是商店袋。 */
class HomeInsightSurface(
    val topicClassificationDataStore: TopicClassificationDataStore,
    val articleInsightDataStore: ArticleInsightDataStore,
    val articleInsightRepository: ArticleInsightRepository,
    val aiInsightBatchScheduler: AiInsightBatchScheduler,
    val questionBoxDataStore: QuestionBoxDataStore,
    val homeForegroundSchedulingContextBridge: HomeForegroundSchedulingContextBridge,
    val aiUserProfileDataStore: AiUserProfileDataStore,
    val aiProfileDailyGateDataStore: AiProfileDailyGateDataStore,
    val aiProfileScheduler: AiProfileScheduler,
    val isAiProfileSchedulerInitialized: () -> Boolean,
    val aiProfileReadingFactsWriter: AiProfileReadingFactsWriter,
    val anomalyDismissStore: AnomalyDismissStore,
    val anomalyWebEnricher: AnomalyWebEnricher,
    val topicCoordinator: TopicCoordinator,
) {
    suspend fun getArticleInsight(link: String) = articleInsightDataStore.get(link)

    fun observeArticleInsight(link: String) = articleInsightDataStore.observe(link)

    suspend fun getArticleInsightBatch(links: Collection<String>) = articleInsightDataStore.getBatch(links)

    val articleInsightsAll = articleInsightDataStore.allEntriesFlow

    suspend fun getTagToTopic() = topicClassificationDataStore.getTagToTopic()

    suspend fun getCustomTopics() = topicClassificationDataStore.getCustomTopics()

    suspend fun upsertQuestionBoxEntry(entry: QuestionBoxEntry) = questionBoxDataStore.upsert(entry)

    fun updateTriageSkipLinks(links: Set<String>) = aiInsightBatchScheduler.updateTriageSkipLinks(links)

    fun scheduleInsightsForFeedItems(items: List<FeedItem>) =
        aiInsightBatchScheduler.scheduleForFeedItems(items)

    fun unregisterSchedulingBridge() = homeForegroundSchedulingContextBridge.unregister()
}
