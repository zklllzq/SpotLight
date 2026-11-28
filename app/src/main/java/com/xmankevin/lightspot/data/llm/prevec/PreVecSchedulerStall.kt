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
import com.xmankevin.lightspot.native.MnnEmbeddingNative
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

/** Release 级：「准备中」超过阈值时打出 gate/mutex/Hans 可疑点。 */
internal fun PreVecScheduler.maybeLogPreVectorizationPreparingStall(nowMs: Long = System.currentTimeMillis()) {
    val lane = runtime.backgroundPreVectorizationState.value.resolvePreVectorizationNotificationLane()
        ?: run {
            preparingSinceMs = 0L
            return
        }
    val embeddingLoadActive = runtime.isPreVectorizationEmbeddingLoadActive()
    val encodeActive = runtime.isPreVectorizationEncodeActive()
    val gateWaitActive = runtime.isPreVectorizationGateWaitActive()
    val blockedByOnDevice = PreVecWorkBlockers.isBlockedByOnDeviceWork(
        includeAiSummary = true,
    )
    val isPreparing = isPreVectorizationPreparingNotificationSubstate(
        lane = lane,
        embeddingLoadActive = embeddingLoadActive,
        encodeActive = encodeActive,
        gateWaitActive = gateWaitActive,
        blockedByOnDevice = blockedByOnDevice,
    )
    if (!isPreparing) {
        preparingSinceMs = 0L
        return
    }
    if (preparingSinceMs <= 0L) preparingSinceMs = nowMs
    if (!shouldLogPreVectorizationPreparingStall(
            isPreparing = true,
            preparingSinceMs = preparingSinceMs,
            lastLogMs = lastPreparingStallLogMs,
            nowMs = nowMs,
        )
    ) {
        return
    }
    lastPreparingStallLogMs = nowMs
    val q = runtime.inferenceTaskCoordinator.queueState.value
    val encodeProgressAgeMs = if (lastPreVecEncodeProgressMs > 0L) {
        (nowMs - lastPreVecEncodeProgressMs).coerceAtLeast(0L)
    } else {
        -1L
    }
    val heartbeatAgeMs = if (lastSchedulerHeartbeatMs > 0L) {
        (nowMs - lastSchedulerHeartbeatMs).coerceAtLeast(0L)
    } else {
        -1L
    }
    val ctx = PreVectorizationPreparingStallContext(
        phase = diagnosticPhase,
        uiInteractive = PreVecRunModeGate.uiInteractive.value,
        appForeground = PreVecRunModeGate.appForeground.value,
        screenInteractive = PreVecRunModeGate.screenInteractive.value,
        embeddingLoadActive = embeddingLoadActive,
        gateWaitActive = gateWaitActive,
        blockedByOnDevice = blockedByOnDevice,
        backgroundTasksPaused = runtime.onDeviceTaskQueue.backgroundTasksPaused.value,
        pendingQueueCount = runtime.onDeviceTaskQueue.pendingCount.get(),
        runningForegroundOnDeviceCount = q.runningTasks.count {
            !com.xmankevin.lightspot.data.llm.InferenceBackendLabels.isCloudLikeBackend(it.backend) &&
                !it.isBackgroundBatch
        },
        aiSummaryRunning = stores.llmTaskRouter.isAiSummaryTaskRunning(),
        cloudSummaryQueued = hasCloudSummaryQueuedForDiagnostics(q.runningTasks + q.queuedTasks),
        embeddingState = MnnEmbeddingNative.queryEmbeddingState(),
        preVectorizationMutexLocked = preVectorizationMutex.isLocked,
        mainLoopActive = mainLoopJob?.isActive == true,
        activeBatchJobActive = activePreVectorizationBatchJob?.isActive == true,
        gateFailStreak = diagnosticGateFailStreak,
        lastEncodeProgressAgeMs = encodeProgressAgeMs,
        lastSchedulerHeartbeatAgeMs = heartbeatAgeMs,
        laneStatus = lane.status,
        executedCount = lane.executedCount,
        totalCount = lane.totalCount,
    )
    Log.w(PREVEC_TAG, formatPreVectorizationPreparingStallLog(nowMs - preparingSinceMs, ctx))
}
