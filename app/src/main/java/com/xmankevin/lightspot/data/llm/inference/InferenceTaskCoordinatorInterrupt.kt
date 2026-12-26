package com.xmankevin.lightspot.data.llm.inference

import android.util.Log
import com.xmankevin.lightspot.data.llm.ForegroundWorkOutcome
import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.InferenceTaskState
import com.xmankevin.lightspot.data.llm.WorkTerminalSnapshot
import com.xmankevin.lightspot.data.llm.aisearch.AI_SEARCH_TASK_TYPE
import com.xmankevin.lightspot.data.prefs.ModelSlot

internal fun InferenceTaskCoordinator.markInterruptedSnapshot(task: InferenceTaskState) {
    interruptedLedger.markEnqueued(
        taskId = task.taskId,
        slot = interruptedSlotForTaskType(task.taskType),
        taskType = task.taskType,
        articleTitle = task.articleTitle,
        articleLink = task.articleLink,
    )
}

/** 取消出队。返回本次取消对应的快照轮次；同一 id 随后重新入队时，迟到的删除不会碰新的那一轮。 */
internal fun InferenceTaskCoordinator.dequeueCancelledTask(taskId: String): Map<String, Long> {
    InferenceTaskCoordinator.traceTaskLog(taskId, Log.DEBUG, "taskCancelled: taskId=$taskId")
    // 先藏中断卡再出队，出队那一帧不会露出「进程被杀」。
    val epochs = interruptedLedger.hide(setOf(taskId))
    purgeRuntimeCachesForTask(taskId)
    stateManager.removeActiveTaskId(taskId)
    cancellingTaskIds.remove(taskId)
    releaseForegroundLease(taskId)
    updateQueueStateWithDiff { state -> stateAfterRemoval(state = state, removedTaskId = taskId) }
    backgroundWorkStateNotifier?.invoke("task-cancelled")
    return epochs
}

internal suspend fun InferenceTaskCoordinator.settleInterruptedSnapshot(
    taskId: String,
    outcome: ForegroundWorkOutcome,
    snapshot: WorkTerminalSnapshot?,
) {
    if (outcome == ForegroundWorkOutcome.Failed) {
        val task = snapshot ?: return
        val reason = failureReasons.peek(taskId)
        interruptedLedger.persistFailureAndAwait(
            taskId = taskId,
            slot = interruptedSlotForTaskType(task.taskType),
            taskType = task.taskType,
            articleTitle = task.articleTitle,
            articleLink = task.articleLink,
            error = RuntimeException(reason?.takeIf { it.isNotBlank() } ?: "推理执行失败"),
        )
        return
    }
    interruptedLedger.removeAndAwait(taskId)
}

internal fun interruptedSlotForTaskType(taskType: String): ModelSlot =
    if (taskType == AI_SEARCH_TASK_TYPE || taskType.contains("Embedding")) {
        ModelSlot.EMBED
    } else {
        ModelSlot.SUMMARY
    }
