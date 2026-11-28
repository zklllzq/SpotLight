package com.xmankevin.lightspot.data.llm.orchestration
import com.xmankevin.lightspot.data.prefs.InferenceTaskHistoryDataStore
import com.xmankevin.lightspot.data.insight.profile.AiUserProfileHistorySnapshot
import kotlinx.coroutines.CoroutineScope
import java.util.concurrent.ConcurrentHashMap

import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import com.xmankevin.lightspot.data.llm.PendingBatchTerminal
/**
 * L3 记录层：推理任务历史记录写入器（薄抽取）。
 *
 * 封装 [InferenceTaskHistoryDataStore] 写入入口与 batch 历史状态：
 * - [pendingBatchTerminalByTaskId]：batch 任务终态暂存（待 submitBatchForegroundStats 消费）；
 * - [batchHistorySubmittedTaskIds]：已提交 batch 历史的 taskId 集（防重复/清理）；
 * - [batchGenerationByTaskId]：batch 代际（旧 worker dequeue 校验 isCurrentBatchGeneration）。
 *
 * 历史记录字段计算（snapshot/token/stageEvents/links/podcast 等）留 [InferenceTaskCoordinator]，
 * coordinator 构造 [InferenceTaskRecord] 后调 [addRecord] 写入；batch 状态经本类 API 读写。
 */
class InferenceHistoryRecorder(
    private val historyStore: InferenceTaskHistoryDataStore?,
    private val scope: CoroutineScope,
) {

    private val pendingBatchTerminalByTaskId = ConcurrentHashMap<String, PendingBatchTerminal>()
    private val batchHistorySubmittedTaskIds = ConcurrentHashMap.newKeySet<String>()
    private val batchGenerationByTaskId = ConcurrentHashMap<String, Long>()

    /** 是否接入历史存储（coordinator 用于跳过历史写入路径）。 */
    val hasHistoryStore: Boolean get() = historyStore != null

    /** 写入单条历史记录（调用方负责构造 record 字段，本方法仅做 store 写入）。 */
    suspend fun addRecord(
        record: InferenceTaskRecord,
        capturedExecutionLogLines: List<String>? = null,
        aiProfileBefore: AiUserProfileHistorySnapshot? = null,
        aiProfileAfter: AiUserProfileHistorySnapshot? = null,
    ) {
        historyStore?.addRecord(record, capturedExecutionLogLines, aiProfileBefore, aiProfileAfter)
    }

    // --- batch 终态暂存 ---

    internal fun getPendingBatchTerminal(taskId: String): PendingBatchTerminal? =
        pendingBatchTerminalByTaskId[taskId]

    internal fun setPendingBatchTerminal(taskId: String, terminal: PendingBatchTerminal) {
        pendingBatchTerminalByTaskId[taskId] = terminal
    }

    fun removePendingBatchTerminal(taskId: String) {
        pendingBatchTerminalByTaskId.remove(taskId)
    }

    // --- batch 已提交标记 ---

    fun markBatchHistorySubmitted(taskId: String) {
        batchHistorySubmittedTaskIds.add(taskId)
    }

    fun removeBatchHistorySubmitted(taskId: String) {
        batchHistorySubmittedTaskIds.remove(taskId)
    }

    // --- batch 代际（原子递增） ---

    /** 原子递增 batch 代际并返回新值。 */
    fun incBatchGeneration(taskId: String): Long {
        var next = 0L
        batchGenerationByTaskId.compute(taskId) { _, cur ->
            next = (cur ?: 0L) + 1L
            next
        }
        return next
    }

    fun getBatchGeneration(taskId: String): Long =
        batchGenerationByTaskId[taskId] ?: 0L

    /** 历史删除/取消：清理指定 taskId 的 batch 状态（三 map）。 */
    fun purgeForTask(taskId: String) {
        pendingBatchTerminalByTaskId.remove(taskId)
        batchHistorySubmittedTaskIds.remove(taskId)
        batchGenerationByTaskId.remove(taskId)
    }
}
