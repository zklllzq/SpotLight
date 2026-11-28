package com.xmankevin.lightspot.data.llm.orchestration
import com.xmankevin.lightspot.data.prefs.ArticleInsightDataStore
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.InboxTriageDataStore
import kotlinx.coroutines.CoroutineScope

import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.OnDeviceTaskQueue
internal object AiInsightBatchGraph {
    @Volatile
    var runtime: AiInsightBatchSchedulerRuntime? = null

    fun require(): AiInsightBatchSchedulerRuntime =
        checkNotNull(runtime) { "AiInsightBatchGraph 尚未装配" }
}

class AiInsightBatchSchedulerRuntime(
    val appScope: CoroutineScope,
    val articleInsightDataStore: ArticleInsightDataStore,
    val onDeviceTaskQueue: OnDeviceTaskQueue,
    val llmTaskRouter: LlmTaskRouter,
    val favoritesDataStore: FavoritesDataStore,
    val inboxTriageDataStore: InboxTriageDataStore,
)
