package com.xmankevin.lightspot.data.insight.anomaly
import com.xmankevin.lightspot.data.model.FeedItem
import kotlin.math.max
import kotlin.math.sqrt

/**
 * 本批资讯的统计突变检测：注入进 AI 分流 prompt 的「近 7 日统计摘要」并给出 `hasAnyMutation`，
 * 用于路由层在 `false` 时强制把模型返回的 `anomalyAlerts` 置空（防幻觉）。
 *
 * 基线选择：当前端侧并未保存完整 7 日滚动明细（仅 `InboxTriageDataStore` 的 done 与快照），
 * 故基线以**本批内部**的标题 n-gram 频次为近似（行业做法中的「当前窗口自比较」），
 * 反转辟谣则用 10 词表命中。阈值沿用方案 B：
 * - 话题骤增：标题 n-gram z-score（σ<1 时走泊松近似 σ=sqrt(μ+1)） >= 3.0；
 * - 结论反转 / 辟谣：命中任一关键词即算突变。来源频次只写入摘要，不单独成组。
 *
 * 后续接入 7 日持久化快照后，替换 `batchBaseline` 为历史均值即可，`hasAnyMutation` 逻辑不变。
 */
class AnomalyStatsEngine {

    /**
     * @param batch 本次分流的候选资讯（通常为首页 24h 内未读且未分流的条目）
     */
    fun computeSummary(batch: List<FeedItem>): AnomalyStatsSummary = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("AnomalyStatsEngine.computeSummary") {
        if (batch.size < 3) {
            return AnomalyStatsSummary(
                topSources = emptyList(),
                surgingTopics = emptyList(),
                reversalHits = 0,
                hasAnyMutation = false,
            )
        }
        val total = batch.size
        val bySource = batch.groupingBy { it.source.trim().ifBlank { "未知来源" } }.eachCount()
        val topSources = bySource.entries
            .sortedByDescending { it.value }
            .take(5)
            .map { SourceFrequency(name = it.key, count = it.value, ratio = it.value.toFloat() / total) }

        val ngramCounts = countTitleTokens(batch)
        val surgingTopics = detectSurgingTopics(ngramCounts, total)
        val reversalHits = batch.count { item -> REVERSAL_KEYWORDS.any { kw -> item.title.contains(kw) } }

        val hasAnyMutation = surgingTopics.isNotEmpty() || reversalHits > 0

        return AnomalyStatsSummary(
            topSources = topSources,
            surgingTopics = surgingTopics,
            reversalHits = reversalHits,
            hasAnyMutation = hasAnyMutation,
        )
    }

    /**
     * 将 [AnomalyStatsSummary] 渲染为 prompt 可直接拼接的文本块。无突变时输出「本批无统计突变」。
     */
    fun renderPromptBlock(summary: AnomalyStatsSummary): String {
        val sb = StringBuilder()
        sb.appendLine("[近 7 日统计摘要]")
        if (summary.topSources.isEmpty()) {
            sb.appendLine("- 来源频次 Top5: （样本不足）")
        } else {
            val list = summary.topSources.joinToString("、") { "${it.name}(${it.count})" }
            sb.appendLine("- 来源频次 Top5: $list")
        }
        if (summary.surgingTopics.isEmpty()) {
            sb.appendLine("- 话题突变: 无")
        } else {
            summary.surgingTopics.forEach { topic ->
                sb.appendLine(
                    "- 话题突变: \"${topic.token}\" 本批 ${topic.count} 条 (基线 ${"%.1f".format(topic.baselineMean)}/批, z≈${"%.1f".format(topic.zScore)})"
                )
            }
        }
        sb.appendLine("- 反转辟谣命中: ${summary.reversalHits} 条")
        if (!summary.hasAnyMutation) {
            sb.appendLine("本批无统计突变")
        }
        return sb.toString().trimEnd()
    }

    private fun countTitleTokens(items: List<FeedItem>): Map<String, Int> {
        val counts = HashMap<String, Int>()
        for (item in items) {
            val seen = HashSet<String>()
            for (token in SurgeTopicTokenPolicy.tokensInTitle(item.title)) {
                if (seen.add(token)) counts[token] = (counts[token] ?: 0) + 1
            }
        }
        return counts
    }

    private fun detectSurgingTopics(counts: Map<String, Int>, totalItems: Int): List<SurgingTopic> {
        if (counts.isEmpty()) return emptyList()
        val values = counts.values.map { it.toDouble() }
        val mean = values.average()
        val variance = values.sumOf { (it - mean) * (it - mean) } / values.size
        val sigma = sqrt(variance)
        val effectiveSigma = if (sigma < 1.0) sqrt(mean + 1.0) else sigma
        val minCount = max(3, (totalItems * TOPIC_SURGE_MIN_RATIO).toInt().coerceAtLeast(3))

        val candidates = counts.entries
            .asSequence()
            .filter { it.value >= minCount }
            .map {
                val z = if (effectiveSigma <= 0.0) 0.0 else (it.value - mean) / effectiveSigma
                SurgingTopic(
                    token = it.key,
                    count = it.value,
                    baselineMean = mean,
                    zScore = z,
                )
            }
            .filter { it.zScore >= TOPIC_SURGE_MIN_Z }
            .sortedByDescending { it.zScore }
            .toList()

        val picked = mutableListOf<SurgingTopic>()
        for (cand in candidates) {
            if (picked.size >= 3) break
            val overlapping = picked.any { existing ->
                existing.token.contains(cand.token) || cand.token.contains(existing.token)
            }
            if (!overlapping) picked.add(cand)
        }
        return picked
    }

    companion object {
        private const val TOPIC_SURGE_MIN_Z = 3.0
        private const val TOPIC_SURGE_MIN_RATIO = 0.15

        /** 反转 / 辟谣关键词（10 词）：命中任一即视为潜在 REVERSAL/DEBUNK 突变。 */
        val REVERSAL_KEYWORDS = listOf(
            "辟谣",
            "反转",
            "澄清",
            "更正",
            "撤回",
            "否认",
            "实为",
            "并非",
            "假消息",
            "误读",
        )

        fun findReversalEvidenceIndices(compact: List<FeedItem>): List<Int> =
            compact.mapIndexedNotNull { idx, item ->
                if (REVERSAL_KEYWORDS.any { kw -> item.title.contains(kw) }) idx else null
            }.take(5)

        fun findSurgeEvidenceIndices(compact: List<FeedItem>, token: String): List<Int> =
            compact.mapIndexedNotNull { idx, item ->
                if (item.title.contains(token)) idx else null
            }.take(5)
    }
}

data class AnomalyStatsSummary(
    val topSources: List<SourceFrequency>,
    val surgingTopics: List<SurgingTopic>,
    val reversalHits: Int,
    val hasAnyMutation: Boolean,
)

data class SourceFrequency(
    val name: String,
    val count: Int,
    val ratio: Float,
)

data class SurgingTopic(
    val token: String,
    val count: Int,
    val baselineMean: Double,
    val zScore: Double,
)
