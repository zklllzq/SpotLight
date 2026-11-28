package com.xmankevin.lightspot.data.llm.inference
import android.util.Log

import com.xmankevin.lightspot.data.llm.ForegroundHistoryMode
import com.xmankevin.lightspot.data.llm.ForegroundWorkOutcome
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.PendingBatchTerminal
import com.xmankevin.lightspot.data.llm.defaultForegroundHistoryMode

/** 端侧/云端推理失败：写历史且 success=false；[failureReason] 供列表展示专用文案。 */
fun InferenceTaskCoordinator.taskFailed(taskId: String, failureReason: String? = null) {
    failureReasons.stash(taskId, failureReason)
    finishForegroundWork(taskId = taskId, outcome = ForegroundWorkOutcome.Failed)
}

fun InferenceTaskCoordinator.finishForegroundWork(
        taskId: String,
        outcome: ForegroundWorkOutcome,
        searchResultLinks: List<String>? = null,
        partialSuccessFlag: Boolean = false,
    ) {
        val traceOutcome = when (outcome) {
            ForegroundWorkOutcome.Completed -> "taskCompleted"
            ForegroundWorkOutcome.Failed -> "taskFailed"
            else -> "taskFinished($outcome)"
        }
        InferenceTaskCoordinator.traceTaskLog(taskId, Log.DEBUG, "finishForegroundWork: taskId=$taskId outcome=$traceOutcome")
        val stateSnapshot = stateManager.currentQueueState()
        val terminalSnapshot = resolveTerminalTask(taskId, stateSnapshot)
        val historyMode = foregroundHistoryModeByTaskId[taskId]
            ?: terminalSnapshot?.let { defaultForegroundHistoryMode(it.taskType) }
            ?: ForegroundHistoryMode.PerItem
        val (startedAtForDuration, enqueuedAtForFallback) = durationTracker.consumeForFinish(taskId)
        val startedAt = startedAtForDuration
            ?: if (historyMode == ForegroundHistoryMode.BatchCard) enqueuedAtForFallback ?: 0L else 0L
        stateManager.removeActiveTaskId(taskId)
        cancellingTaskIds.remove(taskId)
        batchMonotonicProgress.remove(taskId)
        batchHistoryPreviewByTaskId.remove(taskId)
        releaseForegroundLease(taskId)
        embeddingSummaryMainLabelByTaskId.remove(taskId)
        clearSourceSelectionPhaseTracking(taskId)
        updateQueueStateWithDiff { state ->
            stateAfterRemoval(state = state, removedTaskId = taskId)
        }
        if (terminalSnapshot != null) {
            runCatching {
                com.xmankevin.lightspot.service.InferenceService.onForegroundWorkFinished(
                    backend = terminalSnapshot.backend,
                    taskType = terminalSnapshot.taskType,
                    modelPipeline = terminalSnapshot.modelPipeline,
                    articleTitle = terminalSnapshot.articleTitle,
                    outcome = outcome,
                    partialSuccess = partialSuccessFlag ||
                        outcome == ForegroundWorkOutcome.FailedWithProgress,
                )
            }
        }
        if (terminalSnapshot == null) {
            foregroundHistoryModeByTaskId.remove(taskId)
            workTerminalSnapshotByTaskId.remove(taskId)
            historyRecorder.removePendingBatchTerminal(taskId)
            return
        }
        val effectiveStartedAt = if (startedAt > 0L) {
            startedAt
        } else if (historyMode == ForegroundHistoryMode.BatchCard) {
            System.currentTimeMillis()
        } else {
            foregroundHistoryModeByTaskId.remove(taskId)
            workTerminalSnapshotByTaskId.remove(taskId)
            historyRecorder.removePendingBatchTerminal(taskId)
            return
        }
        val durationMs = (System.currentTimeMillis() - effectiveStartedAt).coerceAtLeast(1L)
        val success = outcome == ForegroundWorkOutcome.Completed ||
            outcome == ForegroundWorkOutcome.CancelledWithProgress ||
            outcome == ForegroundWorkOutcome.FailedWithProgress
        InferenceTaskCoordinator.traceTaskLog(
            taskId,
            if (success) Log.INFO else Log.ERROR,
            "finishForegroundWork 详情: taskId=$taskId, taskType=${terminalSnapshot.taskType}, " +
                "backend=${terminalSnapshot.backend}, durationMs=$durationMs, outcome=$outcome",
        )
        if (historyMode == ForegroundHistoryMode.BatchCard) {
            val alreadySubmitted = batchHistoryPreviewByTaskId.containsKey(taskId)
            if (!alreadySubmitted) {
                historyRecorder.setPendingBatchTerminal(
                    taskId,
                    PendingBatchTerminal(
                        snapshot = terminalSnapshot,
                        startedAtMs = effectiveStartedAt,
                        outcome = outcome,
                        partialSuccess = partialSuccessFlag,
                        searchResultLinks = searchResultLinks,
                    ),
                )
                workTerminalSnapshotByTaskId[taskId] = terminalSnapshot
            }
            // batch 历史由 submitBatchForegroundStats 写入；此处保留 failureReason 供 stats 合并
            foregroundHistoryModeByTaskId.remove(taskId)
            backgroundWorkStateNotifier?.invoke("finish-foreground-work-batch")
            return
        }
        writePerItemForegroundHistory(
            snapshot = terminalSnapshot,
            durationMs = durationMs,
            success = success,
            partialSuccess = partialSuccessFlag || outcome == ForegroundWorkOutcome.FailedWithProgress,
            searchResultLinks = searchResultLinks,
            failureReason = failureReasons.take(taskId),
        )
        foregroundHistoryModeByTaskId.remove(taskId)
        workTerminalSnapshotByTaskId.remove(taskId)
        backgroundWorkStateNotifier?.invoke("finish-foreground-work")
    }
