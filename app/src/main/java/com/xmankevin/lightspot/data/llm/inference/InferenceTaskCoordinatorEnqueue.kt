package com.xmankevin.lightspot.data.llm.inference
import android.util.Log

import com.xmankevin.lightspot.data.llm.BatchWorkStats
import com.xmankevin.lightspot.data.llm.ForegroundWorkOutcome
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.InferenceTaskState
import com.xmankevin.lightspot.data.llm.WorkTerminalSnapshot
import com.xmankevin.lightspot.data.llm.foregroundWorkOutcomeToBatchTerminal
import com.xmankevin.lightspot.data.llm.orchestration.BatchForegroundInferenceHistory
import com.xmankevin.lightspot.data.llm.orchestration.BatchForegroundInferenceHistoryWriter
import com.xmankevin.lightspot.data.llm.orchestration.ForegroundTaskCapabilityGate
    /**
     * 任务入队：当新任务加入队列时调用。
     * @param insertAfterTaskId 非空时将任务插入到指定前序任务之后（前序在运行中则插到排队组首位）。
     */
fun InferenceTaskCoordinator.taskEnqueued(
        taskId: String,
        taskType: String,
        backend: String,
        queuePosition: Int,
        articleTitle: String? = null,
        articleLink: String? = null,
        insertAtFront: Boolean = false,
        appendToEnd: Boolean = false,
        isBackgroundBatch: Boolean = false,
        dependencyPhase: String? = null,
        insertAfterTaskId: String? = null,
        dependencyPredecessorTaskId: String? = null,
    ): Boolean {
        InferenceTaskCoordinator.traceTaskLog(
            taskId,
            Log.DEBUG,
            "taskEnqueued: taskId=$taskId, type=$taskType, position=$queuePosition, backend=$backend, insertAtFront=$insertAtFront, appendToEnd=$appendToEnd, isBackgroundBatch=$isBackgroundBatch",
        )
        val disabledChecker = capabilityDisabledChecker
        if (disabledChecker != null && ForegroundTaskCapabilityGate.isTaskBlockedByDisabledCapability(taskType, disabledChecker)) {
            val cap = ForegroundTaskCapabilityGate.capabilityForTaskType(taskType)
            InferenceTaskCoordinator.traceTaskLog(
                taskId,
                Log.INFO,
                "taskEnqueued: skipped capability disabled type=$taskType capability=${cap?.key}",
            )
            return false
        }
        if (taskType == InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE) {
            val snap = stateManager.currentQueueState()
            if ((snap.runningTasks + snap.queuedTasks).any { it.taskType == InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE }) {
                Log.w(InferenceTaskCoordinator.TAG, "taskEnqueued: skip duplicate $InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE (single batch card only)")
                return false
            }
        }
        if (taskType == InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT) {
            val snap = stateManager.currentQueueState()
            if ((snap.runningTasks + snap.queuedTasks).any { it.taskType == InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT && it.taskId != taskId }) {
                Log.w(InferenceTaskCoordinator.TAG, "taskEnqueued: skip duplicate $InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT (single batch card only)")
                return false
            }
        }
        if (taskType == InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE) {
            val snap = stateManager.currentQueueState()
            if ((snap.runningTasks + snap.queuedTasks).any { it.taskType == InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE && it.taskId != taskId }) {
                Log.w(InferenceTaskCoordinator.TAG, "taskEnqueued: skip duplicate $InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE (single card only)")
                return false
            }
        }
        if (InferenceTaskCoordinator.isFavoriteSummaryTaskType(taskType)) {
            val link = articleLink?.trim().orEmpty()
            if (link.isNotBlank()) {
                val snap = stateManager.currentQueueState()
                val duplicate = (snap.runningTasks + snap.queuedTasks).any {
                    it.articleLink == link && InferenceTaskCoordinator.isFavoriteSummaryTaskType(it.taskType)
                }
                if (duplicate) {
                    InferenceTaskCoordinator.traceTaskLog(
                        taskId,
                        Log.WARN,
                        "taskEnqueued: skip duplicate favorite summary for link=$link (single card per article)",
                    )
                    return false
                }
            }
        }
        var added = false
        var enqueuedTask: InferenceTaskState? = null
        var departedPredecessorId: String? = null
        updateQueueStateWithDiff { state ->
            if (state.runningTasks.any { it.taskId == taskId } || state.queuedTasks.any { it.taskId == taskId }) return@updateQueueStateWithDiff state
            added = true
            val predecessorDeparted = dependencyPredecessorTaskId != null &&
                (state.runningTasks + state.queuedTasks).none { it.taskId == dependencyPredecessorTaskId } &&
                hasDeparted(dependencyPredecessorTaskId)
            departedPredecessorId = if (predecessorDeparted) dependencyPredecessorTaskId else null
            val effectiveDependencyPhase = if (predecessorDeparted) null else dependencyPhase
            val newTask = InferenceTaskState(
                taskId = taskId,
                taskType = taskType,
                status = InferenceTaskState.TaskStatus.Queued,
                phase = effectiveDependencyPhase ?: "排队中",
                backend = backend,
                queuePosition = if (appendToEnd) state.queuedTasks.size + 1 else queuePosition,
                articleTitle = articleTitle,
                articleLink = articleLink,
                isBackgroundBatch = isBackgroundBatch,
                dependencyPhase = effectiveDependencyPhase,
                dependencyPredecessorTaskId = if (predecessorDeparted) null else dependencyPredecessorTaskId,
            )
            enqueuedTask = newTask
            val nextState = when {
                insertAfterTaskId != null && !predecessorDeparted -> {
                    val queued = insertQueuedTaskAfter(
                        queuedTasks = state.queuedTasks,
                        runningTasks = state.runningTasks,
                        newTask = newTask,
                        afterTaskId = insertAfterTaskId,
                    )
                    state.copy(queuedTasks = queued)
                }
                effectiveDependencyPhase != null -> {
                    val pos = state.queuedTasks.size + 1
                    state.copy(queuedTasks = state.queuedTasks + newTask.copy(queuePosition = pos))
                }
                appendToEnd -> state.copy(queuedTasks = state.queuedTasks + newTask)
                insertAtFront && state.queuedTasks.isNotEmpty() -> {
                    val inserted = newTask.copy(queuePosition = 1)
                    val renumbered = state.queuedTasks.mapIndexed { i, t -> t.copy(queuePosition = i + 2) }
                    state.copy(queuedTasks = listOf(inserted) + renumbered)
                }
                insertAtFront && state.queuedTasks.isEmpty() ->
                    enqueueForegroundTask(state, newTask, backend, isBackgroundBatch)
                queuePosition == 0 -> {
                    enqueueForegroundTask(state, newTask, backend, isBackgroundBatch)
                }
                else ->
                    state.copy(queuedTasks = state.queuedTasks + newTask)
            }
            if (
                taskType == InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE ||
                taskType == InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE ||
                taskType == InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT ||
                dependencyPredecessorTaskId != null
            ) {
                finalizeForegroundQueueState(nextState)
            } else {
                nextState
            }
        }
        if (added) {
            enqueuedTask?.let { markInterruptedSnapshot(it) }
            registerForegroundWork(taskId, taskType)
            durationTracker.recordEnqueued(taskId)
            captureWorkTerminalSnapshot(taskId)
            notifyLiveUpdateSync()
            val departed = departedPredecessorId
            val task = enqueuedTask
            if (departed != null && task != null) {
                InferenceTaskCoordinator.traceTaskLog(
                    taskId,
                    Log.WARN,
                    "taskEnqueued: predecessor=$departed already departed, enqueue without dependency",
                )
                notifyEnqueuedWithDepartedPredecessor(departed, task)
            }
        }
        return added
    }

    /**
     * Batch 前台任务：先写历史（含列表预览），再 [finishForegroundWork] 出队。
     * 保证 batch 卡 `inf_fg_$taskId` 从运行中 placement 滑入历史，无空白帧。
     */
suspend fun InferenceTaskCoordinator.completeBatchForegroundWork(
        taskId: String,
        stats: BatchWorkStats,
        outcome: ForegroundWorkOutcome,
    ) {
        if (BatchForegroundInferenceHistory.shouldWriteHistory(stats.processedItemCount)) {
            submitBatchForegroundStats(taskId, stats, outcome)
        }
        finishForegroundWork(taskId = taskId, outcome = outcome)
    }

    /**
     * Batch 前台任务：写整批历史（统一入口）；须在 [finishForegroundWork] 之前或与之紧邻调用。
     */
suspend fun InferenceTaskCoordinator.submitBatchForegroundStats(
        taskId: String,
        stats: BatchWorkStats,
        outcome: ForegroundWorkOutcome,
    ) {
        val terminal = foregroundWorkOutcomeToBatchTerminal(outcome)
        val pending = historyRecorder.getPendingBatchTerminal(taskId)
        val snapshot = pending?.snapshot
            ?: workTerminalSnapshotByTaskId[taskId]
            ?: resolveTerminalTask(taskId, stateManager.currentQueueState())
            ?: run {
                InferenceTaskCoordinator.traceTaskLog(taskId, Log.WARN, "submitBatchForegroundStats: no snapshot taskId=$taskId")
                return
            }
        if (!BatchForegroundInferenceHistory.shouldWriteBatchHistory(
                stats = stats,
                outcome = terminal,
                taskType = snapshot.taskType,
            )
        ) {
            return
        }
        historyRecorder.markBatchHistorySubmitted(taskId)
        val startedAt = durationTracker.batchPreviewStartedAt(taskId, pending?.startedAtMs)
        val durationMs = when {
            stats.durationMs > 0L -> stats.durationMs
            startedAt > 0L -> (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
            else -> 1L
        }
        InferenceTaskCoordinator.traceTaskLog(
            taskId,
            Log.INFO,
            "submitBatchForegroundStats: taskType=${snapshot.taskType} outcome=$outcome " +
                "processed=${stats.processedItemCount} durationMs=$durationMs",
        )
        publishBatchHistoryPreview(
            buildBatchHistoryPreviewRecord(
                snapshot = snapshot,
                stats = stats,
                outcome = outcome,
                durationMs = durationMs,
            ),
        )
        writeBatchForegroundHistory(
            snapshot = snapshot,
            stats = stats,
            outcome = outcome,
            durationMs = durationMs,
        )
        foregroundHistoryModeByTaskId.remove(taskId)
        historyRecorder.removePendingBatchTerminal(taskId)
        workTerminalSnapshotByTaskId.remove(taskId)
        historyRecorder.removeBatchHistorySubmitted(taskId)
        backgroundWorkStateNotifier?.invoke("batch-foreground-stats")
    }

internal suspend fun InferenceTaskCoordinator.writeBatchForegroundHistory(
        snapshot: WorkTerminalSnapshot,
        stats: BatchWorkStats,
        outcome: ForegroundWorkOutcome,
        durationMs: Long,
    ) {
        val terminal = foregroundWorkOutcomeToBatchTerminal(outcome)
        when (snapshot.taskType) {
            InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT -> {
                BatchForegroundInferenceHistoryWriter.flushAiInsightBatchRun(
                    batchRecordId = snapshot.taskId,
                    sumMs = durationMs,
                    executedCount = stats.executedSuccessCount,
                    aiInsightArticleLinks = stats.aiInsightArticleLinks.orEmpty(),
                    outcome = terminal,
                    processedItemCount = stats.processedItemCount,
                )
            }
            InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE -> {
                val usedCloud = stats.usedCloud
                    ?: snapshot.backend.contains("云端")
                BatchForegroundInferenceHistoryWriter.flushInboxTriageBatchRun(
                    taskId = snapshot.taskId,
                    durationMs = durationMs,
                    processedItemCount = stats.processedItemCount,
                    articleTitle = stats.articleTitle ?: snapshot.articleTitle,
                    outcome = terminal,
                    usedCloud = usedCloud,
                    failureReason = stats.failureReason,
                )
            }
            else -> Unit
        }
    }

    /**
     * 前台任务统一终态：清队列/租约/活跃集，并按 [ForegroundHistoryMode] 写历史或挂起 batch 统计。
     */
