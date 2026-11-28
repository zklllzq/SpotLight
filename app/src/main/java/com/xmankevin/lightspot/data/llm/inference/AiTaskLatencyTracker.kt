package com.xmankevin.lightspot.data.llm.inference
import android.util.Log
import android.os.SystemClock

/**
 * 任务类型 × 阶段耗时（Kotlin 侧）跟踪：与 logcat `PerfK:` 行对齐，便于按任务汇总 P50/P95。
 * 日志关键字：`PerfK:`、`rewriteContentForPodcast`、`generateDailySummary`、`generateWeeklySummary`、`generateChunkedSummary`。
 */
object AiTaskLatencyTracker {
    private const val TAG = "AiTaskLatencyTracker"
    const val LABEL_PODCAST_REWRITE = "rewriteContentForPodcast"
    const val LABEL_DAILY_SUMMARY = "generateDailySummary"
    const val LABEL_WEEKLY_SUMMARY = "generateWeeklySummary"
    const val LABEL_FAVORITE_SUMMARY = "generateFavoriteSummary"
    const val LABEL_ARTICLE_SUMMARY = "generateArticleSummary"
    const val LABEL_CHUNKED_SUMMARY = "generateChunkedSummary"

    @Volatile
    var lastTaskLabel: String? = null

    fun recordTaskStart(label: String) {
        lastTaskLabel = label
    }

    fun <T> measureStage(taskLabel: String, stage: String, block: () -> T): T {
        val t0 = SystemClock.elapsedRealtime()
        return try {
            block()
        } finally {
            val dt = SystemClock.elapsedRealtime() - t0
            AiTaskLatencyAggregateStore.record(taskLabel, stage, dt)
            Log.i(TAG, "PerfK: $taskLabel stage=$stage wall_ms=$dt")
        }
    }

    suspend fun <T> measureStageSuspend(taskLabel: String, stage: String, block: suspend () -> T): T {
        val t0 = SystemClock.elapsedRealtime()
        return try {
            block()
        } finally {
            val dt = SystemClock.elapsedRealtime() - t0
            AiTaskLatencyAggregateStore.record(taskLabel, stage, dt)
            Log.i(TAG, "PerfK: $taskLabel stage=$stage wall_ms=$dt")
        }
    }
}
