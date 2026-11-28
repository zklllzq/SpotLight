package com.xmankevin.lightspot.data.llm.orchestration
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

import com.xmankevin.lightspot.data.llm.BatchWorkStats
import com.xmankevin.lightspot.data.llm.ForegroundTaskExecutor
import com.xmankevin.lightspot.data.llm.ForegroundWorkOutcome
import com.xmankevin.lightspot.data.llm.InferenceBatchTelemetry
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.InferenceTaskQueueState
import com.xmankevin.lightspot.data.llm.foregroundWorkOutcomeToBatchTerminal
import com.xmankevin.lightspot.data.llm.inference.completeBatchForegroundWork
import com.xmankevin.lightspot.data.llm.inference.finishForegroundWork
/**
 * Batch 前台 worker 统一生命周期（[ForegroundWorkLifecycle]）：
 * - 租约 acquire / release（release 在 [NonCancellable]）
 * - 终态唯一路径：[InferenceTaskCoordinator.finishForegroundWork] + [submitBatchForegroundStats]
 * - 用户取消与自然结束共用 [completeTerminal]（幂等），禁止 Scheduler 内散落 finalize 补丁
 *
 * PerItem 前台任务仍用 [ForegroundTaskExecutor.runWithLease]；首页三卡 batch Scheduler 持有单例会话。
 */
class ForegroundBatchWorkSession(
    private val coordinator: InferenceTaskCoordinator,
    private val foregroundTaskExecutor: ForegroundTaskExecutor,
    private val logTag: String = "ForegroundBatchWorkSession",
) {
    /** 子项进度；worker 循环内更新，取消时可即时快照。 */
    class ProgressAccumulator {
        private val successLinks = linkedSetOf<String>()

        @Volatile
        var processedItemCount: Int = 0
            private set

        @Volatile
        var durationMs: Long = 0L
            private set

        fun recordItemSuccess(link: String, itemDurationMs: Long) {
            synchronized(successLinks) {
                successLinks.add(link)
            }
            processedItemCount++
            durationMs += itemDurationMs.coerceAtLeast(0L)
        }

        fun recordItemProcessedOnly() {
            processedItemCount++
        }

        fun toStats(): BatchWorkStats = BatchWorkStats(
            durationMs = durationMs,
            processedItemCount = processedItemCount,
            executedSuccessCount = synchronized(successLinks) { successLinks.size },
            aiInsightArticleLinks = synchronized(successLinks) { successLinks.toList() },
        )
    }

    @Volatile
    var cancelRequested: Boolean = false

    private val terminalLock = Mutex()
    private val terminalCompletedTaskIds = ConcurrentHashMap.newKeySet<String>()

    fun resetForNewBatch(taskId: String) {
        cancelRequested = false
        terminalCompletedTaskIds.remove(taskId)
    }

    fun hasCompletedTerminal(taskId: String): Boolean = taskId in terminalCompletedTaskIds

    /**
     * 整批持租约执行；[progress] 须由 Scheduler 持有并在取消路径复用（禁止在 Session 内另建实例）。
     */
    suspend fun runWithBatchLease(
        taskId: String,
        initialPhase: String,
        progress: ProgressAccumulator,
        work: suspend (ProgressAccumulator) -> ForegroundWorkOutcome,
    ) {
        resetForNewBatch(taskId)
        var outcome = ForegroundWorkOutcome.Failed
        try {
            foregroundTaskExecutor.acquireTurn(taskId, initialPhase)
            Log.i(logTag, "runWithBatchLease: lease acquired taskId=$taskId " +
                "isActive=${currentCoroutineContext().isActive} cancelRequested=$cancelRequested")
            try {
                InferenceBatchTelemetry.withBatchTask(taskId) {
                    outcome = work(progress)
                }
                Log.i(logTag, "runWithBatchLease: work returned taskId=$taskId outcome=$outcome " +
                    "processed=${progress.toStats().processedItemCount} cancelRequested=$cancelRequested")
            } finally {
                withContext(NonCancellable) {
                    foregroundTaskExecutor.releaseTurn(taskId)
                }
            }
        } catch (_: CancellationException) {
            outcome = ForegroundWorkOutcome.CancelledWithProgress
            Log.w(logTag, "runWithBatchLease: CancellationException taskId=$taskId " +
                "isActive=${currentCoroutineContext().isActive} cancelRequested=$cancelRequested " +
                "processed=${progress.toStats().processedItemCount}")
        } catch (t: Throwable) {
            outcome = ForegroundWorkOutcome.FailedWithProgress
            Log.e(logTag, "runWithBatchLease failed taskId=$taskId", t)
        } finally {
            withContext(NonCancellable) {
                if (hasCompletedTerminal(taskId)) {
                    Log.d(logTag, "runWithBatchLease: terminal already done taskId=$taskId")
                    return@withContext
                }
                if (cancelRequested && outcome == ForegroundWorkOutcome.Failed) {
                    outcome = ForegroundWorkOutcome.CancelledWithProgress
                }
                completeTerminal(taskId, outcome, progress.toStats())
            }
        }
    }

    /**
     * 用户取消：先快照进度并终态，再令 worker 协作退出；禁止裸 [InferenceTaskCoordinator.taskCancelled]。
     */
    suspend fun cancelWithProgress(
        taskId: String,
        progress: ProgressAccumulator,
        cancelNative: () -> Unit,
    ) {
        cancelRequested = true
        coordinator.markForegroundTaskCancelling(taskId)
        cancelNative()
        withContext(NonCancellable) {
            completeTerminal(
                taskId = taskId,
                outcome = ForegroundWorkOutcome.CancelledWithProgress,
                stats = progress.toStats(),
            )
        }
    }

    suspend fun completeTerminal(
        taskId: String,
        outcome: ForegroundWorkOutcome,
        stats: BatchWorkStats,
    ) {
        val shouldWrite = terminalLock.withLock {
            if (taskId in terminalCompletedTaskIds) {
                false
            } else {
                terminalCompletedTaskIds.add(taskId)
                true
            }
        }
        if (!shouldWrite) {
            Log.d(logTag, "completeTerminal: skip duplicate taskId=$taskId")
            return
        }
        if (stats.processedItemCount <= 0 &&
            (outcome == ForegroundWorkOutcome.Completed || outcome == ForegroundWorkOutcome.Failed)
        ) {
            terminalCompletedTaskIds.remove(taskId)
            coordinator.requeueForegroundBatchAfterEmptyWorkerAbort(taskId)
            Log.w(
                logTag,
                "completeTerminal: skip empty batch (keep queue card) taskId=$taskId outcome=$outcome",
            )
            return
        }
        val batchTerminal = foregroundWorkOutcomeToBatchTerminal(outcome)
        val taskType = coordinator.foregroundTaskTypeOrNull(taskId)
        if (!BatchForegroundInferenceHistory.shouldWriteBatchHistory(stats, batchTerminal, taskType)) {
            terminalCompletedTaskIds.remove(taskId)
            coordinator.requeueForegroundBatchAfterEmptyWorkerAbort(taskId)
            Log.w(
                logTag,
                "completeTerminal: skip no-success batch (keep queue card) taskId=$taskId " +
                    "processed=${stats.processedItemCount} success=${stats.executedSuccessCount}",
            )
            return
        }
        if (BatchForegroundInferenceHistory.shouldWriteHistory(stats.processedItemCount)) {
            coordinator.completeBatchForegroundWork(
                taskId = taskId,
                stats = stats,
                outcome = outcome,
            )
        } else {
            coordinator.finishForegroundWork(taskId = taskId, outcome = outcome)
        }
        Log.i(
            logTag,
            "completeTerminal: taskId=$taskId outcome=$outcome " +
                "processed=${stats.processedItemCount} success=${stats.executedSuccessCount}",
        )
    }
}

/** 协调器队列是否为 AI 分流阻塞速览 worker 的唯一依据（禁止 VM running / runPending 滞后 flag）。 */
fun isInboxTriageBlockingAiInsightInQueue(queueState: InferenceTaskQueueState): Boolean =
    (queueState.runningTasks + queueState.queuedTasks).any {
        it.taskType == InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE
    }
