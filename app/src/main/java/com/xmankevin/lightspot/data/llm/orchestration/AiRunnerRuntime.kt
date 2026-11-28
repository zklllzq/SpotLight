package com.xmankevin.lightspot.data.llm.orchestration
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.InboxTriageDataStore
import com.xmankevin.lightspot.data.prefs.NotInterestedDataStore
import com.xmankevin.lightspot.data.prefs.TopicClassificationDataStore
import com.xmankevin.lightspot.data.source.FeedRepository
import kotlinx.coroutines.flow.StateFlow

import com.xmankevin.lightspot.data.llm.OnDeviceTaskQueue
import com.xmankevin.lightspot.data.llm.aiprofile.AiProfileScheduler
import com.xmankevin.lightspot.data.llm.engine.LlmEngineAccess
import com.xmankevin.lightspot.data.llm.engine.ResourcePressureState
internal object AiRunnerGraph {
    @Volatile
    var runtime: AiRunnerRuntime? = null

    fun require(): AiRunnerRuntime =
        checkNotNull(runtime) { "AiRunnerGraph 尚未装配" }
}

class AiRunnerRuntime(
    val topicClassificationDataStore: TopicClassificationDataStore,
    val inboxTriageDataStore: InboxTriageDataStore,
    val notInterestedDataStore: NotInterestedDataStore,
    val favoritesDataStore: FavoritesDataStore,
    val favoriteAutoSummaryDataStore: FavoriteAutoSummaryDataStore,
    val resourcePressureState: StateFlow<ResourcePressureState>,
    /** Runner 访问端侧引擎运行时（dataStore / engine / manager / 进度上报 / 计数器）的唯一入口。 */
    val engineAccess: LlmEngineAccess,
    val consumeTranslationLowMemoryFallback: () -> Boolean,
    val isAiProfileSchedulerInitialized: () -> Boolean,
    private val onDeviceTaskQueueProvider: () -> OnDeviceTaskQueue,
    private val feedRepositoryProvider: () -> FeedRepository,
    private val aiProfileSchedulerProvider: () -> AiProfileScheduler,
) {
    val onDeviceTaskQueue get() = onDeviceTaskQueueProvider()
    val feedRepository get() = feedRepositoryProvider()
    val aiProfileScheduler get() = aiProfileSchedulerProvider()
}
