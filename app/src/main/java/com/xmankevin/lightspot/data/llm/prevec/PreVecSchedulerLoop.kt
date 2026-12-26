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

// ── 主循环 ──

internal fun PreVecScheduler.scheduleMainLoop() {
    incrementalWorkWake.trySend(Unit)
    if (mainLoopJob?.isActive == true) return
    mainLoopJob = runtime.appScope.launch(Dispatchers.IO) {
        try {
            awaitPreVectorizationSchedulerStartWindow()
            if (stores.llmTaskRouter.isCapabilityDisabled(AiCapability.SEMANTIC_SEARCH)) {
                Log.i(PREVEC_TAG, "mainLoop: AI 搜索已关闭，跳过预向量化")
                PreVecKeepAliveGraph.require().setKeepAliveWaitFlags(waitingForFeedCache = false, prevecWillNotRun = true)
                return@launch
            }
            while (!stores.onDeviceLlmManager.isModelDeployed(ModelSlot.EMBED)) {
                Log.i(PREVEC_TAG, "mainLoop: 未部署 Embedding 模型，等待部署...")
                PreVecKeepAliveGraph.require().setKeepAliveWaitFlags(waitingForFeedCache = false, prevecWillNotRun = true)
                notifier.updateBackgroundPreVectorizationState { s ->
                    s.copy(
                        standard = s.standard.copy(status = BackgroundPreVectorizationStatus.Unavailable),
                        enhancement = s.enhancement.copy(status = BackgroundPreVectorizationStatus.Unavailable),
                        notInterestedVectors = s.notInterestedVectors.copy(status = BackgroundPreVectorizationStatus.Unavailable),
                    )
                }
                delay(10_000)
            }
            Log.i(PREVEC_TAG, "mainLoop: Embedding 模型已部署，进入主循环（单协程，车道串行）")
            PreVecKeepAliveGraph.require().setKeepAliveWaitFlags(waitingForFeedCache = false, prevecWillNotRun = false)
            touchSchedulerHeartbeat("main-loop-ready")
            while (isActive) {
                touchSchedulerHeartbeat("main-loop")
                // OEM（如 ColorOS）对后台应用可能不投递 SCREEN_ON/USER_PRESENT 广播，
                // 导致「解锁」转移沿丢失：每轮主动实查屏幕状态（产品目标 3 防卡死）。
                runCatching {
                    com.xmankevin.lightspot.data.llm.orchestration.ScreenStateMonitor.refresh(
                        runtime.appContext,
                        force = false,
                    )
                }
                maybeRetryDeferPausedLanes()
                logPreVecGateState("main-loop-iteration")
                val snapshot = snapshotPendingPreVectorizationWork()
                if (snapshot == null) {
                    val feedCacheReady = stores.feedRepository.getCachedOnly().isNotEmpty()
                    if (feedCacheReady) {
                        PreVecKeepAliveGraph.require().setKeepAliveWaitFlags(waitingForFeedCache = false, prevecWillNotRun = false)
                        noPendingConfirmations++
                        if (noPendingConfirmations >= 2) {
                            Log.i(PREVEC_TAG, "mainLoop: 资格连续空确认，收口车道并放下保活")
                            completeLanesWhenNoEligibleWork()
                            notifier.disarmPreVectorizationBackgroundKeepAlive()
                        } else {
                            Log.i(PREVEC_TAG, "mainLoop: 资格空第 $noPendingConfirmations 次，保持保活再确认")
                        }
                    } else {
                        Log.i(PREVEC_TAG, "mainLoop: feed 缓存未就绪，保持武装并空闲等待")
                        PreVecKeepAliveGraph.require().setKeepAliveWaitFlags(waitingForFeedCache = true, prevecWillNotRun = false)
                    }
                    if (!awaitIdleForIncrementalWork("no-pending")) break
                    continue
                }
                noPendingConfirmations = 0
                Log.i(
                    PREVEC_TAG,
                    "mainLoop: 待处理 unvectorized=${snapshot.unvectorizedCount} needEnhance=${snapshot.needEnhanceCount}",
                )
                // Phase 1: 标准预向量化（全部完成后再进入增强阶段）
                if (snapshot.unvectorizedCount > 0) {
                    laneExecutor.runLaneToCompletion(PreVecLane.STANDARD, snapshot.unvectorizedCount)
                } else {
                    Log.i(PREVEC_TAG, "mainLoop: 无待标准预向量化，跳过标准车道")
                }
                val afterStandard = snapshotPendingPreVectorizationWork()
                val standardStillPending = (afterStandard?.unvectorizedCount ?: 0) > 0
                if (standardStillPending) {
                    Log.i(
                        PREVEC_TAG,
                        "mainLoop: 标准车道仍有待处理 unvectorized=${afterStandard?.unvectorizedCount}，跳过增强阶段",
                    )
                    maybeRetryDeferPausedLanes()
                    if ((afterStandard?.unvectorizedCount ?: 0) >= snapshot.unvectorizedCount) {
                        delay(noProgressRecheckMs())
                    }
                    if (!awaitIdleForIncrementalWork("standard-incomplete")) break
                    continue
                }
                // Phase 2: 增强预向量化（标准批可能刚写入向量，需重算待增强量）
                val enhancementPending = snapshotPendingPreVectorizationWork()?.needEnhanceCount ?: 0
                if (enhancementPending <= 0) {
                    Log.i(PREVEC_TAG, "mainLoop: 标准阶段结束，无待增强条目")
                } else {
                    Log.i(
                        PREVEC_TAG,
                        "mainLoop: 标准阶段结束，开始增强预向量化阶段 needEnhance=$enhancementPending",
                    )
                    laneExecutor.runLaneToCompletion(PreVecLane.ENHANCEMENT, enhancementPending)
                    val enhancementLeft = snapshotPendingPreVectorizationWork()?.needEnhanceCount ?: 0
                    maybeRetryDeferPausedLanes()
                    if (enhancementLeft < enhancementPending) {
                        wakeIncrementalPreVectorization()
                    } else {
                        // 一条都没做完（车道 Failed、加载让路）：隔一小段再判，禁止无间隔空转。
                        delay(noProgressRecheckMs())
                    }
                }
                Log.i(PREVEC_TAG, "mainLoop: 本轮处理结束，进入空闲等待")
                if (!awaitIdleForIncrementalWork("round-complete")) break
            }
        } finally {
            mainLoopJob = null
        }
    }
}
