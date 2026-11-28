package com.xmankevin.lightspot.data.llm

import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext

/**
 * 首页批量 AI 速览等场景：用统一 taskId 采集云端分步耗时并写入**一条**批量历史；
 * 与 [reportCloudTask] 配合时，推理列表仍按篇入队，云侧 metrics 归 batch taskId。
 */
object InferenceBatchTelemetry {

    private class BatchTaskIdElement(val taskId: String) : CoroutineContext.Element {
        override val key: CoroutineContext.Key<*> = Key
        companion object Key : CoroutineContext.Key<BatchTaskIdElement>
    }

    fun taskIdFromContext(context: CoroutineContext): String? =
        context[BatchTaskIdElement.Key]?.taskId?.takeIf { it.isNotBlank() }

    suspend fun currentTaskId(): String? = taskIdFromContext(coroutineContext)

    suspend fun <T> withBatchTask(taskId: String, block: suspend () -> T): T {
        if (taskId.isBlank()) return block()
        return kotlinx.coroutines.withContext(BatchTaskIdElement(taskId)) { block() }
    }
}
