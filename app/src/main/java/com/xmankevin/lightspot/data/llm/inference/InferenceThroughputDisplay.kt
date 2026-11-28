package com.xmankevin.lightspot.data.llm.inference
import com.xmankevin.lightspot.data.remote.CloudPipelineLabel
import java.util.Locale

import com.xmankevin.lightspot.data.llm.InferenceBackendLabels
import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import com.xmankevin.lightspot.data.llm.engine.OpenClChunkCompileMetrics
/**
 * 推理执行情况详情页指标：生成类展示 Token 速度；Embedding 类展示条/秒；纯云端展示首包/流式耗时（无 token 遥测）。
 *
 * **云端 token**：DeepSeek Chat 经 [CloudInferenceTelemetry] 解析 [com.xmankevin.lightspot.data.remote.ChatResponse.usage]，
 * 有数据时写入历史并展示 Token 吞吐；无 `usage` 时仍展示首包/流式耗时。豆包语音为 WebSocket TTS，无 token 计数。
 */
object InferenceThroughputDisplay {

    private val embeddingTaskTypes = setOf(
        "后台预向量化",
        "后台增强预向量化",
        "不感兴趣向量整理",
    )

    data class Metric(
        val valueText: String,
        /** 卡片副标题（单位语义在此展示，主数字不带单位）。 */
        val label: String,
        /** 兼容旧调用；主数字是否拼接单位（仅端侧生成类 t/s 为 true）。 */
        val unitSuffix: String = "",
        val appendUnitToValue: Boolean = false,
        val modelLabel: String = "",
    )

    /** 详情页顶部三列中「吞吐」+「第三列」成对指标。 */
    data class DetailMetrics(
        val throughputTitle: String,
        val throughput: Metric,
        val secondaryTitle: String,
        val secondary: Metric,
    )

    fun isEmbeddingStyleTask(taskType: String): Boolean =
        taskType in embeddingTaskTypes

    fun isCloudBackend(record: InferenceTaskRecord): Boolean =
        InferenceBackendLabels.isPureCloudBackend(record.backend)

    fun metricLabelForCard(metric: Metric): String {
        if (metric.label == "毫秒" && InferenceDurationFormat.formatMsLabelFromText(metric.valueText) != null) return ""
        return metric.label
    }

    fun metricValueForCard(metric: Metric): String {
        if (metric.valueText == "—") return "—"
        if (metric.label == "毫秒") {
            InferenceDurationFormat.formatMsLabelFromText(metric.valueText)?.let { return it }
        }
        return if (metric.appendUnitToValue && metric.unitSuffix.isNotBlank()) {
            "${metric.valueText} ${metric.unitSuffix}"
        } else {
            metric.valueText
        }
    }

    /**
     * 历史列表卡片副行：与 [resolveDetailMetrics] 主/副指标语义一致（耗时 · 吞吐 · 第三列）。
     * @param durationLabel 已格式化的耗时文案（如「5 秒」），不含「耗时」前缀。
     */
    fun formatHistoryCardMetricsLine(record: InferenceTaskRecord, durationLabel: String): String {
        val detail = resolveDetailMetrics(record)
        val parts = mutableListOf("耗时 $durationLabel")
        formatHistoryMetricPart(detail.throughput, detail.throughputTitle)?.let { parts.add(it) }
        formatHistoryMetricPart(detail.secondary, detail.secondaryTitle)?.let { parts.add(it) }
        return parts.joinToString(" · ")
    }

    private fun formatHistoryMetricPart(metric: Metric, columnTitle: String): String? {
        if (metric.valueText == "—") return null
        return when {
            metric.appendUnitToValue && metric.unitSuffix.isNotBlank() ->
                "${metric.valueText} ${metric.unitSuffix}"
            columnTitle == "首包时延" && metric.label == "毫秒" ->
                "首包 ${InferenceDurationFormat.formatMsLabelFromText(metric.valueText) ?: "${metric.valueText}ms"}"
            columnTitle == "流式耗时" && metric.label == "毫秒" ->
                "流式 ${InferenceDurationFormat.formatMsLabelFromText(metric.valueText) ?: "${metric.valueText}ms"}"
            columnTitle == "吞吐性能" && metric.label == "条/秒" ->
                "${metric.valueText} ${metric.label}"
            columnTitle == "Token 总数" ->
                formatHistoryTokenCount(metric.valueText)
            columnTitle == "处理条数" -> {
                val count = metric.valueText.toIntOrNull() ?: return null
                if (count <= 0) return null
                "共 $count 条"
            }
            columnTitle == "最慢档" -> {
                val duration = InferenceDurationFormat.formatMsLabelFromText(metric.valueText)
                    ?: metric.valueText
                val sizeLabel = metric.label.takeIf { it.isNotBlank() && it != "毫秒" }
                if (sizeLabel != null) "$sizeLabel $duration" else duration
            }
            columnTitle == "缓存体积" -> {
                val unit = metric.label.takeIf { it.isNotBlank() }
                if (unit != null) "${metric.valueText} $unit" else metric.valueText
            }
            else -> "${metric.valueText} ${metric.label}"
        }
    }

    /** 历史卡片副行：1 Token / N Tokens（英文单复数）。 */
    internal fun formatHistoryTokenCount(valueText: String): String? {
        val count = valueText.toIntOrNull() ?: return null
        if (count <= 0) return null
        return if (count == 1) "1 Token" else "$count Tokens"
    }

    fun resolveDetailMetrics(record: InferenceTaskRecord): DetailMetrics {
        val modelLabel = resolveModelLabel(record)
        if (OpenClChunkCompileMetrics.isTask(record.taskType)) {
            return resolveOpenClChunkCompileDetailMetrics(record, modelLabel)
        }
        if (record.taskType == "AI 搜索") {
            return resolveAiSearchDetailMetrics(record, modelLabel)
        }
        if (isEmbeddingStyleTask(record.taskType)) {
            val itemCount = resolveEmbeddingItemCount(record)
            val itemsPerSec = formatItemsPerSec(itemCount?.takeIf { it > 0 }, record.durationMs) ?: "—"
            val countText = itemCount?.toString() ?: "—"
            return DetailMetrics(
                throughputTitle = "吞吐性能",
                throughput = Metric(
                    valueText = itemsPerSec,
                    label = "条/秒",
                    modelLabel = modelLabel,
                ),
                secondaryTitle = "处理条数",
                secondary = Metric(
                    valueText = countText,
                    label = "本轮条数",
                    modelLabel = modelLabel,
                ),
            )
        }
        if (InferenceBackendLabels.isHybridBackend(record.backend)) {
            return resolveHybridDetailMetrics(record, modelLabel)
        }
        if (isCloudBackend(record) && !hasUsableTokenMetrics(record)) {
            return resolveCloudDetailMetrics(record, modelLabel)
        }
        return resolveGenerativeDetailMetrics(record, modelLabel)
    }

    /** @deprecated 使用 [resolveDetailMetrics]；保留供列表卡片等单指标场景。 */
    fun resolve(record: InferenceTaskRecord): Metric =
        resolveDetailMetrics(record).throughput

    /** 时间轴/日志用脚注：Embedding 为条/秒，云端为分步耗时，生成类为 t/s。 */
    fun formatMeasuredThroughputFooter(record: InferenceTaskRecord): String {
        if (OpenClChunkCompileMetrics.isTask(record.taskType)) {
            return OpenClChunkCompileMetrics.formatThroughputFooter(record)
        }
        if (isEmbeddingStyleTask(record.taskType)) {
            val itemCount = resolveEmbeddingItemCount(record) ?: 0
            val ips = formatItemsPerSec(itemCount.takeIf { it > 0 }, record.durationMs) ?: "—"
            return "实测吞吐：$ips 条/秒 · 共 $itemCount 条"
        }
        if (InferenceBackendLabels.isHybridBackend(record.backend)) {
            val tps = record.tokensPerSec?.let { String.format(Locale.US, "%.1f", it) } ?: "—"
            val tokens = record.totalTokens?.takeIf { it > 0 } ?: 0
            val first = record.firstTokenMs?.let { InferenceDurationFormat.formatMsLabel(it) } ?: "—"
            val stream = record.streamMs?.let { InferenceDurationFormat.formatMsLabel(it) } ?: "—"
            val ttsPart = InferenceStageEventMerge.computeTtsThroughput(record)
                ?.second
                ?.let { " · TTS $it" }
                .orEmpty()
            return "端云分步：$tps Token/秒 · $tokens tokens · 云端首包 $first · 流式 $stream$ttsPart"
        }
        if (isCloudBackend(record) && !hasUsableTokenMetrics(record)) {
            val first = record.firstTokenMs?.let { InferenceDurationFormat.formatMsLabel(it) } ?: "—"
            val stream = record.streamMs?.let { InferenceDurationFormat.formatMsLabel(it) } ?: "—"
            return "云端分步：首包 $first · 流式 $stream"
        }
        val tpsLabel = record.tokensPerSec?.let { String.format(Locale.US, "%.1f t/s", it) } ?: "—"
        val prefillLabel = formatPrefillTokensPerSec(record)?.let { "$it t/s" }
        val decodeLabel = formatDecodeTokensPerSec(record)?.let { "$it t/s" } ?: tpsLabel
        return if (prefillLabel != null) {
            "实测吞吐：Prefill $prefillLabel · Decode $decodeLabel · ${record.totalTokens ?: 0} tokens"
        } else {
            "实测吞吐：$tpsLabel · ${record.totalTokens ?: 0} tokens"
        }
    }

    /** Prefill 吞吐 t/s = promptLen / (prefillUs / 1e6)。无有效数据时返回 null。 */
    fun formatPrefillTokensPerSec(record: InferenceTaskRecord): String? {
        val promptLen = record.promptLen ?: return null
        val prefillUs = record.prefillUs ?: return null
        if (promptLen <= 0 || prefillUs <= 0L) return null
        val prefillSec = prefillUs / 1_000_000.0
        if (prefillSec <= 0.0) return null
        val tps = promptLen / prefillSec
        if (!tps.isFinite() || tps <= 0.0) return null
        return String.format(Locale.US, "%.1f", tps)
    }

    /** Decode 吞吐 t/s（与任务指标面板一致）。 */
    fun formatDecodeTokensPerSec(record: InferenceTaskRecord): String? {
        val tps = record.tokensPerSec ?: return null
        if (tps <= 0.0) return null
        return String.format(Locale.US, "%.1f", tps)
    }

    /** itemCount / 总耗时（秒）；无有效条数或耗时时返回 null。 */
    internal fun formatItemsPerSec(itemCount: Int?, durationMs: Long): String? {
        val count = itemCount ?: return null
        if (count <= 0 || durationMs <= 0L) return null
        val itemsPerSec = count / (durationMs / 1000.0)
        if (!itemsPerSec.isFinite() || itemsPerSec <= 0.0) return null
        return String.format(Locale.US, "%.2f", itemsPerSec)
    }

    internal fun resolveAiSearchItemCount(record: InferenceTaskRecord): Int? {
        record.searchResultLinks?.size?.takeIf { it > 0 }?.let { return it }
        return resolveEmbeddingItemCount(record)
    }

    private fun resolveAiSearchDetailMetrics(
        record: InferenceTaskRecord,
        modelLabel: String,
    ): DetailMetrics {
        if (hasUsableTokenMetrics(record)) {
            return resolveGenerativeDetailMetrics(record, modelLabel)
        }
        val itemCount = resolveAiSearchItemCount(record)
        val itemsPerSec = formatItemsPerSec(itemCount?.takeIf { it > 0 }, record.durationMs) ?: "—"
        val countText = itemCount?.toString() ?: "—"
        return DetailMetrics(
            throughputTitle = "吞吐性能",
            throughput = Metric(
                valueText = itemsPerSec,
                label = "条/秒",
                modelLabel = modelLabel,
            ),
            secondaryTitle = "处理条数",
            secondary = Metric(
                valueText = countText,
                label = "本轮条数",
                modelLabel = modelLabel,
            ),
        )
    }

    internal fun resolveEmbeddingItemCount(record: InferenceTaskRecord): Int? {
        record.itemCount?.takeIf { it > 0 }?.let { return it }
        val consolidateDetail = record.stageEvents.orEmpty()
            .firstOrNull { it.stageId == "consolidate" }
            ?.detail
            ?: return record.itemCount?.takeIf { it > 0 }
        val match = Regex("""(\d+)\s*条""").find(consolidateDetail) ?: return record.itemCount?.takeIf { it > 0 }
        return match.groupValues[1].toIntOrNull() ?: record.itemCount?.takeIf { it > 0 }
    }

    private fun resolveOpenClChunkCompileDetailMetrics(
        record: InferenceTaskRecord,
        modelLabel: String,
    ): DetailMetrics {
        val snap = OpenClChunkCompileMetrics.fromRecord(record)
        val slowestText = snap.slowestMs?.let { InferenceDurationFormat.formatMsLabel(it) } ?: "—"
        val cacheText = snap.cacheBytes?.takeIf { it > 0L }?.let {
            OpenClChunkCompileMetrics.formatCacheBytes(it)
        } ?: "—"
        return DetailMetrics(
            throughputTitle = "最慢档",
            throughput = Metric(
                valueText = slowestText,
                label = snap.slowestSize?.let { "size=$it" } ?: "",
                modelLabel = modelLabel,
            ),
            secondaryTitle = "缓存体积",
            secondary = Metric(
                valueText = cacheText,
                label = "",
                modelLabel = modelLabel,
            ),
        )
    }

    private fun resolveHybridDetailMetrics(
        record: InferenceTaskRecord,
        modelLabel: String,
    ): DetailMetrics {
        // 端云协同四宫格：列1/列3 固定为云端 DeepSeek 改写 Token 指标；TTS 吞吐见指标面板。
        return resolveGenerativeDetailMetrics(record, modelLabel)
    }

    internal fun hasUsableTokenMetrics(record: InferenceTaskRecord): Boolean {
        val tokens = record.totalTokens ?: return false
        return tokens > 0 && record.tokensPerSec != null && record.tokensPerSec > 0.0
    }

    private fun resolveCloudDetailMetrics(
        record: InferenceTaskRecord,
        modelLabel: String,
    ): DetailMetrics {
        val firstByte = record.firstTokenMs
            ?: record.stageEvents?.firstOrNull { it.stageId == "first_byte" }?.durationMs
        val streamMs = record.streamMs
            ?: record.stageEvents?.firstOrNull { it.stageId == "stream" }?.durationMs
        return DetailMetrics(
            throughputTitle = "首包时延",
            throughput = Metric(
                valueText = firstByte?.toString() ?: "—",
                label = "毫秒",
                modelLabel = modelLabel,
            ),
            secondaryTitle = "流式耗时",
            secondary = Metric(
                valueText = streamMs?.toString() ?: "—",
                label = "毫秒",
                modelLabel = modelLabel,
            ),
        )
    }

    private fun resolveGenerativeDetailMetrics(
        record: InferenceTaskRecord,
        modelLabel: String,
    ): DetailMetrics {
        val tpsText = when {
            record.tokensPerSec != null ->
                String.format(Locale.US, "%.1f", record.tokensPerSec)
            else -> "—"
        }
        val tokens = record.totalTokens ?: 0
        val tokenValue = if (tokens > 0) tokens.toString() else "—"
        val secondaryLabel = if (isCloudBackend(record)) "云端返回" else "上下文开销"
        return DetailMetrics(
            throughputTitle = "吞吐性能",
            throughput = Metric(
                valueText = tpsText,
                label = "Token/秒",
                modelLabel = modelLabel,
            ),
            secondaryTitle = "Token 总数",
            secondary = Metric(
                valueText = tokenValue,
                label = secondaryLabel,
                modelLabel = modelLabel,
            ),
        )
    }

    fun resolveModelLabel(
        record: InferenceTaskRecord,
        isCloud: Boolean = InferenceBackendLabels.isPureCloudBackend(record.backend),
    ): String {
        if (isCloud) {
            val resolved = CloudPipelineLabel.resolveForTaskListDisplay(
                pipelineDescription = record.pipelineDescription,
                modelPipeline = record.modelPipeline,
                backend = record.backend,
                taskType = record.taskType,
            )
            return resolved.ifBlank {
                CloudPipelineLabel.fallbackPipelineForTaskType(record.taskType)
            }
        }
        if (isEmbeddingStyleTask(record.taskType)) {
            return firstNonBlank(
                record.pipelineDescription?.trim(),
                record.modelPipeline?.trim()?.takeUnless { isRuntimeBackendOnly(it) },
            ) ?: "Embedding"
        }
        val displayPipeline = CloudPipelineLabel.resolveForTaskListDisplay(
            pipelineDescription = record.pipelineDescription,
            modelPipeline = record.modelPipeline,
            backend = record.backend,
            taskType = record.taskType,
        )
        val parts = buildList {
            record.pipelineDescription?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
            record.modelPipeline?.trim()?.takeIf { it.isNotEmpty() && !isRuntimeBackendOnly(it) }?.let { add(it) }
            record.hardwareBackend?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
        }.distinct()
        if (parts.isNotEmpty()) {
            inferBillionParamLabel(parts.joinToString(" "))?.let { return it }
            return parts.first().replace("Main Lite", "Main")
        }
        inferBillionParamLabel(displayPipeline)?.let { return it.replace("Main Lite", "Main") }
        return displayPipeline.ifBlank { record.hardwareBackend ?: "端侧模型" }.replace("Main Lite", "Main")
    }

    internal fun isRuntimeBackendOnly(label: String): Boolean {
        val lower = label.lowercase(Locale.US)
        return lower in runtimeBackendLabels
    }

    internal fun inferBillionParamLabel(text: String): String? {
        val match = Regex("""(\d+(?:\.\d+)?)\s*B\b""", RegexOption.IGNORE_CASE).find(text) ?: return null
        return "${match.groupValues[1]}B"
    }

    private val runtimeBackendLabels = setOf(
        "vulkan",
        "vulkan+cpu",
        "cpu",
        "端侧",
    )

    private fun firstNonBlank(vararg values: String?): String? =
        values.firstOrNull { !it.isNullOrBlank() }
}
