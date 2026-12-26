package com.xmankevin.lightspot.data.llm.prevec

import android.util.Log
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.data.llm.orchestration.BackgroundPreVectorizationHistoryWriter
import com.xmankevin.lightspot.data.llm.orchestration.BackgroundPreVecLane
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationState
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationStatus
import com.xmankevin.lightspot.data.llm.orchestration.DeferredBackgroundWorkResume
import com.xmankevin.lightspot.data.llm.inference.InferenceThermalGovernor
import com.xmankevin.lightspot.data.llm.orchestration.laneState
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationTaskState
import com.xmankevin.lightspot.data.llm.orchestration.InferenceTaskExecutionLogCapture
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.prevec.NotInterestedVectorRepository
import com.xmankevin.lightspot.data.llm.prevec.PreVectorizationPreparingStallContext
import com.xmankevin.lightspot.data.llm.prevec.formatPreVectorizationPreparingStallLog
import com.xmankevin.lightspot.data.llm.prevec.hasCloudSummaryQueuedForDiagnostics
import com.xmankevin.lightspot.data.llm.isBackgroundPreVectorizationMainLaneNotRunning
import com.xmankevin.lightspot.data.llm.PREVEC_EMBEDDING_DEFER_PAUSED_REASON
import com.xmankevin.lightspot.data.llm.isPreVectorizationEmbeddingDeferPausedReason
import com.xmankevin.lightspot.data.llm.prevec.isPreVectorizationPreparingNotificationSubstate
import com.xmankevin.lightspot.data.llm.preVectorizationCardLabelsFromConfiguredMode
import com.xmankevin.lightspot.data.llm.resolvePreVectorizationNotificationLane
import com.xmankevin.lightspot.data.llm.shouldCancelPreVectorizationNativeFirstProgressStall
import com.xmankevin.lightspot.data.llm.shouldFirePreVectorizationWatchdog
import com.xmankevin.lightspot.data.llm.prevec.shouldLogPreVectorizationPreparingStall
import com.xmankevin.lightspot.data.llm.shouldSkipPreVectorizationWatchdogDuringNativeWork
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.util.time.parsePubDateForLabelWithFallback
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.onTimeout
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicLong

/**
 * 按用户档位解析后端计划（OpenCL / CPU）并加载 Embedding（产品目标 1/4 统一入口）：
 * 120s 超时；互斥忙标可重试 defer 暂停；超时/失败即判车道 Failed 报原因（不再静默循环）。
 * @return true 加载成功可 encode；false 让调用方结束本批（车道状态已按失败类型标记或属可重试 defer）。
 */
internal suspend fun PreVecScheduler.ensureEmbeddingForPreVectorization(lane: PreVecLane): Boolean {
    if (PreVecRunModeGate.isPaused()) {
        Log.i(PREVEC_TAG, "ensureEmbeddingForPreVectorization: skip paused-interactive")
        return false
    }
    if (!awaitEmbeddingMutexForPreVectorization("pre-load")) {
        Log.i(PREVEC_TAG, "ensureEmbeddingForPreVectorization: mutex timeout defer lane=$lane")
        markPreVecLaneDeferPaused(lane)
        return false
    }
    val modeSetting = stores.onDeviceLlmDataStore.embeddingBackendMode.first()
    val plan = EmbeddingBackendPolicy.resolve(
        modeSetting,
        openClSupported = stores.onDeviceLlmDataStore.getOpenClSupported(),
        hexagonSupported = stores.onDeviceLlmDataStore.getHexagonSupported(),
    )
    cachedEmbeddingPlanFront = plan.order.firstOrNull()
    val loadedBackend = com.xmankevin.lightspot.native.MnnEmbeddingNative.getEmbeddingBackend()
    val profile = PreVecExecutionProfile.forMode(
        PreVecRunModeGate.mode.value,
        embeddingOnHexagon = embeddingUsesHexagonHostProfile(loadedBackend, plan.order.firstOrNull()),
    )
    val result = withTimeoutOrNull(PreVecTimeouts.EMBEDDING_LOAD_TIMEOUT_MS) {
        stores.llmTaskRouter.ensureEmbeddingLoadedForPreVectorization(plan, profile)
    }
    if (result == LlmTaskRouter.PreVecEmbeddingLoadResult.SUCCESS) {
        refreshPreVectorizationBackendLabels(lane)
        return true
    }
    if (result == LlmTaskRouter.PreVecEmbeddingLoadResult.DEFER) {
        Log.i(PREVEC_TAG, "ensureEmbeddingForPreVectorization: router defer lane=$lane plan=${plan.order}")
        markPreVecLaneDeferPaused(lane)
        return false
    }
    Log.e(PREVEC_TAG, "ensureEmbeddingForPreVectorization: 加载失败/超时 lane=$lane plan=${plan.order}")
    markPreVecLaneFailed(
        lane,
        "Embedding 模型加载失败或超时，已停止本轮预向量化；可更改向量化后端设置或重启应用后重试",
    )
    return false
}
