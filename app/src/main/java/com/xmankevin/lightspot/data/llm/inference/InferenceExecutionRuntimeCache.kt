package com.xmankevin.lightspot.data.llm.inference

import com.xmankevin.lightspot.data.llm.cloud.CloudHttpTimingRecorder
import com.xmankevin.lightspot.data.llm.orchestration.InferenceExecutionGraph
import com.xmankevin.lightspot.data.llm.orchestration.InferenceTaskExecutionLogCapture
/**
 * 推理任务运行期执行情况缓存（阶段事件、云端 HTTP 耗时、协调器侧 taskId 映射等）。
 * 历史卡片删除或持久化修剪后同步清理，避免无关联 taskId 残留。
 */
object InferenceExecutionRuntimeCache {

    fun purgeForTaskIds(taskIds: Set<String>) {
        if (taskIds.isEmpty()) return
        val coordinator = InferenceExecutionGraph.runtime?.inferenceTaskCoordinator
        val stageRecorder = InferenceExecutionGraph.runtime?.inferenceStageRecorder
        taskIds.forEach { taskId ->
            if (taskId.isBlank()) return@forEach
            coordinator?.purgeRuntimeCachesForTask(taskId)
            stageRecorder?.discard(taskId)
            CloudHttpTimingRecorder.discard(taskId)
            InferenceTaskExecutionLogCapture.discard(taskId)
        }
    }

    /**
     * 移除运行期缓存中「不在 [retainedTaskIds]」的 taskId（历史已删、且非当前队列活跃任务）。
     */
    fun pruneOrphans(retainedTaskIds: Set<String>) {
        val keep = retainedTaskIds.filter { it.isNotBlank() }.toSet()
        InferenceExecutionGraph.runtime?.inferenceStageRecorder
            ?.pruneOrphansExcept(keep)
        CloudHttpTimingRecorder.pruneOrphansExcept(keep)
        InferenceExecutionGraph.runtime?.inferenceTaskCoordinator
            ?.pruneRuntimeCachesExcept(keep)
        InferenceTaskExecutionLogCapture.pruneOrphansExcept(keep)
    }
}
