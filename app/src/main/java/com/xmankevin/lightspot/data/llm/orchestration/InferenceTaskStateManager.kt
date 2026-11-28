package com.xmankevin.lightspot.data.llm.orchestration
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap

import com.xmankevin.lightspot.data.llm.InferenceTaskQueueState
import com.xmankevin.lightspot.data.llm.InferenceTaskState
import com.xmankevin.lightspot.util.concurrent.snapshotConcurrentSet

/**
 * L2 调度层：推理任务状态管理器（薄抽取）。
 *
 * 持有队列状态 [_queueState] 与活跃 taskId 集 [_activeTaskIds]，提供基础读写 API。
 * 状态转移方法（stateAfterRemoval / releaseDependentsOfRemovedPredecessor / taskStarted / taskEnqueued 等）
 * 因深度耦合 coordinator 调度逻辑（lease/capability/dependency/predecessor/finalizeForegroundQueueState），
 * 留 [InferenceTaskCoordinator]，通过本类 [updateQueueState] / [currentQueueState] / [activeTaskIds] API 操作。
 */
class InferenceTaskStateManager {

    private val _queueState = MutableStateFlow(InferenceTaskQueueState())

    /** 队列状态只读流（coordinator 暴露为 queueState）。 */
    val queueState: StateFlow<InferenceTaskQueueState> = _queueState.asStateFlow()

    private val _activeTaskIds = ConcurrentHashMap.newKeySet<String>()

    /** 活跃 taskId 只读视图（供 `in` 判断）；增删经 [addActiveTaskId] / [removeActiveTaskId]。 */
    val activeTaskIds: Set<String> get() = _activeTaskIds

    fun currentQueueState(): InferenceTaskQueueState = _queueState.value

    fun updateQueueState(transform: (InferenceTaskQueueState) -> InferenceTaskQueueState) {
        _queueState.update(transform)
    }

    fun setQueueState(state: InferenceTaskQueueState) {
        _queueState.value = state
    }

    fun clearQueueState() {
        _queueState.value = InferenceTaskQueueState()
    }

    fun snapshotActiveTaskIds(): Set<String> = snapshotConcurrentSet(_activeTaskIds)

    fun addActiveTaskId(taskId: String) {
        _activeTaskIds.add(taskId)
    }

    fun removeActiveTaskId(taskId: String) {
        _activeTaskIds.remove(taskId)
    }

    fun clearActiveTaskIds() {
        _activeTaskIds.clear()
    }

    /**
     * 前序任务出队（完成/失败/取消）后，解除所有 dependencyPredecessorTaskId 指向它的后继等待。
     * 纯状态计算（无副作用）；coordinator.stateAfterRemoval 调本方法后自行触发 dependencyReleaseNotifier。
     *
     * @return 更新后的队列状态 + 被解除依赖的后继列表（供 coordinator kick worker）。
     */
    fun releaseDependentsOfRemovedPredecessor(
        state: InferenceTaskQueueState,
        removedPredecessorId: String,
    ): Pair<InferenceTaskQueueState, List<InferenceTaskState>> {
        val released = mutableListOf<InferenceTaskState>()
        fun releaseIfBlockedBy(task: InferenceTaskState): InferenceTaskState {
            if (task.dependencyPredecessorTaskId != removedPredecessorId) return task
            val updated = task.copy(
                dependencyPhase = null,
                dependencyPredecessorTaskId = null,
                status = InferenceTaskState.TaskStatus.Queued,
                phase = "排队中",
            )
            released.add(updated)
            return updated
        }
        return state.copy(
            runningTasks = state.runningTasks.map(::releaseIfBlockedBy),
            queuedTasks = state.queuedTasks.map(::releaseIfBlockedBy),
        ) to released
    }

    // --- L2 状态转移：队列不变量维护（自 coordinator 277-402 迁入，纯状态计算） ---

    /** 保证 dependencyPredecessorTaskId 拓扑：前序在排队组内时不得排在其依赖者之后。 */
    internal fun enforceDependencyPredecessorOrder(state: InferenceTaskQueueState): InferenceTaskQueueState {
        val queued = state.queuedTasks.toMutableList()
        if (queued.isEmpty()) return state
        val runningIds = state.runningTasks.map { it.taskId }.toSet()
        var changed = true
        while (changed) {
            changed = false
            for (depIdx in queued.indices) {
                val task = queued[depIdx]
                val predId = task.dependencyPredecessorTaskId ?: continue
                if (predId in runningIds) continue
                val predIdx = queued.indexOfFirst { it.taskId == predId }
                if (predIdx < 0 || predIdx <= depIdx) continue
                val pred = queued.removeAt(predIdx)
                queued.add(depIdx, pred)
                changed = true
                break
            }
        }
        return state.copy(queuedTasks = queued.mapIndexed { index, task -> task.copy(queuePosition = index + 1) })
    }

    /** 队列不变量整合：demote 幽灵 running → demote 依赖等待 → enforce 前序拓扑 → 重排 queuePosition。 */
    internal fun finalizeForegroundQueueState(state: InferenceTaskQueueState): InferenceTaskQueueState {
        val withoutGhostRunning = demoteNonActiveRunningTasks(state)
        val withoutDepRunning = demoteDependencyWaitingFromRunning(withoutGhostRunning)
        val ordered = enforceDependencyPredecessorOrder(withoutDepRunning)
        return ordered.copy(
            queuedTasks = ordered.queuedTasks.mapIndexed { index, task ->
                task.copy(queuePosition = index + 1)
            },
        )
    }

    /** 运行组不变量：仅 taskStarted 写入 _activeTaskIds 后任务可留在 running；其余退回排队组。 */
    internal fun demoteNonActiveRunningTasks(state: InferenceTaskQueueState): InferenceTaskQueueState {
        val (ghostRunning, keepRunning) = state.runningTasks.partition { running ->
            !running.isBackgroundBatch && running.taskId !in _activeTaskIds
        }
        if (ghostRunning.isEmpty()) return state
        val queuedIds = state.queuedTasks.map { it.taskId }.toSet()
        val toAppend = ghostRunning
            .filter { it.taskId !in queuedIds }
            .map { task ->
                task.copy(
                    status = InferenceTaskState.TaskStatus.Queued,
                    phase = task.dependencyPhase ?: "排队中",
                )
            }
        if (toAppend.isEmpty()) return state.copy(runningTasks = keepRunning)
        return state.copy(
            runningTasks = keepRunning,
            queuedTasks = state.queuedTasks + toAppend,
        )
    }

    /** 带 dependencyPhase 的任务不得留在 running 组，统一退回排队并保留依赖文案。 */
    internal fun demoteDependencyWaitingFromRunning(state: InferenceTaskQueueState): InferenceTaskQueueState {
        val (depRunning, keepRunning) = state.runningTasks.partition { it.dependencyPhase != null }
        if (depRunning.isEmpty()) return state
        val queuedIds = state.queuedTasks.map { it.taskId }.toSet()
        val toAppend = depRunning
            .filter { it.taskId !in queuedIds }
            .map { task ->
                task.copy(
                    status = InferenceTaskState.TaskStatus.Queued,
                    phase = task.dependencyPhase!!,
                )
            }
        if (toAppend.isEmpty()) {
            return state.copy(runningTasks = keepRunning)
        }
        return state.copy(
            runningTasks = keepRunning,
            queuedTasks = state.queuedTasks + toAppend,
        )
    }

    /** 队首插入（insertAtFront 且已有排队任务时使用）。 */
    internal fun insertQueuedAtFront(
        state: InferenceTaskQueueState,
        task: InferenceTaskState,
    ): InferenceTaskQueueState {
        val inserted = task.copy(
            status = InferenceTaskState.TaskStatus.Queued,
            phase = "排队中",
            queuePosition = 1,
        )
        val renumbered = state.queuedTasks.mapIndexed { i, t -> t.copy(queuePosition = i + 2) }
        return state.copy(queuedTasks = listOf(inserted) + renumbered)
    }

    /** 前台任务入队：一律进入排队组；仅 taskStarted 可进入运行组。 */
    internal fun enqueueForegroundTask(
        state: InferenceTaskQueueState,
        newTask: InferenceTaskState,
        backend: String,
        isBackgroundBatch: Boolean,
    ): InferenceTaskQueueState {
        // 防御：taskId 已在 running 或 queued 时不重复入队，避免 UI LazyColumn key 重复 crash。
        val taskId = newTask.taskId
        if (state.runningTasks.any { it.taskId == taskId } || state.queuedTasks.any { it.taskId == taskId }) {
            Log.w(
                "InferenceTaskStateManager",
                "enqueueForegroundTask: drop duplicate taskId=$taskId " +
                    "inRunning=${state.runningTasks.any { it.taskId == taskId }} " +
                    "inQueued=${state.queuedTasks.any { it.taskId == taskId }}",
            )
            return state
        }
        if (newTask.dependencyPhase != null) {
            val pos = state.queuedTasks.size + 1
            return state.copy(
                queuedTasks = state.queuedTasks + newTask.copy(
                    status = InferenceTaskState.TaskStatus.Queued,
                    phase = newTask.dependencyPhase,
                    queuePosition = pos,
                ),
            )
        }
        val hasBlockingForeground = state.runningTasks.any {
            !it.isBackgroundBatch && it.taskId in _activeTaskIds
        }
        val queuedTask = newTask.copy(
            status = InferenceTaskState.TaskStatus.Queued,
            phase = "排队中",
        )
        return if (hasBlockingForeground && !isBackgroundBatch) {
            val pos = state.queuedTasks.size + 1
            state.copy(queuedTasks = state.queuedTasks + queuedTask.copy(queuePosition = pos))
        } else if (state.queuedTasks.isEmpty()) {
            state.copy(queuedTasks = listOf(queuedTask.copy(queuePosition = 1)))
        } else {
            insertQueuedAtFront(state, queuedTask)
        }
    }
}
