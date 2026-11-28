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
import com.xmankevin.lightspot.data.llm.NOT_INTERESTED_CONSOLIDATION_RUN_MODE
import com.xmankevin.lightspot.data.llm.NOT_INTERESTED_CONSOLIDATION_TASK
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

// ── 不感兴趣向量整理（第四优先级；awaiting encode 受 L1，CPU 合并不受前台 pause） ──

@OptIn(ExperimentalCoroutinesApi::class)
internal fun PreVecScheduler.startNotInterestedVectorConsolidation() {
    if (notInterestedConsolidationJob?.isActive == true) return
    notInterestedConsolidationJob = runtime.appScope.launch(Dispatchers.IO) {
        delay(3_000)
        while (isActive) {
            try {
                if (stores.llmTaskRouter.isCapabilityDisabled(AiCapability.SEMANTIC_SEARCH)) {
                    select {
                        notInterestedConsolidationWake.onReceive { }
                        onTimeout(12_000) { }
                    }
                    continue
                }
                if (!stores.notInterestedVectorPendingDataStore.getPendingConsolidation()) {
                    select {
                        notInterestedConsolidationWake.onReceive { }
                        onTimeout(8_000) { }
                    }
                    continue
                }
                refreshNotInterestedConsolidationUi()
                val lane = runtime.backgroundPreVectorizationState.value

                NotInterestedVectorRepository.syncPendingCopiesFromMain()
                pruneNiPreVectorizationPriorityLinks()
                val awaitingEncode = NotInterestedVectorRepository.linksAwaitingBackgroundPreVectorization()
                awaitingEncode.forEach { registerNiPreVectorizationPriority(it) }
                val effectiveNi = resolveEffectiveNiEncodeLinks(awaitingEncode)
                if (effectiveNi.isNotEmpty()) {
                    refreshNotInterestedConsolidationUi()
                    // 仅 NI 仍缺主库向量时让路 Running 中的标准/增强批；Paused 不阻塞。
                    if (!isBackgroundPreVectorizationMainLaneNotRunning(lane)) {
                        delay(500)
                        continue
                    }
                    val cached = stores.feedRepository.getCachedOnly()
                    val itemsForPreVec = resolveNiBoostFeedItems(cached, effectiveNi)
                    if (itemsForPreVec.isNotEmpty()) {
                        Log.i(
                            PREVEC_TAG,
                            "notInterestedConsolidation: 等待后台预向量化 " +
                                "awaiting=${awaitingEncode.size} schedulable=${itemsForPreVec.size}",
                        )
                        scheduleForNotInterestedItems(itemsForPreVec)
                    } else {
                        ensureNiAwaitingPreVectorizationScheduled("consolidation-awaiting")
                    }
                    select {
                        notInterestedConsolidationWake.onReceive { }
                        onTimeout(2_000) { }
                    }
                    continue
                }

                if (!canRunNotInterestedCpuConsolidation(awaitingEncodeEmpty = true)) {
                    continue
                }

                Log.i(
                    PREVEC_TAG,
                    "notInterestedConsolidation: NI 向量已就绪，立即 CPU 合并 scope=" +
                        NotInterestedVectorRepository.consolidationScopeCount(),
                )
                notInterestedConsolidationMutex.withLock {
                    val t0 = System.currentTimeMillis()
                    val scopeCount = NotInterestedVectorRepository.consolidationScopeCount()
                    notifier.updateBackgroundPreVectorizationState { s ->
                        s.copy(
                            notInterestedVectors = s.notInterestedVectors.copy(
                                totalCount = scopeCount.coerceAtLeast(1),
                                executedCount = 0,
                                totalSumMs = 0L,
                                status = BackgroundPreVectorizationStatus.Running,
                            ),
                        )
                    }
                    // 整理仅合并已写入的不感兴趣向量库，无需加载 Embedding。
                    val mergedRows = NotInterestedVectorRepository.consolidateStoredVectors()
                    val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                    val consolidatePowerMw = com.xmankevin.lightspot.util.power.effectiveSampledPowerMw(
                        runtime.appContext,
                        NOT_INTERESTED_CONSOLIDATION_RUN_MODE,
                        NOT_INTERESTED_CONSOLIDATION_TASK,
                    ).toLong()
                    val consolidateTaskId = "ni_vec_consolidate_${System.currentTimeMillis()}"
                    InferenceTaskExecutionLogCapture.append(
                        consolidateTaskId,
                        Log.INFO,
                        "NiVecConsolidate",
                        "consolidate finished scopeCount=$scopeCount mergedRows=$mergedRows durationMs=$elapsed",
                    )
                    notifier.updateBackgroundPreVectorizationState { s ->
                        s.copy(
                            notInterestedVectors = s.notInterestedVectors.copy(
                                executedCount = maxOf(scopeCount, mergedRows, 1),
                                totalSumMs = elapsed,
                            ),
                        )
                    }
                    BackgroundPreVectorizationHistoryWriter.flushNotInterestedConsolidationRun(
                        durationMs = elapsed,
                        loadMs = 0L,
                        mergedRows = mergedRows,
                        scopeCount = scopeCount,
                        powerMw = consolidatePowerMw,
                        captureTaskId = consolidateTaskId,
                    )
                    stores.notInterestedVectorPendingDataStore.setPendingConsolidation(false)
                    notifier.updateBackgroundPreVectorizationState { s ->
                        s.copy(
                            notInterestedVectors = BackgroundPreVectorizationState.default().notInterestedVectors,
                        )
                    }
                    refreshNotInterestedConsolidationUi()
                    if (runtime.aiProfileScheduler() != null) {
                        runtime.aiProfileScheduler()?.enqueueAfterNiConsolidation()
                    }
                }
                delay(4_000)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) Log.d(PREVEC_TAG, "notInterestedConsolidation failed", e)
                delay(8_000)
            }
        }
    }
}
