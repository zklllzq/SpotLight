package com.xmankevin.lightspot.data.llm.policy

import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator

/**
 * AI 入队是否插队 / 入尾的唯一判定。调用方不得再各自写 `insertAtFront = true/false` 或按任务类型字面量比对。
 *
 * 三处旧逻辑收口：
 * 1. [com.xmankevin.lightspot.data.llm.OnDeviceTaskQueue] 端侧任务默认插队
 * 2. [com.xmankevin.lightspot.data.llm.aiprofile.AiProfileScheduler] 首页分流链同伴插队
 * 3. OpenCL 分块预热插队；语义搜索 / 收藏摘要明确不插队
 *
 * 云端队尾：主题分类是后台整理型任务，云端串行队列里排到 tail，让路于用户可见任务（[appendToCloudTail]）。
 */
object InferenceEnqueuePolicy {
    /** 云端任务是否进 tail 通道（而非 main 通道）。 */
    fun appendToCloudTail(taskType: String): Boolean =
        taskType == InferenceTaskCoordinator.TASK_TYPE_TOPIC_CLASSIFY

    fun insertAtFront(
        onDeviceImmediate: Boolean = false,
        openClWarmup: Boolean = false,
        homeInboxChainPeer: Boolean = false,
        inboxTriagePreEnqueue: Boolean = false,
        explicitHoldBack: Boolean = false,
    ): Boolean {
        if (explicitHoldBack) return false
        if (onDeviceImmediate || openClWarmup) return true
        return homeInboxChainPeer && !inboxTriagePreEnqueue
    }
}
