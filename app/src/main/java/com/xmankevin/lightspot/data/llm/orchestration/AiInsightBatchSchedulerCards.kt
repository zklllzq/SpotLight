package com.xmankevin.lightspot.data.llm.orchestration

import android.util.Log
import com.xmankevin.lightspot.data.llm.ForegroundWorkOutcome
import com.xmankevin.lightspot.data.llm.ForegroundWorkSlot
import com.xmankevin.lightspot.data.llm.InferenceBackendLabels
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.inference.finishForegroundWork
import com.xmankevin.lightspot.data.llm.inference.taskEnqueued
import com.xmankevin.lightspot.data.llm.inference.taskForceDependencyWait
import com.xmankevin.lightspot.data.llm.InferenceTaskQueueState
import com.xmankevin.lightspot.data.prefs.AiCapability
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

/*
 * [AiInsightBatchScheduler] 在推理任务协调器中的速览卡生命周期：
 * 登记 / 对齐依赖等待、分流抢占退回排队、无剩余工作时 dismiss、清理残留依赖等待与占位卡。
 * 只经协调器公开 API 改卡片，不碰 pending / worker 调度。
 */

private const val TAG = AiInsightBatchScheduler.TAG

/** 排队卡无执行者持续这么久才算孤儿：正常交接（分流出队 → handoff → 起 worker）在这之内完成。 */
private const val ORPHAN_CARD_GRACE_MS = 3_000L

/** 同一张孤儿卡最多补调度的轮数；活性检查拉起两次仍不进工作就会移除卡，不会无限补。 */
private const val ORPHAN_CARD_MAX_ROUNDS = 3

/** 排在排队组、前面没有仍在队列里的分流或前序挡着的速览卡；这时它只能靠速览 worker 跑。 */
private fun orphanCandidateInsightCardId(q: InferenceTaskQueueState): String? {
    if (isInboxTriageBlockingAiInsightInQueue(q)) return null
    val liveIds = (q.runningTasks + q.queuedTasks).map { it.taskId }.toHashSet()
    return q.queuedTasks.firstOrNull { task ->
        task.taskType == InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT &&
            task.dependencyPredecessorTaskId?.let { it in liveIds } != true
    }?.taskId
}

/**
 * 孤儿卡守护：调度、续跑、worker 退出三个出口之外挂出的速览卡（首页随分流直接挂卡、依赖解除时没轮到调度等），
 * 在排队组里无人执行超过 [ORPHAN_CARD_GRACE_MS] 就补一次调度，由调度后的活性检查拉起 worker 或移除卡。
 */
internal fun AiInsightBatchScheduler.watchOrphanInsightCards() {
    scopeProvider().launch(orphanWatchDispatcher + exceptionHandler) {
        coordinator.queueState
            .map(::orphanCandidateInsightCardId)
            .distinctUntilChanged()
            .collectLatest { cardId ->
                cardId ?: return@collectLatest
                repeat(ORPHAN_CARD_MAX_ROUNDS) { round ->
                    delay(ORPHAN_CARD_GRACE_MS)
                    if (isWorkerActive()) return@collectLatest
                    if (orphanCandidateInsightCardId(coordinator.queueState.value) != cardId) return@collectLatest
                    InferenceTaskCoordinator.traceTaskLog(
                        cardId,
                        Log.WARN,
                        "liveness: 排队卡 ${ORPHAN_CARD_GRACE_MS}ms 无执行者，补一次调度 round=${round + 1}",
                    )
                    resumeSchedule(AiInsightScheduleTrigger.WorkerRecovery, "orphan-card-watch")
                }
            }
    }
}

internal suspend fun AiInsightBatchScheduler.clearStaleInsightDependencyWaits() {
    if (isInboxTriageBlockingAiInsightInQueue(coordinator.queueState.value)) return
    val q = coordinator.queueState.value
    (q.runningTasks + q.queuedTasks)
        .filter {
            it.taskType == InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT &&
                (it.dependencyPhase != null || it.dependencyPredecessorTaskId != null)
        }
        .forEach { coordinator.taskDependencyCleared(it.taskId) }
}

/**
 * 速览卡活性（[AiInsightCardLivenessPolicy]）：须在 [AiInsightBatchScheduler.scheduleExecutionMutex] 内调用，
 * 与 merge / 启 worker 串行。卡在、无 worker、前面没有仍在队列的前序时：有 pending 就拉起 worker，否则移除卡。
 */
internal suspend fun AiInsightBatchScheduler.enforceInsightCardLiveness(
    reason: String,
    trigger: AiInsightScheduleTrigger,
) {
    val q = coordinator.queueState.value
    val queuedIds = (q.runningTasks + q.queuedTasks).map { it.taskId }.toHashSet()
    val waitingOnLivePredecessor = isInboxTriageBlockingAiInsightInQueue(q) ||
        (q.runningTasks + q.queuedTasks).any {
            it.taskType == InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT &&
                it.dependencyPredecessorTaskId?.let { predId -> predId in queuedIds } == true
        }
    val action = AiInsightCardLivenessPolicy.resolve(
        userStopped = userStopRequested,
        capabilityDisabled = runtime.llmTaskRouter.isCapabilityDisabled(AiCapability.ARTICLE_QUICK_READ),
        workerActive = isWorkerActive(),
        hasInsightCard = hasInsightCardInCoordinator(),
        waitingOnLivePredecessor = waitingOnLivePredecessor,
        handoffInFlightForOtherTrigger = triageHandoffInFlight &&
            trigger != AiInsightScheduleTrigger.TriageHandoff,
        hasPending = mutex.withLock { pendingQueue.isNotEmpty() },
        idleWorkerKicks = idleWorkerKicks,
        canDecideNoWork = contextBridge.current() != null,
    )
    // 写进该卡执行日志：release 不进 logcat，随速览批次历史落盘后可在推理详情里看到。
    val cardId = resolveInsightBatchRecordIdFromCoordinator()
    when (action) {
        InsightCardLivenessAction.None -> Unit
        InsightCardLivenessAction.KickWorker -> {
            idleWorkerKicks += 1
            cardId?.let {
                InferenceTaskCoordinator.traceTaskLog(
                    it,
                    Log.INFO,
                    "liveness: 排队卡无执行者，重新拉起 reason=$reason trigger=$trigger kicks=$idleWorkerKicks",
                )
            }
            clearStaleInsightDependencyWaits()
            startBatchWorkerIfNeeded("liveness/$reason", AiInsightScheduleTrigger.WorkerRecovery)
            if (!isWorkerActive()) {
                dismissInsightBatchNoRemainingWork("liveness-kick-empty/$reason")
            }
        }
        InsightCardLivenessAction.Dismiss -> {
            cardId?.let {
                InferenceTaskCoordinator.traceTaskLog(
                    it,
                    Log.WARN,
                    "liveness: 排队卡无执行者且无可执行条目，移除 reason=$reason trigger=$trigger kicks=$idleWorkerKicks",
                )
            }
            dismissInsightBatchNoRemainingWork("liveness/$reason")
        }
    }
}

internal suspend fun AiInsightBatchScheduler.removeAllInsightCardsFromCoordinator(batchId: String?) {
    val q = coordinator.queueState.value
    val idsToCancel = buildSet {
        batchId?.let { add(it) }
        addAll(
            (q.runningTasks + q.queuedTasks)
                .filter { it.taskType == InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT }
                .map { it.taskId },
        )
    }
    idsToCancel.forEach { coordinator.taskCancelled(it) }
}

/**
 * 分流抢占：运行中的速览 batch 立即退回排队组、释放 cloud lane 租约，并展示「待分流后决定」。
 * 与 [HomeForegroundPipeline.InsightScheduleDecision.shouldPreemptInsightForIncomingTriage] 配合；
 * 不得只在 bump 代际为真时调用。
 */
internal fun AiInsightBatchScheduler.preemptRunningInsightForIncomingTriage() {
    ensureBatchRecordIdAlignedWithCoordinator()
    val batchId = batchRecordId ?: return
    val snap = coordinator.queueState.value
    val running = snap.runningTasks.firstOrNull {
        it.taskId == batchId && it.taskType == InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT
    } ?: return
    val triageAnchorId = (snap.runningTasks + snap.queuedTasks)
        .firstOrNull { it.taskType == InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE }
        ?.taskId
    coordinator.taskForceDependencyWait(
        batchId,
        AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE,
        insertAfterTaskId = triageAnchorId,
    )
    Log.i(
        TAG,
        "preemptRunningInsightForIncomingTriage: batchId=$batchId triageAnchor=$triageAnchorId " +
            "wasPhase=${running.phase}",
    )
}

/**
 * merge/claim 后无剩余可跑条目（全 skip、全 processed 或队列已空）：移除协调器速览卡，禁止 retain 死循环。
 */
internal suspend fun AiInsightBatchScheduler.dismissInsightBatchNoRemainingWork(reason: String) {
    ensureBatchRecordIdAlignedWithCoordinator()
    val batchId = batchRecordId
    val processedCount = mutex.withLock { processedLinks.size }
    mutex.withLock {
        pendingQueue.clear()
    }
    if (batchId != null && hasInsightCardInCoordinator()) {
        Log.i(
            TAG,
            "dismissInsightBatchNoWork: reason=$reason batchId=$batchId processedCount=$processedCount",
        )
        if (processedCount > 0) {
            coordinator.taskDependencyCleared(batchId)
            coordinator.finishForegroundWork(batchId, ForegroundWorkOutcome.Completed)
        } else {
            coordinator.taskCancelled(batchId)
        }
    } else {
        cancelPlaceholderIfNoWork()
    }
    ForegroundWorkRunPendingStore.clearPending(ForegroundWorkSlot.HomeAiInsight)
    activeBatchUi = null
    activeBatchProgress = null
    batchRecordId = null
    mutex.withLock { processedLinks.clear() }
}

internal suspend fun AiInsightBatchScheduler.cancelPlaceholderIfNoWork() {
    if (isWorkerActive()) return
    if (hasInsightCardInCoordinator()) return
    val batchId = batchRecordId ?: return
    val tracked = (coordinator.queueState.value.runningTasks + coordinator.queueState.value.queuedTasks)
        .any { it.taskId == batchId }
    if (!tracked) {
        batchRecordId = null
        return
    }
    coordinator.taskCancelled(batchId)
    batchRecordId = null
}

internal suspend fun AiInsightBatchScheduler.registerBatchForegroundTask(
    batchRecordId: String,
    totalCount: Int,
    mustWaitForTriage: Boolean,
    insertAfterTaskId: String? = null,
) {
    val labels = runtime.llmTaskRouter.snapshotInferenceTaskDisplayLabelsForCapability(
        AiCapability.ARTICLE_QUICK_READ,
    )
    val snap = coordinator.queueState.value
    val existing = (snap.runningTasks + snap.queuedTasks).firstOrNull { it.taskId == batchRecordId }
    val waitForTriage = mustWaitForTriage ||
        isInboxTriageBlockingAiInsightInQueue(coordinator.queueState.value)
    val dependencyPhase = resolveAiInsightDependencyPhase(waitForTriage)
    val triageAnchorId = insertAfterTaskId ?: (snap.runningTasks + snap.queuedTasks)
        .firstOrNull { it.taskType == InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE }
        ?.taskId
    if (existing != null && waitForTriage && existing.dependencyPhase == null) {
        coordinator.taskForceDependencyWait(
            batchRecordId,
            AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE,
            insertAfterTaskId = triageAnchorId,
        )
    }
    if (existing == null) {
        val queuePosition = (snap.runningTasks + snap.queuedTasks).count {
            InferenceBackendLabels.isCloudLikeBackend(it.backend)
        }
        coordinator.taskEnqueued(
            taskId = batchRecordId,
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
            backend = labels.first,
            queuePosition = queuePosition,
            dependencyPhase = dependencyPhase,
            insertAfterTaskId = if (waitForTriage) triageAnchorId else null,
            dependencyPredecessorTaskId = if (waitForTriage) triageAnchorId else null,
        )
        coordinator.updateModelPipeline(batchRecordId, labels.second, labels.third)
    } else if (waitForTriage && triageAnchorId != null) {
        coordinator.taskMoveQueuedAfter(batchRecordId, triageAnchorId)
    } else if (!waitForTriage && existing.dependencyPhase != null) {
        coordinator.taskDependencyCleared(batchRecordId)
    }
}
