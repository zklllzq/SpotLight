package com.xmankevin.lightspot.data.llm.orchestration
import com.xmankevin.lightspot.data.llm.prevec.PreVecScheduler
import com.xmankevin.lightspot.data.prefs.ArticleInsightDataStore
import com.xmankevin.lightspot.data.prefs.InboxTriageDataStore
import com.xmankevin.lightspot.data.prefs.InferenceTaskHistoryDataStore
import kotlinx.coroutines.CoroutineScope

import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.aiprofile.AiProfileScheduler
internal object ForegroundWorkResumeGraph {
    @Volatile
    var runtime: ForegroundWorkResumeRuntime? = null

    fun require(): ForegroundWorkResumeRuntime =
        checkNotNull(runtime) { "ForegroundWorkResumeGraph 尚未装配" }
}

class ForegroundWorkResumeRuntime(
    val appScope: CoroutineScope,
    val inboxTriageDataStore: InboxTriageDataStore,
    val articleInsightDataStore: ArticleInsightDataStore,
    val inferenceTaskCoordinator: InferenceTaskCoordinator,
    val llmTaskRouter: LlmTaskRouter,
    val aiProfileScheduler: AiProfileScheduler,
    val isAiProfileSchedulerInitialized: () -> Boolean,
    val isInferenceTaskCoordinatorInitialized: () -> Boolean,
    val isLlmTaskRouterInitialized: () -> Boolean,
    val resumeAiProfilePendingIfAny: () -> Unit,
    val requestCancelAiProfileFromCleanup: suspend () -> Unit,
    val inferenceTaskHistoryDataStore: InferenceTaskHistoryDataStore,
    val isOnDeviceTaskQueueInitialized: () -> Boolean,
    val isPreVecSchedulerInitialized: () -> Boolean,
    private val preVecSchedulerProvider: () -> PreVecScheduler,
) {
    val preVecScheduler get() = preVecSchedulerProvider()
}
