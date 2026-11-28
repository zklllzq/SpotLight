package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.llm.orchestration.BackgroundPreVecLane
import com.xmankevin.lightspot.data.llm.ForegroundHistoryMode
import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import com.xmankevin.lightspot.data.llm.InterruptedTaskDescriptor
import com.xmankevin.lightspot.data.llm.defaultForegroundHistoryMode

/**
 * 推理任务列表扁平行模型：单 LazyColumn + 稳定 Lazy key，组间位移走 placement、筛选新 key 才 fade。
 * 禁止按 running/queued/history 拆多个 items{} 块（否则组标题增删与卡片 fade 叠加卡顿）。
 */
internal sealed interface InferenceTaskListRow {
    val lazyKey: String
    val contentType: String
    val cardTopSpacing: Boolean

    data class SectionHeader(
        val sectionId: String,
        val label: String,
    ) : InferenceTaskListRow {
        override val lazyKey: String = "inf_hdr_$sectionId"
        override val contentType: String = "section_header"
        override val cardTopSpacing: Boolean = false
    }

    data class SectionSpacer(
        val spacerId: String,
    ) : InferenceTaskListRow {
        override val lazyKey: String = "inf_spc_$spacerId"
        override val contentType: String = "section_spacer"
        override val cardTopSpacing: Boolean = false
    }

    data class BackgroundLane(
        val laneKey: String,
        override val cardTopSpacing: Boolean,
    ) : InferenceTaskListRow {
        override val lazyKey: String =
            BackgroundPreVecLane.fromKey(laneKey)?.let { InferenceTaskListLazyKeys.background(it) }
                ?: "inf_bg_$laneKey"
        override val contentType: String = "bg_card"
    }

    data class RunningTask(
        val taskId: String,
        override val cardTopSpacing: Boolean,
    ) : InferenceTaskListRow {
        override val lazyKey: String = InferenceTaskListLazyKeys.running(taskId)
        override val contentType: String = "task_card"
    }

    data class QueuedTask(
        val taskId: String,
        override val cardTopSpacing: Boolean,
    ) : InferenceTaskListRow {
        override val lazyKey: String = InferenceTaskListLazyKeys.queued(taskId)
        override val contentType: String = "task_card"
    }

    data class InterruptedTask(
        val taskId: String,
        override val cardTopSpacing: Boolean,
    ) : InferenceTaskListRow {
        override val lazyKey: String = InferenceTaskListLazyKeys.foreground(taskId)
        override val contentType: String = "task_card"
    }

    data class HistoryRecord(
        val recordKey: String,
        val taskId: String,
        val taskType: String,
        val keepLiveKey: Boolean,
        override val cardTopSpacing: Boolean,
    ) : InferenceTaskListRow {
        override val lazyKey: String = if (keepLiveKey) {
            InferenceTaskListLazyKeys.foreground(taskId)
        } else {
            InferenceTaskListLazyKeys.history(recordKey)
        }
        override val contentType: String = "task_card"
    }
}

internal fun buildInferenceTaskListRows(
    backgroundLaneKeys: List<String>,
    filteredRunningIds: List<String>,
    filteredQueuedIds: List<String>,
    interruptedIds: List<String>,
    filteredHistoryRecords: List<InferenceTaskRecord>,
    recordKeyOf: (InferenceTaskRecord) -> String,
): List<InferenceTaskListRow> = buildList {
    if (backgroundLaneKeys.isNotEmpty()) {
        add(InferenceTaskListRow.SectionHeader("bg", "后台任务"))
        backgroundLaneKeys.forEachIndexed { index, laneKey ->
            add(InferenceTaskListRow.BackgroundLane(laneKey, cardTopSpacing = index > 0))
        }
        add(InferenceTaskListRow.SectionSpacer("after_bg"))
    }
    if (filteredRunningIds.isNotEmpty()) {
        add(InferenceTaskListRow.SectionHeader("running", "运行中"))
        filteredRunningIds.forEachIndexed { index, taskId ->
            add(InferenceTaskListRow.RunningTask(taskId, cardTopSpacing = index > 0))
        }
    }
    if (filteredQueuedIds.isNotEmpty()) {
        if (filteredRunningIds.isNotEmpty()) {
            add(InferenceTaskListRow.SectionSpacer("before_queued"))
        }
        add(
            InferenceTaskListRow.SectionHeader(
                sectionId = "queued",
                label = "排队中：${filteredQueuedIds.size} 个任务",
            ),
        )
        filteredQueuedIds.forEachIndexed { index, taskId ->
            add(InferenceTaskListRow.QueuedTask(taskId, cardTopSpacing = index > 0))
        }
    }
    if (interruptedIds.isNotEmpty()) {
        if (filteredRunningIds.isNotEmpty() || filteredQueuedIds.isNotEmpty()) {
            add(InferenceTaskListRow.SectionSpacer("before_interrupted"))
        }
        add(InferenceTaskListRow.SectionHeader("interrupted", "待重试（${interruptedIds.size}）"))
        interruptedIds.forEachIndexed { index, taskId ->
            add(InferenceTaskListRow.InterruptedTask(taskId, cardTopSpacing = index > 0))
        }
    }
    if (filteredHistoryRecords.isNotEmpty()) {
        if (filteredRunningIds.isNotEmpty() || filteredQueuedIds.isNotEmpty() || interruptedIds.isNotEmpty()) {
            add(InferenceTaskListRow.SectionSpacer("before_history"))
        }
        add(InferenceTaskListRow.SectionHeader("history", "历史记录"))
        val liveTaskIds = (filteredRunningIds + filteredQueuedIds + interruptedIds).toMutableSet()
        filteredHistoryRecords.forEachIndexed { index, record ->
            val keepLiveKey = record.taskId !in liveTaskIds && liveTaskIds.add(record.taskId)
            add(
                InferenceTaskListRow.HistoryRecord(
                    recordKey = recordKeyOf(record),
                    taskId = record.taskId,
                    taskType = record.taskType,
                    keepLiveKey = keepLiveKey,
                    cardTopSpacing = index > 0,
                ),
            )
        }
    }
}

/** 纯函数：本帧相对上一帧 Lazy 全局新增的 key（筛选入列 fade；组间同 key 位移不 fade）。 */
internal fun computeNewEnterLazyKeys(
    previousKeys: Set<String>?,
    currentKeys: Set<String>,
): Set<String> = if (previousKeys == null) {
    emptySet()
} else {
    currentKeys - previousKeys
}

/** 这一行任务卡的入口键（与卡片登记的 taskId 一致）；组标题、间隔、后台车道没有。 */
internal fun InferenceTaskListRow.anchorTaskId(): String? = when (this) {
    is InferenceTaskListRow.RunningTask -> taskId
    is InferenceTaskListRow.QueuedTask -> taskId
    is InferenceTaskListRow.InterruptedTask -> taskId
    is InferenceTaskListRow.HistoryRecord -> taskId
    else -> null
}

internal fun isInferenceTaskListCardRow(row: InferenceTaskListRow): Boolean =
    row !is InferenceTaskListRow.SectionHeader && row !is InferenceTaskListRow.SectionSpacer

internal fun inferenceTaskListRowUsesBatchStableKey(record: InferenceTaskRecord): Boolean =
    defaultForegroundHistoryMode(record.taskType) == ForegroundHistoryMode.BatchCard
