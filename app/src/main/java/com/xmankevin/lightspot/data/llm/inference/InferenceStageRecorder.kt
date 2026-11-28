package com.xmankevin.lightspot.data.llm.inference
import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import com.xmankevin.lightspot.util.concurrent.snapshotConcurrentKeys

import com.xmankevin.lightspot.data.llm.orchestration.InferenceTaskExecutionLogCapture
/**
 * 按 taskId 记录推理阶段事件，在 [InferenceTaskCoordinator.taskCompleted]/[taskFailed] 时并入历史记录。
 */
class InferenceStageRecorder {

    private val eventsByTaskId = ConcurrentHashMap<String, MutableList<InferenceStageEvent>>()

    fun record(
        taskId: String,
        stageId: String,
        label: String,
        durationMs: Long,
        status: String = "ok",
        detail: String? = null,
        startMs: Long = 0L,
    ) {
        if (taskId.isBlank() || durationMs < 0) return
        eventsByTaskId.computeIfAbsent(taskId) { mutableListOf() }.add(
            InferenceStageEvent(
                stageId = stageId,
                label = label,
                startMs = startMs,
                durationMs = durationMs.coerceAtLeast(0L),
                status = status,
                detail = detail,
            ),
        )
        val stageMessage = buildString {
            append("stage=$stageId label=$label durationMs=$durationMs status=$status")
            if (!detail.isNullOrBlank()) append(" detail=$detail")
        }
        InferenceTaskExecutionLogCapture.append(taskId, Log.DEBUG, "InferenceStage", stageMessage)
    }

    fun peekForTask(taskId: String): List<InferenceStageEvent> =
        eventsByTaskId[taskId]?.toList().orEmpty()

    fun drainForTask(taskId: String): List<InferenceStageEvent> {
        val list = eventsByTaskId.remove(taskId) ?: return emptyList()
        return list.toList()
    }

    fun discard(taskId: String) {
        eventsByTaskId.remove(taskId)
    }

    fun snapshotTaskIds(): Set<String> = snapshotConcurrentKeys(eventsByTaskId)

    /** 丢弃不在 [retainedTaskIds] 中的未落库阶段缓存。 */
    fun pruneOrphansExcept(retainedTaskIds: Set<String>) {
        val keep = retainedTaskIds.filter { it.isNotBlank() }.toSet()
        eventsByTaskId.keys.removeIf { it !in keep }
    }
}
