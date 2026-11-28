package com.xmankevin.lightspot.data.insight.triage
/**
 * 端侧首页分流单次 [OnDeviceTaskQueue.run] 的收尾语义；云路径恒为 null。
 */
sealed class OnDeviceTriageRunOutcome {
    data object Complete : OnDeviceTriageRunOutcome()

    /** 至少一批硬失败（两趟 attempt 后仍 timeout/抛错），且另有批次已成功合并。 */
    data class Partial(
        val failedBatchIndices: List<Int>,
        val totalBatches: Int,
    ) : OnDeviceTriageRunOutcome()
}
