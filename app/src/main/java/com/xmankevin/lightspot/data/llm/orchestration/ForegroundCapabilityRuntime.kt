package com.xmankevin.lightspot.data.llm.orchestration
import com.xmankevin.lightspot.data.insight.article.ArticleInsightRepository
import com.xmankevin.lightspot.data.prefs.InboxTriageDataStore

import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.OnDeviceTaskQueue
internal object ForegroundCapabilityGraph {
    @Volatile
    var runtime: ForegroundCapabilityRuntime? = null

    fun require(): ForegroundCapabilityRuntime =
        checkNotNull(runtime) { "ForegroundCapabilityGraph 尚未装配" }
}

class ForegroundCapabilityRuntime(
    private val coordinatorInit: () -> Boolean,
    private val coordinator: () -> InferenceTaskCoordinator,
    val inboxTriageDataStore: InboxTriageDataStore,
    val articleInsightRepository: ArticleInsightRepository,
    private val routerInit: () -> Boolean,
    private val router: () -> LlmTaskRouter,
    private val queueInit: () -> Boolean,
    private val queue: () -> OnDeviceTaskQueue,
) {
    fun isInferenceTaskCoordinatorInitialized(): Boolean = coordinatorInit()
    val inferenceTaskCoordinator: InferenceTaskCoordinator get() = coordinator()
    fun isLlmTaskRouterInitialized(): Boolean = routerInit()
    val llmTaskRouter: LlmTaskRouter get() = router()
    fun isOnDeviceTaskQueueInitialized(): Boolean = queueInit()
    val onDeviceTaskQueue: OnDeviceTaskQueue get() = queue()
}
