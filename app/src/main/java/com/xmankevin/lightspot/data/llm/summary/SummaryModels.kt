package com.xmankevin.lightspot.data.llm.summary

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
)

/** 三种多篇摘要：推理任务类型名与各自的等待位。 */
enum class MultiSummaryKind(val taskType: String) { DAILY("每日简报"), WEEKLY("7 天档案"), FAVORITE("收藏摘要") }

fun SummaryState.withWaiting(kind: MultiSummaryKind, waiting: Boolean): SummaryState = when (kind) {
    MultiSummaryKind.DAILY -> copy(summaryWaiting = waiting)
    MultiSummaryKind.WEEKLY -> copy(weeklySummaryWaiting = waiting)
    MultiSummaryKind.FAVORITE -> copy(favoriteSummaryWaiting = waiting)
}

/** 等待位只在生成中有意义：不在生成就一并清掉，各失败 / 取消 / 空结果分支无需逐个复位。 */
fun SummaryState.clearWaitingWhenIdle(): SummaryState = copy(
    summaryWaiting = summaryWaiting && summaryLoading,
    weeklySummaryWaiting = weeklySummaryWaiting && weeklySummaryLoading,
    favoriteSummaryWaiting = favoriteSummaryWaiting && favoriteSummaryLoading,
)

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
