package com.xmankevin.lightspot.data.llm.inference
import java.util.concurrent.ConcurrentHashMap

/**
 * L3 记录层：推理任务耗时计时器。
 *
 * 持有入队/开始时间戳，提供 duration 计算所需 startedAt 语义：
 * - **PerItem**：仅用 [taskStartedAtMap]（真正进 running 才写），不含排队等待时长；
 * - **BatchCard**：回退 [taskEnqueuedAtMap]，保留整批生命周期时长（含排队）。
 *
 * 由 [InferenceTaskCoordinator] 委托调用，对外 API 不变。
 */
class InferenceDurationTracker {

    private val taskEnqueuedAtMap = ConcurrentHashMap<String, Long>()
    private val taskStartedAtMap = ConcurrentHashMap<String, Long>()

    /** 任务入队时间戳（含排队等待）。 */
    fun recordEnqueued(taskId: String, ts: Long = System.currentTimeMillis()) {
        taskEnqueuedAtMap[taskId] = ts
    }

    /** 任务真正进 running 时记录开始时间戳（幂等，仅首次写生效）。 */
    fun recordStartedIfAbsent(taskId: String, ts: Long) {
        taskStartedAtMap.putIfAbsent(taskId, ts)
    }

    /** batch 前台统计预览 startedAt：优先 pending，回退 startedAt → enqueuedAt。 */
    fun batchPreviewStartedAt(taskId: String, pendingStartedAtMs: Long?): Long =
        pendingStartedAtMs
            ?: taskStartedAtMap[taskId]
            ?: taskEnqueuedAtMap[taskId]
            ?: 0L

    /**
     * 终态消费：返回 (startedAtForDuration, enqueuedAtForFallback)，均从 map 移除。
     * - PerItem 用 [startedAtForDuration]（不含排队）；
     * - BatchCard 用 `startedAtForDuration ?: enqueuedAtForFallback`（整批生命周期）。
     */
    fun consumeForFinish(taskId: String): Pair<Long?, Long?> =
        taskStartedAtMap.remove(taskId) to taskEnqueuedAtMap.remove(taskId)

    /** 历史删除/取消：清理指定 taskId 的时间戳。 */
    fun removeForTask(taskId: String) {
        taskStartedAtMap.remove(taskId)
        taskEnqueuedAtMap.remove(taskId)
    }

    /** 移除不在 [retainedTaskIds] 中的时间戳（历史已删且非活跃队列任务）。 */
    fun pruneExcept(retainedTaskIds: Set<String>) {
        val keep = retainedTaskIds.filter { it.isNotBlank() }.toSet()
        taskStartedAtMap.keys.removeIf { it !in keep }
        taskEnqueuedAtMap.keys.removeIf { it !in keep }
    }

    /** 清空所有时间戳。 */
    fun clear() {
        taskStartedAtMap.clear()
        taskEnqueuedAtMap.clear()
    }
}
