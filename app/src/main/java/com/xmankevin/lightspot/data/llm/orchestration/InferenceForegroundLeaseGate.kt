package com.xmankevin.lightspot.data.llm.orchestration

import android.util.Log
import com.xmankevin.lightspot.data.llm.InferenceBackendLabels
import com.xmankevin.lightspot.data.llm.InferenceTaskQueueState
import com.xmankevin.lightspot.data.llm.aisearch.AI_SEARCH_TASK_TYPE
import com.xmankevin.lightspot.data.llm.aisearch.allowsConcurrentOnDeviceRunning

/**
 * L2 调度层：前台租约授予门禁。
 *
 * 在 [InferenceLeaseRegistry.lock] 原子区间内完成「能否授予 → 写 holder」与阻塞原因诊断；
 * 双 lane（cloud / on_device）各至多一个 holder，端侧 AI 搜索按 mem-138 书面例外可与 1 个生成并行。
 * 只读 [InferenceTaskStateManager] 的队列快照与活跃集，不改队列状态。
 */
internal class InferenceForegroundLeaseGate(
    private val stateManager: InferenceTaskStateManager,
    private val leaseRegistry: InferenceLeaseRegistry,
    private val trace: (taskId: String, priority: Int, message: String) -> Unit,
) {
    fun laneIsCloud(backend: String): Boolean = InferenceBackendLabels.isCloudLikeBackend(backend)

    fun tryGrant(taskId: String): Boolean {
        synchronized(leaseRegistry.lock) {
            if (!canGrantUnlocked(taskId, clearStale = true)) return false
            val state = stateManager.currentQueueState()
            val backend = (state.runningTasks + state.queuedTasks)
                .firstOrNull { it.taskId == taskId }
                ?.backend ?: return false
            val taskType = (state.runningTasks + state.queuedTasks)
                .firstOrNull { it.taskId == taskId }
                ?.taskType
            if (!laneIsCloud(backend) && taskType == AI_SEARCH_TASK_TYPE) {
                leaseRegistry.setOnDeviceAiSearchHolder(taskId)
            } else {
                leaseRegistry.setLeaseHolderForLane(laneIsCloud(backend), taskId)
            }
            trace(taskId, Log.INFO, "lease_granted: taskId=$taskId lane=${if (laneIsCloud(backend)) "cloud" else "on_device"}")
            return true
        }
    }

    fun release(taskId: String) {
        if (leaseRegistry.clearLeaseHolderIfMatch(taskId, cloudLane = true)) {
            trace(taskId, Log.INFO, "lease_released: taskId=$taskId lane=cloud")
        }
        if (leaseRegistry.clearLeaseHolderIfMatch(taskId, cloudLane = false)) {
            trace(taskId, Log.INFO, "lease_released: taskId=$taskId lane=on_device")
        }
    }

    /**
     * 只读：排队中的任务此刻拿不到租约。界面的等待态以此为准，不另算一套规则；残留租约按可清除处理，不在这里清。
     */
    fun isBlocked(taskId: String): Boolean {
        synchronized(leaseRegistry.lock) {
            val state = stateManager.currentQueueState()
            if (state.runningTasks.any { it.taskId == taskId }) return false
            if (state.queuedTasks.none { it.taskId == taskId }) return false
            return !canGrantUnlocked(taskId, clearStale = false)
        }
    }

    /**
     * 长时间拿不到租约时的阻塞原因（仅诊断，不改变状态）。
     * 返回 null 表示当前检查路径下无明确阻塞（可能为竞态下一拍即成功）。
     */
    fun diagnoseBlockReason(taskId: String): String? {
        synchronized(leaseRegistry.lock) {
            val state = stateManager.currentQueueState()
            val task = (state.runningTasks + state.queuedTasks).firstOrNull { it.taskId == taskId }
                ?: return "task_not_in_queue"
            val cloudLane = laneIsCloud(task.backend)
            val laneHolder = leaseRegistry.leaseHolderForLane(cloudLane)
            if (laneHolder != null && laneHolder != taskId) {
                val holder = (state.runningTasks + state.queuedTasks)
                    .firstOrNull { it.taskId == laneHolder }
                return "lease_held_by=$laneHolder type=${holder?.taskType} lane=${if (cloudLane) "cloud" else "on_device"}"
            }
            if (task.isBackgroundBatch) return null
            if (task.dependencyPhase != null) {
                val predId = task.dependencyPredecessorTaskId
                val predPresent = predId != null &&
                    (state.runningTasks + state.queuedTasks).any { it.taskId == predId }
                return "dependency_phase=${task.dependencyPhase} pred=$predId present=$predPresent"
            }
            task.dependencyPredecessorTaskId?.let { predId ->
                val pred = (state.runningTasks + state.queuedTasks).firstOrNull { it.taskId == predId }
                if (pred != null) {
                    return "waiting_for_predecessor=$predId type=${pred.taskType}"
                }
            }
            val otherActiveForeground = state.runningTasks.firstOrNull {
                !it.isBackgroundBatch &&
                    it.taskId != taskId &&
                    it.taskId in stateManager.activeTaskIds &&
                    laneIsCloud(it.backend) == cloudLane
            }
            if (otherActiveForeground != null) {
                return "other_active_foreground=${otherActiveForeground.taskId} type=${otherActiveForeground.taskType} lane=${if (cloudLane) "cloud" else "on_device"}"
            }
            return "unknown_block"
        }
    }

    private fun canGrantUnlocked(taskId: String, clearStale: Boolean): Boolean {
        val state = stateManager.currentQueueState()
        val task = (state.runningTasks + state.queuedTasks).firstOrNull { it.taskId == taskId } ?: return false
        val cloudLane = laneIsCloud(task.backend)
        val laneHolder = leaseRegistry.leaseHolderForLane(cloudLane)
        val aiSearchHolder = if (!cloudLane) leaseRegistry.leaseHolderOnDeviceAiSearch() else null
        val incomingIsAiSearch = task.taskType == AI_SEARCH_TASK_TYPE
        if (incomingIsAiSearch && !cloudLane) {
            if (aiSearchHolder != null && aiSearchHolder != taskId) {
                val holderStillRunning = state.runningTasks.any {
                    it.taskId == aiSearchHolder && it.taskId in stateManager.activeTaskIds
                }
                if (holderStillRunning) return false
                if (clearStale) leaseRegistry.clearLeaseHolderIfMatch(aiSearchHolder, cloudLane = false)
            }
        } else if (laneHolder != null && laneHolder != taskId) {
            // lease 持有者已不在运行组（完成/取消未释放 lease）→ 残留，清除后继续授予
            val holderStillRunning = state.runningTasks.any {
                it.taskId == laneHolder && it.taskId in stateManager.activeTaskIds
            }
            if (holderStillRunning) return false
            if (clearStale) {
                leaseRegistry.clearLeaseHolderIfMatch(laneHolder, cloudLane)
                trace(
                    taskId,
                    Log.WARN,
                    "canGrantForegroundLease: stale lease cleared lane=${if (cloudLane) "cloud" else "on_device"} holder=$laneHolder",
                )
            }
        }
        if (task.isBackgroundBatch) return true
        if (task.dependencyPhase != null) return false
        task.dependencyPredecessorTaskId?.let { predId ->
            if ((state.runningTasks + state.queuedTasks).any { it.taskId == predId }) return false
        }
        val otherTypes = state.runningTasks
            .filter {
                !it.isBackgroundBatch &&
                    it.taskId != taskId &&
                    it.taskId in stateManager.activeTaskIds &&
                    laneIsCloud(it.backend) == cloudLane
            }
            .map { it.taskType }
        if (otherTypes.isEmpty()) return true
        if (!cloudLane) {
            return allowsConcurrentOnDeviceRunning(
                incomingTaskType = task.taskType,
                runningTaskTypes = otherTypes,
            )
        }
        return false
    }
}

/** [InferenceForegroundLeaseGate] 判定读到的队列字段：任务进出、后端、依赖阶段；不含进度，进度变化不触发重判。 */
internal fun InferenceTaskQueueState.toForegroundLeaseInputs(): List<String> =
    runningTasks.map { "run|${it.taskId}|${it.backend}" } +
        queuedTasks.map { "queue|${it.taskId}|${it.backend}|${it.dependencyPhase}|${it.dependencyPredecessorTaskId}" }
