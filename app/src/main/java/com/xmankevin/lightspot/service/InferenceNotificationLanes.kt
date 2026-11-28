package com.xmankevin.lightspot.service

import com.xmankevin.lightspot.data.llm.ForegroundWorkOutcome
import com.xmankevin.lightspot.data.llm.InferenceBackendLabels
import com.xmankevin.lightspot.data.llm.InferenceTaskState

/**
 * 推理通知三车道选任：前台端侧 / 前台云侧（含端云协同）各自只看自己的任务。
 * 后台预向量化不走这里，由 [InferenceService.updateBackground] 单独写入。
 */
internal object InferenceNotificationLanes {
    const val TerminalHoldMs = 2500L

    fun isCloudLane(backend: String): Boolean =
        InferenceBackendLabels.isCloudLikeBackend(backend)

    fun pickOnDevice(
        running: List<InferenceTaskState>,
        queued: List<InferenceTaskState>,
    ): InferenceTaskState? = pick(running, queued, cloud = false)

    fun pickCloud(
        running: List<InferenceTaskState>,
        queued: List<InferenceTaskState>,
    ): InferenceTaskState? = pick(running, queued, cloud = true)

    private fun pick(
        running: List<InferenceTaskState>,
        queued: List<InferenceTaskState>,
        cloud: Boolean,
    ): InferenceTaskState? {
        val match: (InferenceTaskState) -> Boolean = { isCloudLane(it.backend) == cloud }
        return running.firstOrNull(match) ?: queued.firstOrNull(match)
    }

    fun backendLabel(backend: String, modelPipeline: String?): String =
        InferenceBackendLabels.cardBackendLabel(backend, modelPipeline)

    fun terminalPhase(outcome: ForegroundWorkOutcome, partialSuccess: Boolean): String = when {
        outcome == ForegroundWorkOutcome.CancelledWithProgress -> "已取消"
        outcome == ForegroundWorkOutcome.Failed -> "执行失败"
        partialSuccess || outcome == ForegroundWorkOutcome.FailedWithProgress -> "部分运行成功"
        else -> "执行成功"
    }
}
