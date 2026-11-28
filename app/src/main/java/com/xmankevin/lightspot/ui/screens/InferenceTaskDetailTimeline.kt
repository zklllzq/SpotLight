package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.ui.unified.DisplayText
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.content.Context
import com.xmankevin.lightspot.data.remote.CloudPipelineLabel
import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import com.xmankevin.lightspot.data.llm.InferenceBackendLabels
import com.xmankevin.lightspot.data.llm.summary.SummaryInferenceStages
import com.xmankevin.lightspot.util.power.readInstantDevicePowerMw
import java.util.Locale

@Composable
internal fun InferencePhaseTimeline(
    record: InferenceTaskRecord,
    modifier: Modifier = Modifier,
) {
    val durationMs = record.durationMs.coerceAtLeast(1L)
    val resolvedStages = remember(record.taskId, record.stageEvents, record.durationMs, record.prefillUs, record.decodeUs) {
        com.xmankevin.lightspot.data.llm.inference.InferenceStageEventMerge.resolveOnDeviceStagesForRecord(record).orEmpty()
    }
    val isOpenClCompile = com.xmankevin.lightspot.data.llm.engine.OpenClChunkCompileMetrics.isTask(record.taskType)
    val phases = remember(record.taskId, durationMs, resolvedStages, isOpenClCompile) {
        resolvedStages.map { event ->
            val label = if (isOpenClCompile) {
                com.xmankevin.lightspot.data.llm.engine.OpenClChunkCompileMetrics.timelineLabel(event)
            } else {
                event.label
            }
            label to event.durationMs
        }
    }
    val failedIndices = remember(record.taskId, resolvedStages, isOpenClCompile) {
        if (!isOpenClCompile) {
            emptySet()
        } else {
            resolvedStages.mapIndexedNotNull { index, event ->
                index.takeIf { com.xmankevin.lightspot.data.llm.engine.OpenClChunkCompileMetrics.isFailedStage(event) }
            }.toSet()
        }
    }
    // v14810 优化3：12 色调色板 + 按阶段名稳定分配，消除统一灰
    val colors = com.xmankevin.lightspot.ui.business.assignTimelineStageColors(phases.map { it.first })
    Column(modifier = modifier) {
        if (phases.isNotEmpty()) {
            SegmentedTimelineBar(
                stages = phases,
                colors = colors,
                failedIndices = failedIndices,
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
        val totalLabel = if (phases.isEmpty()) {
            "总耗时 ${String.format(Locale.US, "%.1f", durationMs / 1000.0)}s"
        } else {
            com.xmankevin.lightspot.data.llm.inference.InferenceThroughputDisplay.formatMeasuredThroughputFooter(record)
        }
        DisplayText(
            text = totalLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun InferenceTaskMetricsPanel(
    record: InferenceTaskRecord,
    context: Context,
    modifier: Modifier = Modifier,
) {
    val pipeline = CloudPipelineLabel.resolveForTaskListDisplay(
        record.pipelineDescription,
        record.modelPipeline,
        record.backend,
        record.taskType,
    )
    val isRunning = record.success == null
    val backendMode = remember(record.backend) {
        InferenceBackendLabels.detailBackendMode(record.backend)
    }
    val instantPowerMw = if (isRunning && backendMode == InferenceBackendLabels.DetailBackendMode.OnDevice) {
        readInstantDevicePowerMw(context)
    } else {
        null
    }
    val backendLabel = InferenceBackendLabels.displayBackendLabel(record.backend, record.modelPipeline)
    val embeddingBackendLabel = SummaryInferenceStages.resolveEmbeddingBackendMetricsRow(record.stageEvents)
    val rows = remember(record, pipeline, instantPowerMw, backendMode, backendLabel, embeddingBackendLabel) {
        when (backendMode) {
            InferenceBackendLabels.DetailBackendMode.PureCloud -> listOfNotNull(
                "后端" to backendLabel,
                "Pipeline" to pipeline,
                embeddingBackendLabel?.let { "Embedding 后端" to it },
                record.modelPipeline?.let { "模型链路" to it },
                record.apiEndpoint?.let { "API 端点" to it },
                record.httpStatus?.let { "HTTP 状态" to it.toString() },
                record.firstTokenMs?.let { "首 token 时延" to com.xmankevin.lightspot.data.llm.inference.InferenceDurationFormat.formatMsLabel(it) },
                record.streamMs?.let { "流式耗时" to com.xmankevin.lightspot.data.llm.inference.InferenceDurationFormat.formatMsLabel(it) },
                (record.traceId ?: record.taskId).let { "Trace ID" to it },
            )
            InferenceBackendLabels.DetailBackendMode.Hybrid -> {
                val ttsMs = record.stageEvents.orEmpty()
                    .filter { com.xmankevin.lightspot.data.llm.inference.InferenceStageEventMerge.isTtsSynthStage(it) }
                    .sumOf { it.durationMs.coerceAtLeast(0L) }
                listOfNotNull(
                    "后端" to backendLabel,
                    "Pipeline" to pipeline,
                    embeddingBackendLabel?.let { "Embedding 后端" to it },
                    record.modelPipeline?.let { "模型链路" to it },
                    record.firstTokenMs?.let { "云端首包" to com.xmankevin.lightspot.data.llm.inference.InferenceDurationFormat.formatMsLabel(it) },
                    record.streamMs?.let { "云端流式" to com.xmankevin.lightspot.data.llm.inference.InferenceDurationFormat.formatMsLabel(it) },
                    if (ttsMs > 0L) {
                        "TTS 合成" to com.xmankevin.lightspot.data.llm.inference.InferenceDurationFormat.formatMsLabel(ttsMs)
                    } else {
                        null
                    },
                    com.xmankevin.lightspot.data.llm.inference.InferenceStageEventMerge
                        .computeTtsThroughput(record)
                        ?.let { (label, value) -> label to value },
                    com.xmankevin.lightspot.data.llm.inference.InferenceStageEventMerge
                        .formatHybridTtsMetricsRow(record.stageEvents)
                        ?.let { (label, value) -> label to value },
                    com.xmankevin.lightspot.data.llm.inference.InferenceStageEventMerge
                        .formatPodcastEncodeMetricsRow(record.stageEvents)
                        ?.let { (label, value) -> label to value },
                    (record.traceId ?: record.taskId).let { "Trace ID" to it },
                )
            }
            InferenceBackendLabels.DetailBackendMode.OnDevice -> {
            val hw = record.hardwareBackend ?: record.modelPipeline ?: record.backend
            if (com.xmankevin.lightspot.data.llm.engine.OpenClChunkCompileMetrics.isTask(record.taskType)) {
                listOfNotNull(
                    "后端" to backendLabel,
                    "Pipeline" to pipeline,
                    record.modelPipeline?.let { "模型链路" to it },
                    hw.takeIf { it.isNotBlank() }?.let { "硬件加速" to it },
                ) + com.xmankevin.lightspot.data.llm.engine.OpenClChunkCompileMetrics.formatPanelRows(record)
            } else {
            val ttftMs = record.prefillUs?.let { (it / 1000).coerceAtLeast(1L) }
            val warmupEvent = record.stageEvents?.firstOrNull {
                it.stageId.contains("warmup", ignoreCase = true) || it.label.contains("warmup", ignoreCase = true)
            }
            val memAtComplete = if (record.success != null) {
                val rt = Runtime.getRuntime()
                val usedMb = ((rt.totalMemory() - rt.freeMemory()) / (1024 * 1024)).toInt()
                "$usedMb MB（任务完成时采样）"
            } else null
            listOfNotNull(
                "后端" to backendLabel,
                "Pipeline" to pipeline,
                embeddingBackendLabel?.let { "Embedding 后端" to it },
                record.modelPipeline?.let { "模型链路" to it },
                hw.takeIf { it.isNotBlank() }?.let { "硬件加速" to it },
                ttftMs?.let { "TTFT (首字延时)" to com.xmankevin.lightspot.data.llm.inference.InferenceDurationFormat.formatMsLabel(it) },
                if (com.xmankevin.lightspot.data.llm.inference.InferenceThroughputDisplay.isEmbeddingStyleTask(record.taskType)) {
                    com.xmankevin.lightspot.data.llm.inference.InferenceThroughputDisplay.formatItemsPerSec(
                        com.xmankevin.lightspot.data.llm.inference.InferenceThroughputDisplay.resolveEmbeddingItemCount(record)?.takeIf { it > 0 },
                        record.durationMs,
                    )?.let { ips ->
                        "编码吞吐" to "$ips 条/秒"
                    }
                } else {
                    record.tokensPerSec?.let { tps ->
                        "Decode 吞吐" to String.format(Locale.US, "%.1f t/s", tps)
                    }
                },
                if (com.xmankevin.lightspot.data.llm.inference.InferenceThroughputDisplay.isEmbeddingStyleTask(record.taskType)) {
                    com.xmankevin.lightspot.data.llm.inference.InferenceThroughputDisplay.resolveEmbeddingItemCount(record)
                        ?.let { count -> "处理条数" to "$count 条" }
                } else {
                    null
                },
                warmupEvent?.let { "Warmup" to com.xmankevin.lightspot.data.llm.inference.InferenceDurationFormat.formatMsLabel(it.durationMs) },
                memAtComplete?.let { "内存占用" to it },
                record.genSeqLen?.let { len ->
                    record.promptLen?.let { pl -> "Prompt / 生成" to "$pl → $len tokens" }
                },
                com.xmankevin.lightspot.data.llm.inference.InferenceStageEventMerge
                    .formatPodcastEncodeMetricsRow(record.stageEvents)
                    ?.let { (label, value) -> label to value },
            )
            }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(12.dp)
            )
            .background(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.1f),
                shape = RoundedCornerShape(12.dp)
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val displayRows = rows.ifEmpty {
            listOf("后端" to backendLabel, "Pipeline" to pipeline)
        }
        displayRows.forEachIndexed { index, (label, value) ->
            val failRow = label == "失败档"
            val valueColor = if (failRow) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurface
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DisplayText(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (failRow) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                DisplayText(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = valueColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(0.65f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.End
                )
            }
            if (index < displayRows.lastIndex) {
                androidx.compose.material3.HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                    thickness = 0.5.dp
                )
            }
        }
        if (instantPowerMw != null) {
            Spacer(modifier = Modifier.height(4.dp))
            DisplayText(
                text = "当前设备采样功耗约 ${String.format(Locale.US, "%.0f", instantPowerMw)} mW（非历史任务数据）",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            )
        }
    }
}

@Composable
internal fun PodcastPipelineStepCards(
    record: InferenceTaskRecord,
    resolveStages: (InferenceTaskRecord) -> List<com.xmankevin.lightspot.data.llm.inference.InferenceStageEvent>,
    modifier: Modifier = Modifier,
) {
    val durationMs = record.durationMs.coerceAtLeast(1L)
    val pipeline = CloudPipelineLabel.resolveForTaskListDisplay(
        record.pipelineDescription,
        record.modelPipeline,
        record.backend,
        record.taskType,
    )
    val trace = record.traceId ?: record.taskId
    val resolvedStages = remember(record.taskId, record.stageEvents, durationMs) {
        resolveStages(record)
    }
    val stages = remember(record.taskId, durationMs, pipeline, resolvedStages) {
        resolvedStages.map { it.label to it.durationMs }
    }
    val colors = com.xmankevin.lightspot.ui.business.assignTimelineStageColors(stages.map { it.first })
    Column(modifier = modifier) {
        DisplayText(
            text = "模型链路：$pipeline",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        SegmentedTimelineBar(
            stages = stages,
            colors = colors,
        )
        Spacer(modifier = Modifier.height(16.dp))
        DisplayText(
            text = "traceId=$trace · 后端 ${InferenceBackendLabels.displayBackendLabel(record.backend, record.modelPipeline)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val footer = com.xmankevin.lightspot.data.llm.inference.InferenceThroughputDisplay.formatMeasuredThroughputFooter(record)
        if (footer.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            DisplayText(
                text = footer,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun CloudApiStepCards(
    record: InferenceTaskRecord,
    modifier: Modifier = Modifier,
) {
    val durationMs = record.durationMs.coerceAtLeast(1L)
    val pipeline = CloudPipelineLabel.resolveForTaskListDisplay(
        record.pipelineDescription,
        record.modelPipeline,
        record.backend,
        record.taskType,
    )
    val trace = record.traceId ?: record.taskId
    val resolvedCloudStages = remember(record.taskId, record.stageEvents, durationMs) {
        com.xmankevin.lightspot.data.llm.inference.InferenceStageEventMerge.resolveCloudStagesForRecord(
            stageEvents = record.stageEvents,
            durationMs = durationMs,
        )
    }
    val stages = remember(record.taskId, durationMs, pipeline, resolvedCloudStages) {
        resolvedCloudStages.map { it.label to it.durationMs }
    }
    val colors = com.xmankevin.lightspot.ui.business.assignTimelineStageColors(stages.map { it.first })
    Column(modifier = modifier) {
        DisplayText(
            text = "模型链路：$pipeline",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        SegmentedTimelineBar(stages = stages, colors = colors)
        Spacer(modifier = Modifier.height(16.dp))
        DisplayText(
            text = "traceId=$trace",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val footer = com.xmankevin.lightspot.data.llm.inference.InferenceThroughputDisplay.formatMeasuredThroughputFooter(record)
        if (footer.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            DisplayText(
                text = footer,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
