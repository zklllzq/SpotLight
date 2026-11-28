package com.xmankevin.lightspot.data.podcast.generation

import com.xmankevin.lightspot.data.article.ArticleContentEngine
import com.xmankevin.lightspot.data.llm.AiCapabilityRunners
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.engine.OnDeviceEmbedding
import com.xmankevin.lightspot.data.llm.OnDeviceTaskQueue
import com.xmankevin.lightspot.data.llm.prevec.VectorStore
import com.xmankevin.lightspot.data.prefs.DeepSeekDataStore
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.InboxTriageDataStore
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import com.xmankevin.lightspot.data.prefs.PodcastDataStore
import com.xmankevin.lightspot.data.prefs.PodcastSettingsDataStore
import com.xmankevin.lightspot.data.prefs.VolcEngineTtsDataStore
import com.xmankevin.lightspot.data.source.FeedRepository

data class PodcastServiceStores(
    val podcastDataStore: PodcastDataStore,
    val podcastSettingsDataStore: PodcastSettingsDataStore,
    val volcEngineTtsDataStore: VolcEngineTtsDataStore,
    val onDeviceLlmDataStore: OnDeviceLlmDataStore,
    val deepSeekDataStore: DeepSeekDataStore,
    val inboxTriageDataStore: InboxTriageDataStore,
    val favoriteAutoSummaryDataStore: FavoriteAutoSummaryDataStore,
    val articleInsightDataStore: com.xmankevin.lightspot.data.prefs.ArticleInsightDataStore,
    val vectorStore: VectorStore,
)

class PodcastServiceRuntime(
    val stores: PodcastServiceStores,
    val inferenceTaskCoordinator: InferenceTaskCoordinator,
    val onDeviceEmbedding: OnDeviceEmbedding,
    private val llmTaskRouterProvider: () -> LlmTaskRouter,
    private val aiRunnersProvider: () -> AiCapabilityRunners,
    private val onDeviceTaskQueueProvider: () -> OnDeviceTaskQueue,
    private val feedRepositoryProvider: () -> FeedRepository,
    private val articleContentEngineProvider: () -> ArticleContentEngine,
    val requestArticleDetailSnapshotRebuild: (String) -> Unit,
    val onArticlePodcastSaved: suspend (String, String, String) -> Unit = { _, _, _ -> },
) {
    val llmTaskRouter get() = llmTaskRouterProvider()
    val aiRunners get() = aiRunnersProvider()
    val onDeviceTaskQueue get() = onDeviceTaskQueueProvider()
    val feedRepository get() = feedRepositoryProvider()
    val articleContentEngine get() = articleContentEngineProvider()
}
