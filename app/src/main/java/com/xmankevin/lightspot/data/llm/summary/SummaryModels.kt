package com.xmankevin.lightspot.data.llm.summary

import com.xmankevin.lightspot.data.llm.InferenceTaskQueueState
import com.xmankevin.lightspot.data.prefs.SummaryCache
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.util.display.DisplayCopyGateway

data class SummaryState(
    val dailySummary: String = "",
    val summaryForDate: String? = null,
    val summaryGeneratedAt: Long? = null,
    val lastDailySummaryTopic: String? = null,
    val lastWeeklySummaryTopic: String? = null,
    val summaryLoading: Boolean = false,
    /** 已入队但尚未拿到生成租约：UI 显示「等待前序任务」+ 沙漏，而非「生成中」环。 */
    val summaryWaiting: Boolean = false,
    val summaryLastFailed: Boolean = false,
    val summaryUsedOnDevice: Boolean = false,
    val weeklySummary: String = "",
    val weeklySummaryLoading: Boolean = false,
    val weeklySummaryWaiting: Boolean = false,
    val weeklySummaryLastFailed: Boolean = false,
    val weeklySummaryGeneratedAt: Long? = null,
    val weeklySummaryDateLabel: String? = null,
    val weeklySummaryUsedOnDevice: Boolean = false,
    val favoriteSummary: String = "",
    val favoriteSummaryLoading: Boolean = false,
    val favoriteSummaryWaiting: Boolean = false,
    val favoriteSummaryLastFailed: Boolean = false,
    val favoriteSummaryGeneratedAt: Long? = null,
    val favoriteSummaryDateLabel: String? = null,
    val favoriteSummaryUsedOnDevice: Boolean = false,
    /** 只跟踪本次发起的任务；同名的上一轮不能驱动新卡片。 */
    internal val taskIds: Map<MultiSummaryKind, String> = emptyMap(),
    /** 已交给生成流水线的任务：推理出队后仍需校验、补尾和格式化，不能据此结束卡片。 */
    internal val pendingResultIds: Set<String> = emptySet(),
    /** 主任务出队后补结尾时另起的推理任务；它排队时卡片同样显示等待。 */
    internal val followUpIds: Map<MultiSummaryKind, String> = emptyMap(),
)

/** 三种多篇摘要：推理任务类型名与各自的等待位。 */
enum class MultiSummaryKind(val taskType: String) { DAILY("每日简报"), WEEKLY("7 天档案"), FAVORITE("收藏摘要") }

internal fun SummaryState.bindTask(kind: MultiSummaryKind, taskId: String): SummaryState {
    val ids = taskIds + (kind to taskId)
    val followUps = followUpIds - kind
    return when (kind) {
        MultiSummaryKind.DAILY -> copy(taskIds = ids, followUpIds = followUps, summaryLoading = true, summaryWaiting = false, summaryLastFailed = false)
        MultiSummaryKind.WEEKLY -> copy(taskIds = ids, followUpIds = followUps, weeklySummaryLoading = true, weeklySummaryWaiting = false, weeklySummaryLastFailed = false)
        MultiSummaryKind.FAVORITE -> copy(taskIds = ids, followUpIds = followUps, favoriteSummaryLoading = true, favoriteSummaryWaiting = false, favoriteSummaryLastFailed = false)
    }.clearWaitingWhenIdle()
}

internal fun SummaryState.awaitResult(kind: MultiSummaryKind, id: String): SummaryState =
    if (taskIds[kind] == id) copy(pendingResultIds = pendingResultIds + id) else this

internal fun SummaryState.trackFollowUp(kind: MultiSummaryKind, id: String, followUpId: String): SummaryState =
    if (taskIds[kind] == id) copy(followUpIds = followUpIds + (kind to followUpId)) else this

/** 仅本轮的终态能关闭卡片；成功时正文、生成时间和加载位须在同一次状态提交中更新。 */
internal fun SummaryState.finishTask(
    kind: MultiSummaryKind,
    id: String,
    failed: Boolean = false,
    result: SummaryCache? = null,
    topic: String? = null,
): SummaryState {
    if (taskIds[kind] != id) return this
    val body = result?.let { DisplayCopyGateway.formatForDisplay(it.text, DisplayTextKind.Body) }
    return when (kind) {
        MultiSummaryKind.DAILY -> copy(
            summaryLoading = false, summaryLastFailed = failed,
            dailySummary = body ?: dailySummary,
            summaryGeneratedAt = result?.generatedAt ?: summaryGeneratedAt,
            summaryForDate = result?.dateLabel ?: summaryForDate,
            summaryUsedOnDevice = result?.usedOnDevice ?: summaryUsedOnDevice,
            lastDailySummaryTopic = if (result == null) lastDailySummaryTopic else topic,
        )
        MultiSummaryKind.WEEKLY -> copy(
            weeklySummaryLoading = false, weeklySummaryLastFailed = failed,
            weeklySummary = body ?: weeklySummary,
            weeklySummaryGeneratedAt = result?.generatedAt ?: weeklySummaryGeneratedAt,
            weeklySummaryDateLabel = result?.dateLabel ?: weeklySummaryDateLabel,
            weeklySummaryUsedOnDevice = result?.usedOnDevice ?: weeklySummaryUsedOnDevice,
            lastWeeklySummaryTopic = if (result == null) lastWeeklySummaryTopic else topic,
        )
        MultiSummaryKind.FAVORITE -> copy(
            favoriteSummaryLoading = false, favoriteSummaryLastFailed = failed,
            favoriteSummary = body ?: favoriteSummary,
            favoriteSummaryGeneratedAt = result?.generatedAt ?: favoriteSummaryGeneratedAt,
            favoriteSummaryDateLabel = result?.dateLabel ?: favoriteSummaryDateLabel,
            favoriteSummaryUsedOnDevice = result?.usedOnDevice ?: favoriteSummaryUsedOnDevice,
        )
    }.clearWaitingWhenIdle()
}

/** 等待态只认前台租约门禁的只读结果 [leaseBlocked]，不另写一套排队规则。 */
internal fun SummaryState.syncQueue(
    queue: InferenceTaskQueueState,
    leaseBlocked: (taskId: String) -> Boolean,
): SummaryState {
    if (!summaryLoading && !weeklySummaryLoading && !favoriteSummaryLoading) return this
    fun active(kind: MultiSummaryKind): Boolean {
        val id = taskIds[kind] ?: return false
        return id in pendingResultIds || queue.runningTasks.any { it.taskId == id } || queue.queuedTasks.any { it.taskId == id }
    }
    fun waiting(kind: MultiSummaryKind): Boolean =
        taskIds[kind]?.let(leaseBlocked) == true || followUpIds[kind]?.let(leaseBlocked) == true
    return copy(
        summaryLoading = active(MultiSummaryKind.DAILY),
        summaryWaiting = waiting(MultiSummaryKind.DAILY),
        weeklySummaryLoading = active(MultiSummaryKind.WEEKLY),
        weeklySummaryWaiting = waiting(MultiSummaryKind.WEEKLY),
        favoriteSummaryLoading = active(MultiSummaryKind.FAVORITE),
        favoriteSummaryWaiting = waiting(MultiSummaryKind.FAVORITE),
    ).clearWaitingWhenIdle()
}

/** 等待位只在生成中有意义：不在生成就一并清掉，各失败 / 取消 / 空结果分支无需逐个复位。 */
fun SummaryState.clearWaitingWhenIdle(): SummaryState {
    val active = taskIds.filterKeys {
        when (it) {
            MultiSummaryKind.DAILY -> summaryLoading
            MultiSummaryKind.WEEKLY -> weeklySummaryLoading
            MultiSummaryKind.FAVORITE -> favoriteSummaryLoading
        }
    }
    return copy(
        taskIds = active,
        pendingResultIds = pendingResultIds.intersect(active.values),
        followUpIds = followUpIds.filterKeys(active::containsKey),
        summaryWaiting = summaryWaiting && summaryLoading,
        weeklySummaryWaiting = weeklySummaryWaiting && weeklySummaryLoading,
        favoriteSummaryWaiting = favoriteSummaryWaiting && favoriteSummaryLoading,
    )
}

fun summaryStateFromCaches(
    daily: SummaryCache?,
    weekly: SummaryCache?,
    favorite: SummaryCache?,
): SummaryState {
    fun body(raw: String): String =
        DisplayCopyGateway.formatForDisplay(raw, DisplayTextKind.Body)
    return SummaryState(
        dailySummary = daily?.text?.takeIf { it.isNotBlank() }?.let(::body).orEmpty(),
        summaryForDate = daily?.dateLabel,
        summaryGeneratedAt = daily?.generatedAt?.takeIf { it > 0L },
        summaryUsedOnDevice = daily?.usedOnDevice == true,
        weeklySummary = weekly?.text?.takeIf { it.isNotBlank() }?.let(::body).orEmpty(),
        weeklySummaryGeneratedAt = weekly?.generatedAt?.takeIf { it > 0L },
        weeklySummaryDateLabel = weekly?.dateLabel?.takeIf { it.isNotBlank() },
        weeklySummaryUsedOnDevice = weekly?.usedOnDevice == true,
        favoriteSummary = favorite?.text?.takeIf { it.isNotBlank() }?.let(::body).orEmpty(),
        favoriteSummaryGeneratedAt = favorite?.generatedAt?.takeIf { it > 0L },
        favoriteSummaryDateLabel = favorite?.dateLabel?.takeIf { it.isNotBlank() },
        favoriteSummaryUsedOnDevice = favorite?.usedOnDevice == true,
    )
}
