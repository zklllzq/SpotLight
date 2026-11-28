package com.xmankevin.lightspot.data.llm.orchestration

import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.InterruptedTaskDescriptor
import com.xmankevin.lightspot.data.llm.engine.OpenClChunkCompileMetrics
/**
 * 待重试列表的业务身份：同一资讯 + 同一任务族只保留一条。
 * 入队快照按 taskId 覆盖会让同文同类型失败 N 次堆出 N 张卡。
 */
object InterruptedTaskIdentity {
    fun sameRetrySlot(existing: InterruptedTaskDescriptor, incoming: InterruptedTaskDescriptor): Boolean {
        if (!sameTaskFamily(existing.taskType, incoming.taskType)) return false
        if (OpenClChunkCompileMetrics.isTask(existing.taskType) &&
            OpenClChunkCompileMetrics.isTask(incoming.taskType)
        ) {
            return existing.articleTitle == incoming.articleTitle
        }
        val existingLink = existing.articleLink?.takeIf { it.isNotBlank() }
        val incomingLink = incoming.articleLink?.takeIf { it.isNotBlank() }
        return if (existingLink != null || incomingLink != null) {
            existingLink == incomingLink
        } else {
            true
        }
    }

    fun isFavoriteSummaryFamily(taskType: String): Boolean =
        InferenceTaskCoordinator.isFavoriteSummaryTaskType(taskType)

    private fun sameTaskFamily(left: String, right: String): Boolean {
        if (left == right) return true
        return isFavoriteSummaryFamily(left) && isFavoriteSummaryFamily(right)
    }
}
