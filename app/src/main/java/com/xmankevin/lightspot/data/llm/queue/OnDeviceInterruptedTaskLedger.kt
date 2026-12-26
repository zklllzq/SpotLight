package com.xmankevin.lightspot.data.llm.queue

import android.util.Log
import com.xmankevin.lightspot.data.llm.InterruptedTaskDescriptor
import com.xmankevin.lightspot.data.prefs.InterruptedTaskDataStore
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.data.prefs.OUTPUT_GARBAGE_FAILURE_REASON
import com.xmankevin.lightspot.data.prefs.OUTPUT_GARBAGE_FAILURE_TYPE
import com.xmankevin.lightspot.util.coroutines.runCatchingCancellable
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val RETRY_FAILURE_TYPE_CRASH_RECOVERED = "CRASH_RECOVERED"
private const val RETRY_FAILURE_TYPE_TIMEOUT = "TIMEOUT"
private const val RETRY_FAILURE_TYPE_EXECUTION_FAILED = "EXECUTION_FAILED"
private const val RETRY_FAILURE_REASON_CRASH_RECOVERED = "应用异常退出或进程被杀，任务已中断"

/**
 * 推理卡片的「已中断任务」账本，只由 [com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator] 持有。
 * 卡片入队即登记 CRASH_RECOVERED（进程被杀可恢复），执行失败时改写失败类型/原因，完成或取消后移除。
 * 所有写库都在 [scope] 上以 IO 派发异步执行；[store] 为 null 时全部为 no-op。
 *
 * 同一 taskId 的登记 / 失败改写 / 移除按世代串行：完成后的移除必须压过仍在路上的入队登记，
 * 否则成功卡会再被写成「进程被杀」。
 */
internal class OnDeviceInterruptedTaskLedger(
    private val store: InterruptedTaskDataStore?,
    private val scope: CoroutineScope,
) {
    private data class RetryFailureInfo(val failureType: String, val failureReason: String)

    private val writeMutex = Mutex()
    private val epochByTaskId = ConcurrentHashMap<String, Long>()

    private fun nextEpoch(taskId: String): Long {
        var next = 0L
        epochByTaskId.compute(taskId) { _, cur ->
            next = (cur ?: 0L) + 1L
            next
        }
        return next
    }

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
        val epoch = nextEpoch(taskId)
        InterruptedTaskPendingRemovalStore.clear(listOf(taskId))
        val store = store ?: return
        scope.launch(Dispatchers.IO) {
            writeMutex.withLock {
                if (epochByTaskId[taskId] != epoch) return@withLock
                runCatchingCancellable {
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
                if (epochByTaskId[taskId] != epoch) {
                    runCatchingCancellable { store.removeByTaskId(taskId) }
                        .onFailure { e -> Log.e("OnDeviceTaskQueue", "drop stale interrupted upsert failed", e) }
                }
            }
        }
    }

    /** 执行失败：按异常内容归类为 OUTPUT_GARBAGE / TIMEOUT / EXECUTION_FAILED 并写入原因摘要。 */
    suspend fun persistFailureAndAwait(
        taskId: String,
        slot: ModelSlot,
        taskType: String,
        articleTitle: String?,
        articleLink: String?,
        error: Throwable,
    ) {
        val store = store ?: return
        val epoch = epochByTaskId[taskId] ?: nextEpoch(taskId)
        val info = failureInfoFromThrowable(error)
        writeMutex.withLock {
            if (epochByTaskId[taskId] != epoch) return@withLock
            runCatchingCancellable {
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
    suspend fun removeAndAwait(taskId: String, epochs: Map<String, Long> = hide(setOf(taskId))) {
        removeAllAndAwait(setOf(taskId), epochs)
    }

    /** 不等落盘的批量移除：当场隐藏，删库在 [scope] 上完成。 */
    fun removeAll(taskIds: Set<String>, epochs: Map<String, Long> = hide(taskIds)) {
        if (taskIds.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            removeAllAndAwait(taskIds, epochs)
        }
    }

    /**
     * 当场隐藏中断卡，并作废仍在路上的入队登记；须在卡片出队之前调用。
     * 返回各任务此刻的轮次，随后的删除只认这一轮。
     */
    fun hide(taskIds: Set<String>): Map<String, Long> {
        val epochs = taskIds.filter { it.isNotBlank() }.associateWith(::nextEpoch)
        InterruptedTaskPendingRemovalStore.mark(epochs.keys)
        return epochs
    }

    suspend fun removeAllAndAwait(taskIds: Set<String>, epochs: Map<String, Long> = hide(taskIds)) {
        if (taskIds.isEmpty()) return
        // 隐藏之后同一任务又重新入队的，快照归新的那一轮，不再碰。
        fun stillThisRound(): Set<String> = epochs.filter { (id, epoch) -> epochByTaskId[id] == epoch }.keys
        InterruptedTaskPendingRemovalStore.mark(stillThisRound())
        val store = store ?: return
        val removed = runCatchingCancellable {
            writeMutex.withLock { store.removeByTaskIds(stillThisRound()) }
        }.onFailure { e -> Log.e("OnDeviceTaskQueue", "removeByTaskIds failed", e) }
        // 成功：继续藏到中断列表流确认消失。失败：卡仍在，撤销隐藏让它回到列表。
        if (removed.isFailure) {
            InterruptedTaskPendingRemovalStore.clear(stillThisRound())
        }
    }
}
