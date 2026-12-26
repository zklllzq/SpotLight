package com.xmankevin.lightspot.data.llm.inference

import java.util.concurrent.ConcurrentHashMap

/** 失败任务给列表看的原因：失败时暂存，写历史时取走。 */
class InferenceFailureReasonStore {
    private val byTaskId = ConcurrentHashMap<String, String>()

    /** 新原因为空时保留已暂存的那条。 */
    fun stash(taskId: String, reason: String?) {
        reason?.takeIf { it.isNotBlank() }?.let { byTaskId[taskId] = it }
    }

    fun take(taskId: String): String? = byTaskId.remove(taskId)

    fun peek(taskId: String): String? = byTaskId[taskId]
}
