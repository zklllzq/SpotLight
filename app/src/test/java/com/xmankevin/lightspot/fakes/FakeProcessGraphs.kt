package com.xmankevin.lightspot.fakes

import com.xmankevin.lightspot.data.article.ArticleWafUnlockGraph
import com.xmankevin.lightspot.data.article.autocache.ArticleContentAutoCacheGraph
import com.xmankevin.lightspot.data.cleanup.FeedCacheCleanupGraph
import com.xmankevin.lightspot.data.insight.article.ArticleInsightRepositoryGraph
import com.xmankevin.lightspot.data.insight.store.InsightStoreGraph
import com.xmankevin.lightspot.data.llm.aiprofile.AiProfileGraph
import com.xmankevin.lightspot.data.llm.orchestration.AiInsightBatchGraph
import com.xmankevin.lightspot.data.llm.orchestration.AiRunnerGraph
import com.xmankevin.lightspot.data.llm.orchestration.EmbeddingAccessGraph
import com.xmankevin.lightspot.data.llm.orchestration.ForegroundCapabilityGraph
import com.xmankevin.lightspot.data.llm.orchestration.ForegroundWorkResumeGraph
import com.xmankevin.lightspot.data.llm.orchestration.ForegroundWorkResumeRuntime
import com.xmankevin.lightspot.data.llm.orchestration.InferenceExecutionGraph
import com.xmankevin.lightspot.data.llm.orchestration.InferenceQueueBindingsGraph
import com.xmankevin.lightspot.data.llm.orchestration.PreVecHistoryWriterGraph
import com.xmankevin.lightspot.data.llm.orchestration.ProcessHooksGraph
import com.xmankevin.lightspot.data.llm.prevec.PreVecGraph
import com.xmankevin.lightspot.service.PodcastPlaybackGraph
import com.xmankevin.lightspot.util.cleanup.CacheCleanerGraph
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * 单测装配进程级 `XxxGraph.runtime`，避免 [HomeFeedViewModel] / Coordinator 构造时
 * `ForegroundWorkResumeGraph.require()` 等未装配崩溃。
 * 不替代真机；只给行为驱动 Characterization 提供最小 Graph 沙箱。
 */
object FakeProcessGraphs {
    private val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

    fun installMinimal() {
        ForegroundWorkResumeGraph.runtime = ForegroundWorkResumeRuntime(
            appScope = testScope,
            inboxTriageDataStore = mockk(relaxed = true),
            articleInsightDataStore = mockk(relaxed = true),
            inferenceTaskCoordinator = mockk(relaxed = true),
            llmTaskRouter = mockk(relaxed = true),
            aiProfileScheduler = mockk(relaxed = true),
            isAiProfileSchedulerInitialized = { false },
            isInferenceTaskCoordinatorInitialized = { true },
            isLlmTaskRouterInitialized = { true },
            resumeAiProfilePendingIfAny = {},
            requestCancelAiProfileFromCleanup = {},
            inferenceTaskHistoryDataStore = mockk(relaxed = true),
            isOnDeviceTaskQueueInitialized = { false },
            isPreVecSchedulerInitialized = { false },
            preVecSchedulerProvider = { mockk(relaxed = true) },
        )
        FeedCacheCleanupGraph.runtime = mockk(relaxed = true)
        ArticleContentAutoCacheGraph.runtime = mockk(relaxed = true)
        ArticleWafUnlockGraph.runtime = mockk(relaxed = true)
        InsightStoreGraph.runtime = mockk(relaxed = true)
        ArticleInsightRepositoryGraph.runtime = mockk(relaxed = true)
        CacheCleanerGraph.runtime = mockk(relaxed = true)
        AiProfileGraph.runtime = mockk(relaxed = true)
        PodcastPlaybackGraph.runtime = mockk(relaxed = true)
        PreVecGraph.runtime = mockk(relaxed = true)
        PreVecHistoryWriterGraph.runtime = mockk(relaxed = true)
        InferenceExecutionGraph.runtime = mockk(relaxed = true)
        EmbeddingAccessGraph.runtime = mockk(relaxed = true)
        AiInsightBatchGraph.runtime = mockk(relaxed = true)
        ForegroundCapabilityGraph.runtime = mockk(relaxed = true)
        InferenceQueueBindingsGraph.runtime = mockk(relaxed = true)
        AiRunnerGraph.runtime = mockk(relaxed = true)
        ProcessHooksGraph.runtime = mockk(relaxed = true)
    }

    fun clear() {
        ForegroundWorkResumeGraph.runtime = null
        FeedCacheCleanupGraph.runtime = null
        ArticleContentAutoCacheGraph.runtime = null
        ArticleWafUnlockGraph.runtime = null
        InsightStoreGraph.runtime = null
        ArticleInsightRepositoryGraph.runtime = null
        CacheCleanerGraph.runtime = null
        AiProfileGraph.runtime = null
        PodcastPlaybackGraph.runtime = null
        PreVecGraph.runtime = null
        PreVecHistoryWriterGraph.runtime = null
        InferenceExecutionGraph.runtime = null
        EmbeddingAccessGraph.runtime = null
        AiInsightBatchGraph.runtime = null
        ForegroundCapabilityGraph.runtime = null
        InferenceQueueBindingsGraph.runtime = null
        AiRunnerGraph.runtime = null
        ProcessHooksGraph.runtime = null
    }
}
