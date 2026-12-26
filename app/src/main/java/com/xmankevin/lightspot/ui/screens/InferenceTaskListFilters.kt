package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import androidx.compose.ui.graphics.vector.ImageVector
import com.xmankevin.lightspot.data.llm.orchestration.BackgroundPreVecLane
import com.xmankevin.lightspot.data.llm.orchestration.ForegroundTaskCapabilityGate
import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import com.xmankevin.lightspot.data.llm.InferenceTaskState
import com.xmankevin.lightspot.data.llm.InterruptedTaskDescriptor
import com.xmankevin.lightspot.data.llm.engine.OpenClChunkCompileMetrics
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.InferenceTaskListStatusFilter
import com.xmankevin.lightspot.util.time.getDateLabelFromEpoch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

internal val InferenceStatusFilterItems: List<Pair<InferenceTaskListStatusFilter, Pair<ImageVector, String>>> = listOf(
    InferenceTaskListStatusFilter.ALL to Pair(Icons.AutoMirrored.Filled.FormatListBulleted, "全部"),
    InferenceTaskListStatusFilter.RUNNING to Pair(Icons.Default.PlayArrow, "生成中"),
    InferenceTaskListStatusFilter.BACKGROUND to Pair(Icons.Default.Storage, "后台任务"),
    InferenceTaskListStatusFilter.HISTORY to Pair(Icons.Default.History, "历史任务"),
    InferenceTaskListStatusFilter.QUEUED to Pair(Icons.Default.Schedule, "排队中"),
    InferenceTaskListStatusFilter.PENDING_RETRY to Pair(Icons.Default.Refresh, "待重试"),
)

/** 将推理任务类型映射为 [AiCapability]；后台预向量化等无对应能力时返回 null。 */
fun inferenceTaskTypeToCapability(taskType: String): AiCapability? =
    ForegroundTaskCapabilityGate.capabilityForTaskType(taskType)

fun matchesInferenceTaskCapabilityFilter(
    taskType: String,
    selectedCapabilities: Set<AiCapability>,
): Boolean {
    if (selectedCapabilities.isEmpty()) return true
    if (OpenClChunkCompileMetrics.isTask(taskType)) return true
    val capability = inferenceTaskTypeToCapability(taskType) ?: return false
    return capability in selectedCapabilities
}

fun matchesInferenceTaskDateFilter(
    epochMs: Long,
    selectedDateLabels: Set<String>,
): Boolean {
    if (selectedDateLabels.isEmpty()) return true
    if (epochMs <= 0L) return false
    return getDateLabelFromEpoch(epochMs) in selectedDateLabels
}

fun shouldShowInferenceTaskStatusSection(
    section: InferenceTaskListStatusFilter,
    selectedStatus: InferenceTaskListStatusFilter,
): Boolean = selectedStatus == InferenceTaskListStatusFilter.ALL || selectedStatus == section

private fun dateLabelSortEpoch(label: String): Long {
    val today = Calendar.getInstance()
    return when (label) {
        "今天" -> today.timeInMillis
        "昨天" -> today.timeInMillis - 86_400_000L
        else -> {
            val daysAgo = Regex("""^(\d+)\s*天前$""").matchEntire(label)?.groupValues?.getOrNull(1)?.toIntOrNull()
            if (daysAgo != null) {
                return today.timeInMillis - daysAgo * 86_400_000L
            }
            runCatching {
                SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).parse(label)?.time ?: 0L
            }.getOrDefault(0L)
        }
    }
}

fun collectInferenceTaskDateLabels(
    historyRecords: List<InferenceTaskRecord>,
    interruptedTasks: List<InterruptedTaskDescriptor>,
    runningTasks: List<InferenceTaskState>,
    queuedTasks: List<InferenceTaskState>,
    backgroundLanes: List<BackgroundPreVecLane>,
): List<String> {
    val labels = linkedSetOf<String>()
    historyRecords.forEach { record ->
        val label = getDateLabelFromEpoch(record.completedAt)
        if (label.isNotBlank()) labels.add(label)
    }
    interruptedTasks.forEach { task ->
        task.failedAt?.let { failedAt ->
            val label = getDateLabelFromEpoch(failedAt)
            if (label.isNotBlank()) labels.add(label)
        }
    }
    val hasActiveForeground = runningTasks.isNotEmpty() || queuedTasks.isNotEmpty()
    if (hasActiveForeground || backgroundLanes.isNotEmpty()) {
        val today = getDateLabelFromEpoch(System.currentTimeMillis())
        if (today.isNotBlank()) labels.add(today)
    }
    return labels.sortedByDescending { dateLabelSortEpoch(it) }
}

fun collectInferenceTaskCapabilityOptions(
    historyRecords: List<InferenceTaskRecord>,
    interruptedTasks: List<InterruptedTaskDescriptor>,
    runningTasks: List<InferenceTaskState>,
    queuedTasks: List<InferenceTaskState>,
): List<AiCapability> {
    val capabilities = linkedSetOf<AiCapability>()
    (historyRecords.map { it.taskType } +
        interruptedTasks.map { it.taskType } +
        runningTasks.map { it.taskType } +
        queuedTasks.map { it.taskType })
        .forEach { taskType ->
            inferenceTaskTypeToCapability(taskType)?.let { capabilities.add(it) }
        }
    return capabilities.sortedWith(compareBy({ it.group }, { it.displayName }))
}

fun filterInferenceHistoryRecords(
    records: List<InferenceTaskRecord>,
    selectedDateLabels: Set<String>,
    selectedCapabilities: Set<AiCapability>,
): List<InferenceTaskRecord> = records.filter { record ->
    matchesInferenceTaskDateFilter(record.completedAt, selectedDateLabels) &&
        matchesInferenceTaskCapabilityFilter(record.taskType, selectedCapabilities)
}

fun filterInferenceForegroundTaskIds(
    taskIds: List<String>,
    tasksById: Map<String, InferenceTaskState>,
    selectedDateLabels: Set<String>,
    selectedCapabilities: Set<AiCapability>,
    activeEpochMs: Long = System.currentTimeMillis(),
): List<String> = taskIds.filter { taskId ->
    val task = tasksById[taskId] ?: return@filter false
    matchesInferenceTaskDateFilter(activeEpochMs, selectedDateLabels) &&
        matchesInferenceTaskCapabilityFilter(task.taskType, selectedCapabilities)
}

fun filterInferenceInterruptedTasks(
    tasks: List<InterruptedTaskDescriptor>,
    selectedDateLabels: Set<String>,
    selectedCapabilities: Set<AiCapability>,
): List<InterruptedTaskDescriptor> = tasks.filter { task ->
    val epoch = task.failedAt ?: 0L
    matchesInferenceTaskDateFilter(epoch, selectedDateLabels) &&
        matchesInferenceTaskCapabilityFilter(task.taskType, selectedCapabilities)
}

/**
 * 待重试卡只留给真正中断或失败待重试的任务。
 * 仍在跑/排队的、正在移除的，以及这一轮已经写成成功历史的，不得再占同一张任务卡入口。
 * 播客重新生成沿用同一个 id：早于这次中断的成功记录是上一轮的，不能拿来盖掉这次的待重试。
 */
fun visibleInterruptedTasksForList(
    interrupted: List<InterruptedTaskDescriptor>,
    activeTaskIds: Set<String>,
    historyRecords: List<InferenceTaskRecord>,
    pendingRemovalIds: Set<String> = emptySet(),
): List<InterruptedTaskDescriptor> {
    val lastSucceededAt = HashMap<String, Long>()
    historyRecords.forEach { record ->
        if (record.success != false) {
            lastSucceededAt.merge(record.taskId, record.completedAt, ::maxOf)
        }
    }
    return interrupted.filterNot { task ->
        task.taskId in activeTaskIds ||
            task.taskId in pendingRemovalIds ||
            lastSucceededAt[task.taskId]?.let { it >= (task.failedAt ?: 0L) } == true
    }
}

fun filterInferenceBackgroundLanes(
    lanes: List<BackgroundPreVecLane>,
    selectedDateLabels: Set<String>,
    selectedCapabilities: Set<AiCapability>,
    activeEpochMs: Long = System.currentTimeMillis(),
): List<BackgroundPreVecLane> {
    if (selectedCapabilities.isNotEmpty()) return emptyList()
    if (!matchesInferenceTaskDateFilter(activeEpochMs, selectedDateLabels)) return emptyList()
    return lanes
}

/** 推理任务列表按筛选派生出的五段行数据；由 [deriveInferenceTaskListFiltered] 一次算出，Screen 不再逐段 remember。 */
data class InferenceTaskListFiltered(
    val backgroundLanes: List<BackgroundPreVecLane>,
    val runningIds: List<String>,
    val queuedIds: List<String>,
    val interruptedTasks: List<InterruptedTaskDescriptor>,
    val historyRecords: List<InferenceTaskRecord>,
) {
    val hasAny: Boolean
        get() = backgroundLanes.isNotEmpty() || runningIds.isNotEmpty() || queuedIds.isNotEmpty() ||
            interruptedTasks.isNotEmpty() || historyRecords.isNotEmpty()
}

fun deriveInferenceTaskListFiltered(
    backgroundLanes: List<BackgroundPreVecLane>,
    runningIds: List<String>,
    queuedIds: List<String>,
    tasksById: Map<String, InferenceTaskState>,
    interruptedTasksSorted: List<InterruptedTaskDescriptor>,
    historyRecords: List<InferenceTaskRecord>,
    selectedDateLabels: Set<String>,
    selectedCapabilities: Set<AiCapability>,
    selectedStatusFilter: InferenceTaskListStatusFilter,
    activeEpochMs: Long,
): InferenceTaskListFiltered {
    fun show(section: InferenceTaskListStatusFilter) = shouldShowInferenceTaskStatusSection(section, selectedStatusFilter)
    val running = if (!show(InferenceTaskListStatusFilter.RUNNING)) emptyList() else filterInferenceForegroundTaskIds(
        taskIds = runningIds, tasksById = tasksById, selectedDateLabels = selectedDateLabels,
        selectedCapabilities = selectedCapabilities, activeEpochMs = activeEpochMs,
    )
    val queued = if (!show(InferenceTaskListStatusFilter.QUEUED)) emptyList() else filterInferenceForegroundTaskIds(
        taskIds = queuedIds, tasksById = tasksById, selectedDateLabels = selectedDateLabels,
        selectedCapabilities = selectedCapabilities, activeEpochMs = activeEpochMs,
    )
    return InferenceTaskListFiltered(
        backgroundLanes = if (!show(InferenceTaskListStatusFilter.BACKGROUND)) emptyList() else filterInferenceBackgroundLanes(
            lanes = backgroundLanes, selectedDateLabels = selectedDateLabels,
            selectedCapabilities = selectedCapabilities, activeEpochMs = activeEpochMs,
        ),
        runningIds = running,
        queuedIds = queued,
        interruptedTasks = if (!show(InferenceTaskListStatusFilter.PENDING_RETRY)) emptyList() else filterInferenceInterruptedTasks(
            tasks = interruptedTasksSorted, selectedDateLabels = selectedDateLabels, selectedCapabilities = selectedCapabilities,
        ),
        historyRecords = if (!show(InferenceTaskListStatusFilter.HISTORY)) emptyList() else filterInferenceHistoryRecords(
            records = historyRecords, selectedDateLabels = selectedDateLabels, selectedCapabilities = selectedCapabilities,
        ).filter { record -> record.taskId !in running && record.taskId !in queued },
    )
}
