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
    val summaryLastFailed: Boolean = false,
    val summaryUsedOnDevice: Boolean = false,
    val weeklySummary: String = "",
    val weeklySummaryLoading: Boolean = false,
    val weeklySummaryLastFailed: Boolean = false,
    val weeklySummaryGeneratedAt: Long? = null,
    val weeklySummaryDateLabel: String? = null,
    val weeklySummaryUsedOnDevice: Boolean = false,
    val favoriteSummary: String = "",
    val favoriteSummaryLoading: Boolean = false,
    val favoriteSummaryLastFailed: Boolean = false,
    val favoriteSummaryGeneratedAt: Long? = null,
    val favoriteSummaryDateLabel: String? = null,
    val favoriteSummaryUsedOnDevice: Boolean = false,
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
