package com.xmankevin.lightspot.data.llm.inference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.ceil

data class AiTaskStageLatencySummary(
    val taskType: String,
    val stage: String,
    val sampleCount: Int,
    val p50Ms: Long,
    val p95Ms: Long,
    val maxMs: Long,
)

object AiTaskLatencyAggregateStore {
    private const val MAX_SAMPLES_PER_BUCKET = 200
    private val samplesByBucket = linkedMapOf<String, ArrayDeque<Long>>()
    private val _summaries = MutableStateFlow<List<AiTaskStageLatencySummary>>(emptyList())
    val summaries: StateFlow<List<AiTaskStageLatencySummary>> = _summaries.asStateFlow()

    fun record(taskLabel: String, stage: String, wallMs: Long) {
        val taskType = normalizeTaskType(taskLabel)
        val bucketKey = "$taskType::$stage"
        val bucket = samplesByBucket.getOrPut(bucketKey) { ArrayDeque() }
        bucket.addLast(wallMs.coerceAtLeast(0L))
        while (bucket.size > MAX_SAMPLES_PER_BUCKET) {
            bucket.removeFirst()
        }
        _summaries.value = buildSummaries()
    }

    fun clear() {
        samplesByBucket.clear()
        _summaries.value = emptyList()
    }

    private fun buildSummaries(): List<AiTaskStageLatencySummary> {
        return samplesByBucket.entries.mapNotNull { (key, bucket) ->
            if (bucket.isEmpty()) return@mapNotNull null
            val parts = key.split("::", limit = 2)
            val taskType = parts.getOrElse(0) { "其他" }
            val stage = parts.getOrElse(1) { "unknown" }
            val sorted = bucket.sorted()
            AiTaskStageLatencySummary(
                taskType = taskType,
                stage = stage,
                sampleCount = sorted.size,
                p50Ms = percentile(sorted, 0.50),
                p95Ms = percentile(sorted, 0.95),
                maxMs = sorted.last(),
            )
        }.sortedWith(
            compareBy<AiTaskStageLatencySummary> { taskTypeOrder(it.taskType) }
                .thenBy { stageOrder(it.stage) }
        )
    }

    private fun percentile(sorted: List<Long>, q: Double): Long {
        if (sorted.isEmpty()) return 0L
        val idx = ceil(q * sorted.size).toInt().coerceIn(1, sorted.size) - 1
        return sorted[idx]
    }

    private fun normalizeTaskType(taskLabel: String): String = when {
        taskLabel.contains("translate", ignoreCase = true) -> "翻译"
        taskLabel.contains("summary", ignoreCase = true) -> "摘要"
        taskLabel.contains("triage", ignoreCase = true) -> "分流"
        else -> "其他"
    }

    private fun taskTypeOrder(taskType: String): Int = when (taskType) {
        "分流" -> 0
        "翻译" -> 1
        "摘要" -> 2
        else -> 3
    }

    private fun stageOrder(stage: String): Int = when (stage) {
        "prompt_build" -> 0
        "generate" -> 1
        "generate_retry" -> 2
        "parse" -> 3
        else -> 4
    }
}
