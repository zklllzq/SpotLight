package com.xmankevin.lightspot.data.llm

import kotlin.coroutines.CoroutineContext

/**
 * 推理上下文：通过协程上下文传递任务 ID，供 LlmTaskRouter 等读取。
 */
data class InferenceContext(val taskId: String) : CoroutineContext.Element {
    companion object Key : CoroutineContext.Key<InferenceContext>
    override val key: CoroutineContext.Key<*> = Key
}

/**
 * 在指定任务上下文中执行代码块。
 */
suspend fun <T> withInferenceContext(taskId: String, block: suspend () -> T): T {
    return kotlinx.coroutines.withContext(InferenceContext(taskId)) {
        block()
    }
}

/**
 * 获取当前协程上下文中的任务 ID。
 */
fun kotlin.coroutines.CoroutineContext.getInferenceTaskId(): String? {
    return this[InferenceContext.Key]?.taskId?.takeIf { it.isNotBlank() }
        ?: InferenceBatchTelemetry.taskIdFromContext(this)
}
