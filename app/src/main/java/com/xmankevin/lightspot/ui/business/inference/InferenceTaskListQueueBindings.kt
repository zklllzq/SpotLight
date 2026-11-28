package com.xmankevin.lightspot.ui.business.inference

import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationTaskState
import com.xmankevin.lightspot.data.llm.InferenceTaskState
import com.xmankevin.lightspot.data.llm.orchestration.BackgroundPreVecLane
import com.xmankevin.lightspot.data.llm.orchestration.BackgroundPreVecListStructure
import com.xmankevin.lightspot.data.llm.orchestration.InferenceForegroundQueueStructure
import com.xmankevin.lightspot.data.llm.orchestration.InferenceQueueBindingsGraph
import com.xmankevin.lightspot.data.llm.orchestration.backgroundPreVecTaskFromKeys
import com.xmankevin.lightspot.data.llm.orchestration.laneState
import com.xmankevin.lightspot.data.llm.orchestration.toIdentityKey
import com.xmankevin.lightspot.data.llm.orchestration.toProgressKey
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * 推理任务 UI 投影：Composable 订阅（per-task flow / 列表骨架 / 车道切片）。
 * 纯数据骨架在 `data/llm/orchestration/InferenceQueueStructures.kt`，data 层不得反向依赖本文件。
 */

private val queueBindingsRt get() = InferenceQueueBindingsGraph.require()

/** 列表项内订阅单个前台队列任务；仅该 taskId 状态变化时重组对应 Lazy 项（per-task flow，不订阅整份 queueState）。 */
@Composable
fun rememberForegroundQueueTask(taskId: String): InferenceTaskState? {
    val coordinator = queueBindingsRt.inferenceTaskCoordinator
    val task by coordinator.taskStateFlow(taskId).collectAsStateWithLifecycle()
    return task
}

/** 列表骨架：仅订阅前台队列 taskId 列表结构。 */
@Composable
fun rememberForegroundQueueStructure(): InferenceForegroundQueueStructure {
    val coordinator = queueBindingsRt.inferenceTaskCoordinator
    return rememberForegroundQueueStructureFlow(coordinator.foregroundQueueStructure)
}

/** 屏级订阅：运行/排队任务 id 集合，phase 更新不触发重组。 */
@Composable
fun rememberActiveQueueTaskIds(): Set<String> {
    val coordinator = queueBindingsRt.inferenceTaskCoordinator
    val ids by coordinator.activeQueueTaskIds.collectAsStateWithLifecycle()
    return ids
}

@Composable
fun rememberForegroundQueueStructureFlow(
    flow: StateFlow<InferenceForegroundQueueStructure>,
): InferenceForegroundQueueStructure {
    val structure by flow.collectAsStateWithLifecycle()
    return structure
}

/** 列表骨架：仅订阅后台预向量化车道显隐（不含 executedCount 批次）。 */
@Composable
fun rememberBackgroundPreVecListStructure(): BackgroundPreVecListStructure {
    val structure by queueBindingsRt.backgroundPreVectorizationListStructure.collectAsStateWithLifecycle()
    return structure
}

/** 列表项内订阅单条后台预向量化车道；进度与身份分轨 distinct，屏外不随 executedCount 重组。 */
@Composable
fun rememberBackgroundPreVecLane(lane: BackgroundPreVecLane): BackgroundPreVectorizationTaskState {
    val flow = queueBindingsRt.backgroundPreVectorizationState
    val initialTask = remember(lane) { flow.value.laneState(lane) }
    val initialIdentity = remember(lane) { initialTask.toIdentityKey() }
    val initialProgress = remember(lane) { initialTask.toProgressKey() }

    val identityKey by remember(lane) {
        flow.map { it.laneState(lane).toIdentityKey() }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = initialIdentity)

    val progressKey by remember(lane) {
        flow.map { it.laneState(lane).toProgressKey() }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = initialProgress)

    return remember(identityKey, progressKey) {
        backgroundPreVecTaskFromKeys(identityKey, progressKey)
    }
}
