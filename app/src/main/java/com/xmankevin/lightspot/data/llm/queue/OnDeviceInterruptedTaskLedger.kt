package com.xmankevin.lightspot.data.llm.queue

import android.util.Log
import com.xmankevin.lightspot.data.llm.InterruptedTaskDescriptor
import com.xmankevin.lightspot.data.prefs.InterruptedTaskDataStore
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.data.prefs.OUTPUT_GARBAGE_FAILURE_REASON
import com.xmankevin.lightspot.data.prefs.OUTPUT_GARBAGE_FAILURE_TYPE
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private const val RETRY_FAILURE_TYPE_CRASH_RECOVERED = "CRASH_RECOVERED"
private const val RETRY_FAILURE_TYPE_TIMEOUT = "TIMEOUT"
private const val RETRY_FAILURE_TYPE_EXECUTION_FAILED = "EXECUTION_FAILED"
private const val RETRY_FAILURE_REASON_CRASH_RECOVERED = "应用异常退出或进程被杀，任务已中断"

/**
 * 端侧队列的「已中断任务」账本：入队即登记 CRASH_RECOVERED（进程被杀可恢复），
 * 执行失败时改写失败类型/原因，完成或取消后移除。所有写库都在 [scope] 上以 IO 派发异步执行，
 * 与队列 worker 线程解耦；[store] 为 null 时全部为 no-op。
 */
internal class OnDeviceInterruptedTaskLedger(
    private val store: InterruptedTaskDataStore?,
    private val scope: CoroutineScope,
) {
    private data class RetryFailureInfo(val failureType: String, val failureReason: String)

    private fun failureInfoFromThrowable(error: Throwable): RetryFailureInfo {
        val message = (error.message ?: "").trim()
        val lower = message.lowercase()
        return when {
            lower.contains("garbage") || lower.contains("乱码") ->
                RetryFailureInfo(OUTPUT_GARBAGE_FAILURE_TYPE, OUTPUT_GARBAGE_FAILURE_REASON)
            lower.contains("timeout") || lower.contains("超时") ->
                RetryFailureInfo(RETRY_FAILURE_TYPE_TIMEOUT, "推理超时，请稍后重试")
            message.isNotBlank() ->
                RetryFailureInfo(RETRY_FAILURE_TYPE_EXECUTION_FAILED, message.take(120))
            else ->
                RetryFailureInfo(RETRY_FAILURE_TYPE_EXECUTION_FAILED, "推理执行失败")
        }
    }

    /** 入队登记：进程被杀后按 CRASH_RECOVERED 进入「已中断」分组。 */
    fun markEnqueued(
        taskId: String,
        slot: ModelSlot,
        taskType: String,
        articleTitle: String?,
        articleLink: String?,
    ) {
        val store = store ?: return
        scope.launch(Dispatchers.IO) {
            runCatching {
                store.upsert(
                    InterruptedTaskDescriptor(
                        taskId = taskId,
                        slot = slot,
                        taskType = taskType,
                        articleTitle = articleTitle,
                        articleLink = articleLink,
                        failureType = RETRY_FAILURE_TYPE_CRASH_RECOVERED,
                        failureReason = RETRY_FAILURE_REASON_CRASH_RECOVERED,
                        failedAt = System.currentTimeMillis(),
                    )
                )
            }.onFailure { e -> Log.e("OnDeviceTaskQueue", "upsert interrupted task failed", e) }
        }
    }

    /** 执行失败：按异常内容归类为 OUTPUT_GARBAGE / TIMEOUT / EXECUTION_FAILED 并写入原因摘要。 */
    fun persistFailure(
        taskId: String,
        slot: ModelSlot,
        taskType: String,
        articleTitle: String?,
        articleLink: String?,
        error: Throwable,
    ) {
        val store = store ?: return
        val info = failureInfoFromThrowable(error)
        scope.launch(Dispatchers.IO) {
            runCatching {
                store.upsert(
                    InterruptedTaskDescriptor(
                        taskId = taskId,
                        slot = slot,
                        taskType = taskType,
                        articleTitle = articleTitle,
                        articleLink = articleLink,
                        failureType = info.failureType,
                        failureReason = info.failureReason,
                        failedAt = System.currentTimeMillis(),
                    )
                )
            }.onFailure { e -> Log.e("OnDeviceTaskQueue", "persist failure reason failed", e) }
        }
    }

    /** 完成 / 取消：立即移出「已中断」列表。 */
    fun remove(taskId: String) {
        val store = store ?: return
        scope.launch(Dispatchers.IO) {
            runCatching { store.removeByTaskId(taskId) }.onFailure { e -> Log.e("OnDeviceTaskQueue", "removeByTaskId failed", e) }
        }
    }

    /** 取消全部：批量移除；空集合仅走一次异步 no-op。 */
    fun removeAll(taskIds: Set<String>) {
        val store = store ?: return
        scope.launch(Dispatchers.IO) {
            runCatching {
                if (taskIds.isNotEmpty()) {
                    store.removeByTaskIds(taskIds)
                }
            }.onFailure { e -> Log.e("OnDeviceTaskQueue", "removeByTaskIds failed", e) }
        }
    }
}
