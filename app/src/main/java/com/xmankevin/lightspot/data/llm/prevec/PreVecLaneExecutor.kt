package com.xmankevin.lightspot.data.llm.prevec
import android.util.Log
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationState
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationStatus
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationTaskState
import com.xmankevin.lightspot.data.llm.inference.InferenceStageEvent
import com.xmankevin.lightspot.data.llm.engine.OnDeviceEmbeddingSearchException
import com.xmankevin.lightspot.data.llm.policy.OnDeviceFailureMessages
import com.xmankevin.lightspot.data.llm.isPreVectorizationEmbeddingDeferPausedReason
import com.xmankevin.lightspot.data.llm.isPreVectorizationRetryableFailedReason
import com.xmankevin.lightspot.data.llm.shouldPreservePreVectorizationFailureState
import com.xmankevin.lightspot.data.llm.withOptionalPreVectorizationPipelineLabels
import com.xmankevin.lightspot.data.model.FeedItem
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.withLock
internal data class PreVecBatchResult(
    val processed: Int,
    val durationMs: Long,
    val embeddingLoadMs: Long = 0L,
    val encodeStageEvents: List<InferenceStageEvent> = emptyList(),
    val captureBatchId: String? = null,
)

/**
 * 车道执行器：标准 / 增强预向量化共用同一套
 * `pausedWait → gate → mutex → 候选计算 → 状态转移 → runBatch(带 yield) → 结果记账 → delay`
 * 流程（消灭旧实现中两段近 400 行的 Phase 复制与 stdXxx/enhXxx 成对变量）。
 */
internal class PreVecLaneExecutor(private val port: PreVecLaneExecutorPort) {
    /** 生产装配：调度器直接持有执行器，依赖面经 [PreVecSchedulerLanePort] 原样转发。 */
    constructor(scheduler: PreVecScheduler) : this(PreVecSchedulerLanePort(scheduler))

    private val stores get() = port.stores
    private val runtime get() = port.runtime
    private val notifier get() = port.notifier

    /** 单批标准 / 增强向量化执行，与本执行器共用同一 [port]。 */
    private val batchRunner = PreVecBatchRunner(port)

    /** 单次 run 的累计状态（每条车道每轮独立）。 */
    private class LaneRunAccumulator {
        var nullRounds = 0
        var gateFailStreak = 0
        var historyFlushed = false
        var totalsPublished = false
        var accumEmbeddingLoadMs = 0L
        var batchProcessedItemCount = 0
        var batchTotalDurationMs = 0L
        val encodeStageEvents = mutableListOf<InferenceStageEvent>()
        val captureBatchIds = mutableSetOf<String>()

        /** 增强车道：本 run 内已增强 link，不再重复处理。 */
        var enhancedInRun: Set<String> = emptySet()

        fun hasBatchWorkForHistory(): Boolean =
            batchProcessedItemCount > 0 || encodeStageEvents.isNotEmpty()
    }

    private fun laneTask(lane: PreVecLane, s: BackgroundPreVectorizationState): BackgroundPreVectorizationTaskState =
        when (lane) {
            PreVecLane.STANDARD -> s.standard
            PreVecLane.ENHANCEMENT -> s.enhancement
        }

    private fun copyLane(
        lane: PreVecLane,
        s: BackgroundPreVectorizationState,
        task: BackgroundPreVectorizationTaskState,
    ): BackgroundPreVectorizationState = when (lane) {
        PreVecLane.STANDARD -> s.copy(standard = task)
        PreVecLane.ENHANCEMENT -> s.copy(enhancement = task)
    }

    private fun resetLaneToDefault(lane: PreVecLane) {
        notifier.updateBackgroundPreVectorizationState { s ->
            when (lane) {
                PreVecLane.STANDARD -> s.copy(standard = BackgroundPreVectorizationState.default().standard)
                PreVecLane.ENHANCEMENT ->
                    if (shouldPreserveDeferredEnhancementPreVectorTask(s.enhancement)) {
                        s
                    } else {
                        s.copy(enhancement = BackgroundPreVectorizationState.default().enhancement)
                    }
            }
        }
    }

    private suspend fun flushHistory(lane: PreVecLane, run: LaneRunAccumulator): Boolean {
        val flushed = port.flushLaneHistory(
            lane = lane,
            totalLoadMs = run.accumEmbeddingLoadMs,
            encodeStageEvents = run.encodeStageEvents,
            captureBatchIds = run.captureBatchIds,
            batchProcessedItemCount = run.batchProcessedItemCount,
            batchTotalDurationMs = run.batchTotalDurationMs,
        )
        if (flushed) run.historyFlushed = true
        return flushed
    }

    private suspend fun completeLaneIfProgressReachedTotal(
        lane: PreVecLane,
        phase: String,
        run: LaneRunAccumulator,
    ): Boolean {
        val task = laneTask(lane, runtime.backgroundPreVectorizationState.value)
        if (!shouldCompletePreVectorizationLaneAfterBatch(
                status = task.status,
                totalCount = task.totalCount,
                executedCount = task.executedCount,
                batchProcessedThisRun = run.batchProcessedItemCount,
            )
        ) {
            return false
        }
        Log.i(
            PREVEC_TAG,
            "lane[$phase]: 批次进度已达总量 ${task.executedCount}/${task.totalCount}，立即结束车道",
        )
        flushHistory(lane, run)
        resetLaneToDefault(lane)
        return true
    }

    private fun phaseName(lane: PreVecLane): String = when (lane) {
        PreVecLane.STANDARD -> "standard"
        PreVecLane.ENHANCEMENT -> "enhancement"
    }

    private fun applyScheduleForLane(
        lane: PreVecLane,
        task: BackgroundPreVectorizationTaskState,
    ): BackgroundPreVectorizationTaskState =
        notifier.scheduleTask(
            task,
            isEnhancementLane = lane == PreVecLane.ENHANCEMENT,
        )

    /** 预检查通过后尽早写入标准车道 totalCount（仅标准车道；按用户档位写 pipeline 标签）。 */
    private suspend fun publishStandardTotals(unvectorizedCount: Int) {
        if (unvectorizedCount <= 0) return
        val mode = stores.onDeviceLlmDataStore.getEmbeddingBackendMode()
        val loaded = port.loadedEmbeddingBackend()
        val labels = com.xmankevin.lightspot.data.llm.resolvePreVectorizationBackendLabelsForDisplay(mode, loaded)
        notifier.updateBackgroundPreVectorizationState { s ->
            s.copy(
                standard = notifier.scheduleTask(
                    transitionStandardPreVectorTaskToRunning(
                        current = s.standard,
                        prevStatus = s.standard.status,
                        unvectorizedCount = unvectorizedCount,
                    ).withOptionalPreVectorizationPipelineLabels(labels),
                ),
            )
        }
    }

    /**
     * 把指定车道跑到完成/失败/无工作为止。
     * 模式约束（产品目标 2/3）：PAUSED 等待恢复；CONCESSION 低占用执行并让位所有端侧操作；FULL 全速。
     */
    suspend fun runLaneToCompletion(lane: PreVecLane, pendingAtStart: Int) {
        val phase = phaseName(lane)
        val run = LaneRunAccumulator()
        try {
            while (currentCoroutineContext().isActive) {
                var exitLane = false
                var delayMs = 500L
                // 车道已终态 Failed（永久，等设置变更重置）→ 立即退出，
                // 不再进入 gate 等待（避免每轮空耗最长 30s 的 gate 预算）。
                run {
                    val current = laneTask(lane, runtime.backgroundPreVectorizationState.value)
                    if (current.status == BackgroundPreVectorizationStatus.Failed &&
                        !isPreVectorizationRetryableFailedReason(current.failureReason)
                    ) {
                        Log.w(PREVEC_TAG, "lane[$phase]: 车道已 Failed（${current.failureReason}），跳过本轮")
                        exitLane = true
                    } else if (current.status == BackgroundPreVectorizationStatus.Failed) {
                        Log.i(PREVEC_TAG, "lane[$phase]: 可重试 Failed，清除后重试")
                        notifier.updateBackgroundPreVectorizationState { s ->
                            copyLane(
                                lane,
                                s,
                                laneTask(lane, s).copy(
                                    status = BackgroundPreVectorizationStatus.Running,
                                    failureReason = null,
                                ),
                            )
                        }
                    } else if (current.status == BackgroundPreVectorizationStatus.Paused &&
                        isPreVectorizationEmbeddingDeferPausedReason(current.failureReason)
                    ) {
                        Log.i(PREVEC_TAG, "lane[$phase]: embedding defer 暂停，清除后重试")
                        notifier.updateBackgroundPreVectorizationState { s ->
                            copyLane(
                                lane,
                                s,
                                laneTask(lane, s).copy(
                                    status = BackgroundPreVectorizationStatus.Running,
                                    failureReason = null,
                                ),
                            )
                        }
                    }
                }
                if (exitLane) break
                if (port.isRunModePaused()) {
                    port.touchSchedulerHeartbeat("$phase-paused-wait")
                    notifier.syncPreVectorizationLaneStatusesForCurrentUi()
                    port.awaitPreVectorizationPausedClear(phase)
                    delay(500L)
                    continue
                }
                if (lane == PreVecLane.STANDARD && !run.totalsPublished) {
                    publishStandardTotals(pendingAtStart)
                    run.totalsPublished = true
                }
                if (!port.awaitPreVectorizationGatesOrForceProceed(phase, run.gateFailStreak)) {
                    port.diagnosticGateFailStreak = run.gateFailStreak + 1
                    port.touchSchedulerHeartbeat("$phase-gate")
                    run.gateFailStreak++
                    delay(1_000L)
                    continue
                }
                port.diagnosticGateFailStreak = 0
                run.gateFailStreak = 0
                var needsYieldWait = false
                port.preVectorizationMutex.withLock {
                    try {
                        if (port.isRunModePaused()) {
                            notifier.syncPreVectorizationLaneStatusesForCurrentUi()
                            return@withLock
                        }
                        if (port.checkPreVectorizationWatchdogStall(phase)) {
                            delayMs = 1_000L
                            return@withLock
                        }
                        val cached = stores.feedRepository.getCachedOnly()
                        val todayCutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000
                        val favoriteLinks = stores.favoritesDataStore.getFavoriteLinks()
                        val candidates = port.eligibleForPreVectorization(cached, favoriteLinks, todayCutoff)
                        val niAwaitingCount = if (lane == PreVecLane.STANDARD) {
                            port.countNiAwaitingBackgroundPreVectorization()
                        } else {
                            0
                        }
                        Log.i(
                            PREVEC_TAG,
                            "lane[$phase]: cached=${cached.size} candidates=${candidates.size} niAwaiting=$niAwaitingCount",
                        )
                        if (candidates.isEmpty()) {
                            if (lane == PreVecLane.STANDARD && cached.isEmpty()) {
                                Log.i(PREVEC_TAG, "lane[$phase]: feed 缓存未就绪，delay 后重试")
                                delayMs = 5_000L
                                return@withLock
                            }
                            if (!shouldSkipStandardLaneEmptyCandidatesExit(
                                    candidatesEmpty = true,
                                    cachedEmpty = cached.isEmpty(),
                                    niAwaitingCount = niAwaitingCount,
                                )
                            ) {
                                flushHistory(lane, run)
                                resetLaneToDefault(lane)
                                exitLane = true
                                return@withLock
                            }
                        }
                        val pendingCount = computePendingCount(lane, candidates)
                        if (pendingCount <= 0) {
                            val taskBeforeComplete = laneTask(lane, runtime.backgroundPreVectorizationState.value)
                            if (!shouldTreatStandardLanePendingZeroAsComplete(
                                    totalCount = taskBeforeComplete.totalCount,
                                    executedCount = taskBeforeComplete.executedCount,
                                    batchProcessedThisRun = run.batchProcessedItemCount,
                                )
                            ) {
                                if (port.isBlockedByOnDeviceWorkForCurrentMode()) {
                                    Log.i(
                                        PREVEC_TAG,
                                        "lane[$phase]: pending=0 但进度 ${taskBeforeComplete.executedCount}/" +
                                            "${taskBeforeComplete.totalCount}，端侧任务占用中先让路",
                                    )
                                    needsYieldWait = true
                                    return@withLock
                                }
                                Log.w(
                                    PREVEC_TAG,
                                    "lane[$phase]: pending=0 但进度 ${taskBeforeComplete.executedCount}/" +
                                        "${taskBeforeComplete.totalCount}，标 Failed 避免静默消失",
                                )
                                port.markPreVecLaneFailed(lane, PREVEC_NULL_BATCH_EXIT_REASON)
                                flushHistory(lane, run)
                                exitLane = true
                                return@withLock
                            }
                            Log.i(PREVEC_TAG, "lane[$phase]: 全部完成，车道结束")
                            flushHistory(lane, run)
                            resetLaneToDefault(lane)
                            exitLane = true
                            return@withLock
                        }
                        val prevTask = laneTask(lane, runtime.backgroundPreVectorizationState.value)
                        if (shouldPreservePreVectorizationFailureState(prevTask) &&
                            prevTask.status == BackgroundPreVectorizationStatus.Failed
                        ) {
                            Log.w(PREVEC_TAG, "lane[$phase]: 车道 Failed（${prevTask.failureReason}），停止该车道")
                            exitLane = true
                            return@withLock
                        }
                        if (lane == PreVecLane.ENHANCEMENT &&
                            (prevTask.status == BackgroundPreVectorizationStatus.NotStarted ||
                                prevTask.status == BackgroundPreVectorizationStatus.Completed)
                        ) {
                            run.enhancedInRun = emptySet()
                        }
                        if (BuildConfig.DEBUG &&
                            prevTask.status == BackgroundPreVectorizationStatus.Unavailable &&
                            pendingCount > 0
                        ) {
                            Log.w(
                                PREVEC_TAG,
                                "lane[$phase]: DEBUG 断言路径 prev=Unavailable 且 pending=$pendingCount>0，将重置 totalCount",
                            )
                        }
                        val batchStartLabels = port.preVectorizationCardLabelsAtBatchStartForCurrentMode()
                        notifier.updateBackgroundPreVectorizationState { s ->
                            val transitioned = when (lane) {
                                PreVecLane.STANDARD -> transitionStandardPreVectorTaskToRunning(
                                    current = s.standard,
                                    prevStatus = prevTask.status,
                                    unvectorizedCount = pendingCount,
                                )
                                PreVecLane.ENHANCEMENT -> transitionEnhancementPreVectorTaskToRunning(
                                    current = s.enhancement,
                                    prevStatus = prevTask.status,
                                    needEnhanceCount = pendingCount,
                                )
                            }
                            copyLane(
                                lane,
                                s,
                                applyScheduleForLane(
                                    lane,
                                    transitioned.withOptionalPreVectorizationPipelineLabels(batchStartLabels),
                                ),
                            )
                        }
                        if (port.isRunModePaused()) {
                            return@withLock
                        }
                        if (run.batchProcessedItemCount > 0) {
                            delay(port.currentPreVectorizationCooldownMs())
                        }
                        if (port.isBlockedByOnDeviceWorkForCurrentMode()) {
                            port.touchSchedulerHeartbeat("$phase-yield")
                            notifier.updateBackgroundPreVectorizationState {
                                copyLane(lane, it, applyScheduleForLane(lane, laneTask(lane, it)))
                            }
                            needsYieldWait = true
                            return@withLock
                        }
                        port.touchSchedulerHeartbeat("$phase-batch")
                        val yieldResult = runBatchWithYield(lane) { runBatch(lane, candidates, run) }
                        val result = yieldResult.value
                        val pausedThisRound = yieldResult.pausedByYield
                        val cancelledByWatchdog = yieldResult.cancelledByWatchdog
                        val taskAfter = laneTask(lane, runtime.backgroundPreVectorizationState.value)
                        if (taskAfter.status == BackgroundPreVectorizationStatus.Failed) {
                            Log.w(PREVEC_TAG, "lane[$phase]: 车道已标 Failed（${taskAfter.failureReason}），停止（不回落）")
                            exitLane = true
                            return@withLock
                        }
                        if (taskAfter.status == BackgroundPreVectorizationStatus.Paused &&
                            isPreVectorizationEmbeddingDeferPausedReason(taskAfter.failureReason)
                        ) {
                            Log.i(PREVEC_TAG, "lane[$phase]: defer 暂停，退出车道等待条件恢复")
                            exitLane = true
                            return@withLock
                        }
                        if (result != null) {
                            result.captureBatchId?.let { run.captureBatchIds.add(it) }
                            run.accumEmbeddingLoadMs += result.embeddingLoadMs
                            run.batchProcessedItemCount += result.processed
                            run.batchTotalDurationMs += result.durationMs
                            run.encodeStageEvents.addAll(result.encodeStageEvents)
                            port.touchLastPreVecEncodeProgress()
                            notifier.updateBackgroundPreVectorizationState { s ->
                                val t = laneTask(lane, s)
                                copyLane(
                                    lane,
                                    s,
                                    applyScheduleForLane(
                                        lane,
                                        t.copy(totalSumMs = t.totalSumMs + result.durationMs),
                                    ),
                                )
                            }
                            if (completeLaneIfProgressReachedTotal(lane, phase, run)) {
                                exitLane = true
                                return@withLock
                            }
                        }
                        if (result == null) {
                            if (lane == PreVecLane.ENHANCEMENT) {
                                syncEnhancedLinksAfterNullResult(run)
                            }
                            val taskNow = laneTask(lane, runtime.backgroundPreVectorizationState.value)
                            if (cancelledByWatchdog) {
                                val reason = "Embedding 编码超过 ${PreVecTimeouts.NATIVE_FIRST_PROGRESS_TIMEOUT_MS / 1000} 秒仍未写入首批向量，已停止本轮预向量化；请稍后重试或切换向量化后端"
                                Log.w(PREVEC_TAG, "lane[$phase]: $reason")
                                port.markPreVecLaneFailed(lane, reason)
                                flushHistory(lane, run)
                                exitLane = true
                                return@withLock
                            }
                            if (taskNow.status == BackgroundPreVectorizationStatus.Paused &&
                                isPreVectorizationEmbeddingDeferPausedReason(taskNow.failureReason)
                            ) {
                                Log.i(PREVEC_TAG, "lane[$phase]: 本批 defer 暂停，退出车道等待重试")
                                exitLane = true
                                return@withLock
                            }
                            if (pausedThisRound) {
                                Log.i(PREVEC_TAG, "lane[$phase]: 本批因端侧任务暂停，继续下一轮")
                                delayMs = 500L
                            } else if (port.isBlockedByOnDeviceWorkForCurrentMode()) {
                                Log.i(
                                    PREVEC_TAG,
                                    "lane[$phase]: 端侧任务占用中空批，不计入失败轮次",
                                )
                                needsYieldWait = true
                                delayMs = 500L
                            } else {
                                run.nullRounds++
                                if (run.nullRounds >= PreVecTimeouts.NULL_ROUNDS_TO_EXIT) {
                                    if (shouldMarkFailedOnNullBatchExit(
                                            batchProcessedThisRun = run.batchProcessedItemCount,
                                            executedCount = taskNow.executedCount,
                                            deferPaused = isPreVectorizationEmbeddingDeferPausedReason(taskNow.failureReason),
                                        )
                                    ) {
                                        Log.w(
                                            PREVEC_TAG,
                                            "lane[$phase]: 连续 ${run.nullRounds} 轮无新处理且无进度，标 Failed",
                                        )
                                        port.markPreVecLaneFailed(lane, PREVEC_NULL_BATCH_EXIT_REASON)
                                        flushHistory(lane, run)
                                    } else {
                                        Log.i(
                                            PREVEC_TAG,
                                            "lane[$phase]: 连续 ${run.nullRounds} 轮无新处理，车道结束",
                                        )
                                        flushHistory(lane, run)
                                        resetLaneToDefault(lane)
                                    }
                                    exitLane = true
                                    return@withLock
                                }
                                Log.i(PREVEC_TAG, "lane[$phase]: 本批无新处理，delay 后重试 (round=${run.nullRounds})")
                                port.touchSchedulerHeartbeat("$phase-null-retry")
                                delayMs = 5_000L
                            }
                        } else {
                            run.nullRounds = 0
                            delayMs = 500L
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: OnDeviceEmbeddingSearchException) {
                        when (e.kind) {
                            OnDeviceEmbeddingSearchException.Kind.ENCODE -> {
                                Log.w(PREVEC_TAG, "lane[$phase]: embed batch encode failed", e)
                                port.markPreVecLaneFailed(
                                    lane,
                                    e.message ?: OnDeviceFailureMessages.forEmbedEncodeFailed(),
                                )
                                flushHistory(lane, run)
                                exitLane = true
                            }
                            OnDeviceEmbeddingSearchException.Kind.LOAD -> {
                                Log.w(PREVEC_TAG, "lane[$phase]: embed load failed", e)
                                port.markPreVecLaneFailed(
                                    lane,
                                    e.message ?: OnDeviceFailureMessages.forLoadFailed(),
                                )
                                flushHistory(lane, run)
                                exitLane = true
                            }
                        }
                    } catch (e: Exception) {
                        Log.w(PREVEC_TAG, "lane[$phase] batch failed", e)
                        flushHistory(lane, run)
                        port.markPreVecLaneFailed(
                            lane,
                            e.message?.takeIf { it.isNotBlank() } ?: PREVEC_NULL_BATCH_EXIT_REASON,
                        )
                        exitLane = true
                    }
                } // preVectorizationMutex.withLock per batch
                if (needsYieldWait) {
                    if (port.awaitPreVectorizationYieldClear(phase)) {
                        delay(1_000L)
                        continue
                    }
                    if (port.isRunModePaused()) {
                        continue
                    }
                }
                if (exitLane) break
                delay(delayMs)
            }
        } finally {
            if (!run.historyFlushed && run.hasBatchWorkForHistory()) {
                flushHistory(lane, run)
            }
        }
    }

    /** 增强车道无新处理时：把本 run 已增强 link 同步进持久化集合。 */
    private suspend fun syncEnhancedLinksAfterNullResult(run: LaneRunAccumulator) {
        val currentEnhanced = stores.vectorizedLinksDataStore.getEnhancedLinks()
        val fullEnhanced = currentEnhanced + run.enhancedInRun
        if (fullEnhanced != currentEnhanced) {
            stores.vectorizedLinksDataStore.setEnhancedLinks(fullEnhanced)
            Log.i(PREVEC_TAG, "lane[enhancement]: 同步 enhanced_links ${currentEnhanced.size} -> ${fullEnhanced.size}")
        }
    }

    private suspend fun computePendingCount(lane: PreVecLane, candidates: List<FeedItem>): Int = when (lane) {
        PreVecLane.STANDARD -> {
            val favoriteLinks = stores.favoritesDataStore.getFavoriteLinks()
            val todayCutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000
            val awaitingEncode = port.linksAwaitingNiBackgroundPreVectorization()
            val existingIds = stores.vectorStore.containsIds(candidates.map { it.link }.toSet())
            val niPriorityLinks = port.niPreVectorizationPriorityLinksSnapshot()
            val effectiveNi = port.resolveEffectiveNiEncodeLinks(awaitingEncode)
            val cached = stores.feedRepository.getCachedOnly()
            val niBoost = port.resolveNiBoostFeedItems(cached, effectiveNi)
            computeStandardBatchPendingCount(
                candidates = candidates,
                favoriteLinks = favoriteLinks,
                todayCutoff = todayCutoff,
                existingIdsInMainStore = existingIds,
                awaitingEncodeLinks = awaitingEncode,
                niPriorityLinks = niPriorityLinks,
                niBoostItems = niBoost,
                effectiveNiEncodeLinks = effectiveNi,
            )
        }
        PreVecLane.ENHANCEMENT -> port.computeNeedEnhanceCount(candidates)
    }

    private data class PreVecBatchYieldResult<T>(
        val value: T?,
        val pausedByYield: Boolean,
        val cancelledByWatchdog: Boolean,
    )

    /**
     * 批执行 + 并发监视：批协程与监视循环在同一 coroutineScope 内**真正并发**
     * （注意：不能写成 `coroutineScope { async { block() } }` 后再监视——coroutineScope 会等子协程
     * 完成才返回，监视循环将成为死代码；旧实现即存在该缺陷，靠已删除的软取消标志兜底）。
     * 需要让路/看门狗触发时 cancel 批协程；encode 已落库的 chunk 不丢，恢复后续批重取。
     */
    private suspend fun <T> runBatchWithYield(
        lane: PreVecLane,
        block: suspend () -> T,
    ): PreVecBatchYieldResult<T> = coroutineScope {
        var pausedByYield = false
        var cancelledByWatchdog = false
        val deferred = async { block() }
        port.activePreVectorizationBatchJob = deferred
        port.beginNativeFirstProgressWindow()
        try {
            while (deferred.isActive) {
                port.touchSchedulerHeartbeat("batch-yield-wait")
                if (port.shouldYieldPreVectorizationBatch()) {
                    pausedByYield = true
                    notifier.updateBackgroundPreVectorizationState {
                        copyLane(lane, it, applyScheduleForLane(lane, laneTask(lane, it)))
                    }
                    if (port.isRunModePaused()) {
                        notifier.syncPreVectorizationLaneStatusesForCurrentUi()
                    }
                    deferred.cancel()
                    break
                }
                if (port.checkPreVectorizationWatchdogStall("batch-$lane")) {
                    cancelledByWatchdog = true
                    deferred.cancel()
                    break
                }
                delay(100L)
            }
            val value = try {
                deferred.await()
            } catch (_: CancellationException) {
                // 让路 / 看门狗主动 cancel 批次时为 null；本协程自身被取消则继续上抛。
                currentCoroutineContext().ensureActive()
                null
            }
            PreVecBatchYieldResult(value, pausedByYield, cancelledByWatchdog)
        } finally {
            if (port.activePreVectorizationBatchJob === deferred) {
                port.activePreVectorizationBatchJob = null
            }
            port.endNativeFirstProgressWindow()
        }
    }

    private suspend fun runBatch(
        lane: PreVecLane,
        candidates: List<FeedItem>,
        run: LaneRunAccumulator,
    ): PreVecBatchResult? = when (lane) {
        PreVecLane.STANDARD -> batchRunner.runStandardBatch(candidates)
        PreVecLane.ENHANCEMENT -> {
            val (result, processedLinks) = batchRunner.runEnhancementBatch(candidates, run.enhancedInRun)
            if (result != null) {
                run.enhancedInRun = run.enhancedInRun + processedLinks
            }
            result
        }
    }
}
