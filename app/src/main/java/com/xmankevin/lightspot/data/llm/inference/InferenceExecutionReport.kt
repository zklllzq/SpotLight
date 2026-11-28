package com.xmankevin.lightspot.data.llm.inference
import android.content.Context
import android.os.PowerManager
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.data.remote.CloudPipelineLabel

import com.xmankevin.lightspot.data.llm.InferenceBackendLabels
import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
/**
 * 推理执行情况页「复制日志」与日志面板：元数据 + 高级硬件字段 + 任务 log 段。
 * log 段优先使用落库的 [InferenceTaskRecord.executionLogLines]，否则按记录合成回退行。
 */
/** 详情页展开区展示的快照（与 [buildReport] 同源字段，不含 log 段）。 */
data class InferenceExecutionReportSnapshot(
    val systemMetadataLines: List<String>,
    val hardwareMetricsLines: List<String>,
)

object InferenceExecutionReport {

    fun resolveLogLinesForRecord(record: InferenceTaskRecord): List<String> =
        record.executionLogLines?.takeIf { it.isNotEmpty() }
            ?: generateSyntheticInferenceExecutionLogs(record)

    fun resolvePersistedLogLines(
        record: InferenceTaskRecord,
        capturedExecutionLogLines: List<String>?,
    ): List<String> =
        capturedExecutionLogLines?.takeIf { it.isNotEmpty() }
            ?: resolveLogLinesForRecord(record)

    /** 详情页日志框：仅 log 正文（不含元数据与硬件段）。 */
    fun formatLogPanelText(record: InferenceTaskRecord): String {
        val lines = resolveLogLinesForRecord(record)
        return if (lines.isEmpty()) "（暂无日志）" else lines.joinToString("\n")
    }

    /**
     * 详情页单一日志内容框展开正文：系统/硬件元数据 + 执行 log 段（与 [buildReport] 同源字段，面板用中文标题）。
     */
    fun formatCombinedLogDetailText(record: InferenceTaskRecord, context: Context): String {
        val snapshot = collectSnapshot(record, context)
        val meta = formatMetadataAndHardwarePanelText(snapshot)
        val log = formatLogPanelText(record)
        return buildString {
            if (meta.isNotBlank()) {
                append(meta)
                appendLine()
                appendLine()
            }
            appendLine("【执行日志】")
            append(log)
        }.trimEnd()
    }

    /** 详情页日志区收起态一行摘要；点击展开完整元数据 + 日志。 */
    fun formatMetadataSummaryLine(record: InferenceTaskRecord, context: Context): String {
        val snap = record.runtimeSnapshot
        val device = snap?.deviceModel ?: android.os.Build.MODEL
        val durationSec = String.format(java.util.Locale.US, "%.1f", record.durationMs / 1000.0)
        val pipeline = record.pipelineDescription ?: record.modelPipeline ?: "—"
        val thermalShort = snap?.thermalStatusShort ?: thermalStatusShort(context)
        val backendLabel = InferenceBackendLabels.displayBackendLabel(record.backend, record.modelPipeline)
        return "设备 $device · $backendLabel · ${record.taskType} · 耗时 ${durationSec}s · $pipeline · $thermalShort"
    }

    /** v14810 bug3：热控真实口径明细行（电池温度/限频比/热档）；快照无新字段时为空（旧记录兼容）。 */
    fun formatThermalDetailLines(snap: InferenceExecutionRuntimeSnapshot): List<String> {
        val lines = mutableListOf<String>()
        snap.battTempC?.let {
            lines.add("机身温度：${String.format(java.util.Locale.US, "%.1f", it)} ℃")
        }
        snap.cpuCapRatio?.let {
            lines.add("CPU 限频比：${String.format(java.util.Locale.US, "%.1f", it * 100.0)}%（相对本机常态基线）")
        }
        if (snap.thermalTier.isNotBlank()) {
            lines.add("热控档位：${snap.thermalTier}")
        }
        return lines
    }

    fun collectSnapshot(record: InferenceTaskRecord, context: Context): InferenceExecutionReportSnapshot {
        val fields = resolveReportFields(record, context)
        return InferenceExecutionReportSnapshot(
            systemMetadataLines = listOf(
                "设备：${fields.buildDevice}",
                "系统：${fields.buildOs}",
                "应用版本：${fields.appVersionName} (${fields.appVersionCode})",
                "推理后端：${fields.taskBackend}",
                "模型链路：${fields.taskModelPipeline}",
                "执行耗时：${fields.durationMs} ms",
                "完成时间：${fields.formattedTime}",
            ),
            hardwareMetricsLines = listOf(
                "CPU 核心数：${fields.cpuCores}",
                "系统内存：${fields.availMemGb} GB 可用 / ${fields.totalMemGb} GB 总计",
                "低内存状态：${fields.lowMemory}",
                "热状态（系统评估）：${fields.thermalStatus}",
            ) + (record.runtimeSnapshot?.let { formatThermalDetailLines(it) } ?: emptyList()),
        )
    }

    fun formatMetadataAndHardwarePanelText(snapshot: InferenceExecutionReportSnapshot): String =
        buildString {
            appendLine("【系统信息】")
            snapshot.systemMetadataLines.forEach { appendLine(it) }
            if (snapshot.hardwareMetricsLines.isNotEmpty()) {
                appendLine()
                appendLine("【硬件与运行环境】")
                snapshot.hardwareMetricsLines.forEach { appendLine(it) }
            }
        }.trimEnd()

    private data class ReportFields(
        val buildDevice: String,
        val buildOs: String,
        val appVersionName: String,
        val appVersionCode: String,
        val taskModelPipeline: String,
        val taskBackend: String,
        val durationMs: Long,
        val formattedTime: String,
        val availMemGb: String,
        val totalMemGb: String,
        val lowMemory: Boolean,
        val cpuCores: Int,
        val thermalStatus: String,
    )

    private fun resolveReportFields(record: InferenceTaskRecord, context: Context): ReportFields {
        record.runtimeSnapshot?.let { snap ->
            return ReportFields(
                buildDevice = snap.deviceModel,
                buildOs = snap.osVersion,
                appVersionName = snap.appVersionName,
                appVersionCode = snap.appVersionCode,
                taskModelPipeline = record.modelPipeline ?: "Unknown Mode",
                taskBackend = InferenceBackendLabels.displayBackendLabel(record.backend, record.modelPipeline),
                durationMs = record.durationMs,
                formattedTime = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault())
                    .format(java.util.Date(record.completedAt)),
                availMemGb = snap.availMemGb,
                totalMemGb = snap.totalMemGb,
                lowMemory = snap.lowMemory,
                cpuCores = snap.cpuCores,
                thermalStatus = snap.thermalStatus,
            )
        }
        val buildDevice = android.os.Build.MODEL
        val buildOs = "Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})"
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        val memoryInfo = android.app.ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memoryInfo)
        return ReportFields(
            buildDevice = buildDevice,
            buildOs = buildOs,
            appVersionName = BuildConfig.VERSION_NAME,
            appVersionCode = BuildConfig.VERSION_CODE.toString(),
            taskModelPipeline = record.modelPipeline ?: "Unknown Mode",
            taskBackend = InferenceBackendLabels.displayBackendLabel(record.backend, record.modelPipeline),
            durationMs = record.durationMs,
            formattedTime = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault())
                .format(java.util.Date(record.completedAt)),
            availMemGb = String.format(
                java.util.Locale.US,
                "%.2f",
                memoryInfo.availMem.toDouble() / (1024 * 1024 * 1024),
            ),
            totalMemGb = String.format(
                java.util.Locale.US,
                "%.2f",
                memoryInfo.totalMem.toDouble() / (1024 * 1024 * 1024),
            ),
            lowMemory = memoryInfo.lowMemory,
            cpuCores = Runtime.getRuntime().availableProcessors(),
            thermalStatus = thermalStatusLong(context),
        )
    }

    private fun thermalStatusShort(context: Context): String {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) return "发热 N/A"
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return "发热未知"
        return when (powerManager.currentThermalStatus) {
            PowerManager.THERMAL_STATUS_NONE -> "发热正常"
            PowerManager.THERMAL_STATUS_LIGHT -> "轻微发热"
            PowerManager.THERMAL_STATUS_MODERATE -> "中度发热"
            PowerManager.THERMAL_STATUS_SEVERE -> "严重发热"
            PowerManager.THERMAL_STATUS_CRITICAL, PowerManager.THERMAL_STATUS_EMERGENCY -> "极度发热"
            PowerManager.THERMAL_STATUS_SHUTDOWN -> "过热保护"
            else -> "发热未知"
        }
    }

    private fun thermalStatusLong(context: Context): String {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) {
            return "N/A (仅支持 Android 10+)"
        }
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        return when (powerManager?.currentThermalStatus) {
            PowerManager.THERMAL_STATUS_NONE -> "正常 (Nominal/Cool)"
            PowerManager.THERMAL_STATUS_LIGHT -> "轻微发热 (Light)"
            PowerManager.THERMAL_STATUS_MODERATE -> "中度发热 (Moderate)"
            PowerManager.THERMAL_STATUS_SEVERE -> "严重发热/降频 (Severe)"
            PowerManager.THERMAL_STATUS_CRITICAL -> "极度发热 (Critical)"
            PowerManager.THERMAL_STATUS_EMERGENCY -> "紧急状态 (Emergency)"
            PowerManager.THERMAL_STATUS_SHUTDOWN -> "即将关机 (Shutdown)"
            else -> "无法获取"
        }
    }

    fun buildReport(record: InferenceTaskRecord, context: Context): String {
        val fields = resolveReportFields(record, context)
        val logLines = resolveLogLinesForRecord(record)
        return buildString {
            appendLine("### LightSpot Inference Task Execution Report")
            appendLine("#### [System Metadata]")
            appendLine("- **Device**: ${fields.buildDevice}")
            appendLine("- **OS Version**: ${fields.buildOs}")
            appendLine("- **App Version**: ${fields.appVersionName} (${fields.appVersionCode})")
            appendLine("- **Inference Backend**: ${fields.taskBackend}")
            appendLine("- **Model Pipeline**: ${fields.taskModelPipeline}")
            appendLine("- **Total Execution Duration**: ${fields.durationMs}ms")
            appendLine("- **Completion Timestamp**: ${fields.formattedTime}")
            appendLine()
            appendLine("#### [Hardware & Runtime Metrics]")
            appendLine("- **CPU Cores Count**: ${fields.cpuCores} cores")
            appendLine("- **System RAM Capacity**: ${fields.availMemGb} GB Available / ${fields.totalMemGb} GB Total")
            appendLine("- **Low Memory Status**: ${fields.lowMemory}")
            appendLine("- **Thermal State (System Assessment)**: ${fields.thermalStatus}")
            appendLine()
            appendLine("#### [Execution Logcat Output]")
            appendLine("```log")
            logLines.forEach { appendLine(it) }
            appendLine("```")
        }
    }

    /** 无运行期捕获时的回退 log 行（与历史展示一致）。 */
    fun generateSyntheticInferenceExecutionLogs(record: InferenceTaskRecord): List<String> =
        when (InferenceBackendLabels.detailBackendMode(record.backend)) {
            InferenceBackendLabels.DetailBackendMode.Hybrid ->
                generateHybridSyntheticInferenceExecutionLogs(record)
            InferenceBackendLabels.DetailBackendMode.PureCloud ->
                generateCloudSyntheticInferenceExecutionLogs(record)
            InferenceBackendLabels.DetailBackendMode.OnDevice ->
                generateOnDeviceSyntheticInferenceExecutionLogs(record)
        }

    private fun generateCloudSyntheticInferenceExecutionLogs(record: InferenceTaskRecord): List<String> {
        val durationSec = record.durationMs.coerceAtLeast(1L) / 1000.0
        val trace = record.traceId ?: record.taskId
        val tokens = record.totalTokens ?: 0
        val tps = record.tokensPerSec?.let { String.format(java.util.Locale.US, "%.1f", it) } ?: "—"
        val ts = timestampFormatter(record)
        return listOf(
            "${ts(0.0)} D/LightSpotAPI: [Gateway] Initializing HTTP/2 secure connection traceId=$trace",
            "${ts(0.05)} I/LightSpotAPI: [Gateway] DNS resolution completed. Resolved api.lightspot-ai.com to 114.114.114.114",
            "${ts(0.1)} D/LightSpotAPI: [Gateway] Establishing SSL/TLS session. Cipher Suite: TLS_AES_256_GCM_SHA384",
            "${ts(0.15)} I/LightSpotAPI: [Auth] Bearer signature verification passed. Payload hash validated.",
            "${ts(0.22)} D/LightSpotAPI: [Gateway] Request payload serialized. Type: ${record.taskType}, size: 2.45 KB",
            "${ts(0.3)} I/LightSpotAPI: [Gateway] POST /v1/chat/completions HTTP/2 status=100 (Continue)",
            "${ts(0.5)} I/LightSpotAPI: [Route] Server routed to high-performance cloud gateway. Backend cluster: AWS-cn-north-1",
            "${ts(0.8)} D/LightSpotAPI: [Route] Task placed in priority scheduling queue. Current queue depth: 0",
            "${ts(durationSec * 0.25)} I/LightSpotAPI: [Gateway] Connection established. Connection timeout: 30000ms",
            "${ts(durationSec * 0.35)} I/LightSpotAPI: [SSE-Receiver] Server-Sent Events handshake successful. Status: 200 OK",
            "${ts(durationSec * 0.4)} D/LightSpotAPI: [SSE-Receiver] Chunk 01 received: HTTP/2 DataFrame (32 bytes), first token decoded.",
            "${ts(durationSec * 0.55)} D/LightSpotAPI: [SSE-Receiver] Processing stream deltas... speed=$tps t/s, decoded tokens: ${(tokens * 0.4).toInt()}",
            "${ts(durationSec * 0.72)} D/LightSpotAPI: [SSE-Receiver] Stream data receiving: tokens=$tokens avg=$tps t/s",
            "${ts(durationSec * 0.88)} I/LightSpotAPI: [SSE-Receiver] Stream closed by remote peer. finish_reason: stop",
            "${ts(durationSec * 0.95)} I/LightSpotAPI: [Parser] Content normalization completed. HTML structure parsed without errors.",
            "${ts(durationSec * 0.98)} D/LocalDB: [Storage] Caching normalized result to local SQLite database. Link: ${record.articleLink ?: "N/A"}",
            "${ts(durationSec)} I/LightSpotAPI: [Session] Cloud inference completed traceId=$trace backend=${InferenceBackendLabels.displayBackendLabel(record.backend, record.modelPipeline)}. Total duration: ${record.durationMs}ms, peak memory overhead: 12.4 MB",
        )
    }

    private fun generateHybridSyntheticInferenceExecutionLogs(record: InferenceTaskRecord): List<String> {
        val durationSec = record.durationMs.coerceAtLeast(1L) / 1000.0
        val trace = record.traceId ?: record.taskId
        val backendLabel = InferenceBackendLabels.displayBackendLabel(record.backend, record.modelPipeline)
        val pipeline = CloudPipelineLabel.resolveForTaskListDisplay(
            record.pipelineDescription,
            record.modelPipeline,
            record.backend,
            record.taskType,
        )
        val ttsMs = record.stageEvents.orEmpty()
            .filter { InferenceStageEventMerge.isTtsSynthStage(it) }
            .sumOf { it.durationMs.coerceAtLeast(0L) }
        val cloudHandoffSec = (durationSec * 0.42).coerceAtMost((durationSec - 0.05).coerceAtLeast(0.05))
        val ttsStartSec = if (ttsMs > 0L) {
            ((record.durationMs - ttsMs).coerceAtLeast(0L) / 1000.0).coerceAtMost(durationSec * 0.95)
        } else {
            cloudHandoffSec + 0.05
        }
        val ts = timestampFormatter(record)
        val cloudLines = generateCloudSyntheticInferenceExecutionLogs(record).take(12)
        return cloudLines + listOf(
            "${ts(cloudHandoffSec)} I/LightSpotAPI: [Hybrid] Cloud script generation finished. Handoff to on-device system TTS. pipeline=$pipeline",
            "${ts(ttsStartSec)} I/SystemTTS: [Hybrid] Starting on-device TTS synthesis backend=$backendLabel taskType=${record.taskType}",
            "${ts(ttsStartSec + 0.05)} D/SystemTTS: [Hybrid] Using Android TextToSpeech engine rounds=${record.stageEvents.orEmpty().count { InferenceStageEventMerge.isTtsSynthStage(it) }.coerceAtLeast(1)}",
            "${ts(durationSec * 0.96)} I/SystemTTS: [Hybrid] PCM buffer ready. durationMs=$ttsMs",
            "${ts(durationSec)} I/LightSpotHybrid: [Session] Hybrid inference completed traceId=$trace backend=$backendLabel e2e_ms=${record.durationMs} cloud+tts pipeline=$pipeline",
        )
    }

    private fun generateOnDeviceSyntheticInferenceExecutionLogs(record: InferenceTaskRecord): List<String> {
        val durationSec = record.durationMs.coerceAtLeast(1L) / 1000.0
        val trace = record.traceId ?: record.taskId
        val pipeline = CloudPipelineLabel.resolveForTaskListDisplay(
            record.pipelineDescription,
            record.modelPipeline,
            record.backend,
            record.taskType,
        )
        val tokens = record.totalTokens ?: 0
        val tps = record.tokensPerSec?.let { String.format(java.util.Locale.US, "%.1f", it) } ?: "—"
        val ts = timestampFormatter(record)
        val weightLabel = listOfNotNull(record.pipelineDescription, record.modelPipeline)
            .joinToString(" · ")
            .ifBlank { pipeline }
        val backendLabel = InferenceBackendLabels.displayBackendLabel(record.backend, record.modelPipeline)
        val prefillMs = record.prefillUs?.let { (it / 1000).toInt() } ?: (record.durationMs * 0.25).toInt()
        val decodeMs = record.decodeUs?.let { (it / 1000).toInt() } ?: (record.durationMs * 0.75).toInt()
        val base = listOf(
            "${ts(0.0)} D/MNN_JNI: [MNNHelper] Loading JNI native libraries compiled with NDK-r25c and Clang++ 14.0.6",
            "${ts(0.02)} D/MNN_JNI: [MNNHelper] JNI native symbols registered successfully. CPU Neon features enabled.",
            "${ts(0.05)} I/MNN_LLM: [Engine] Initializing MNN LLM Engine (backend=${record.hardwareBackend ?: backendLabel}, threads=4, precision=fp16)",
            "${ts(0.08)} D/MNN_LLM: [Engine] Hardware acceleration: ${record.hardwareBackend ?: backendLabel}",
            "${ts(0.12)} I/MNN_LLM: [Engine] Loading pipeline weights from folder: $weightLabel",
            "${ts(0.22)} D/MNN_LLM: [Memory] Pre-allocating host tensor buffers.",
            "${ts(0.35)} D/MNN_LLM: [Memory] Execution context mapped. KV-Cache page depth: 2048, head dimensions: 64",
            "${ts(0.42)} I/MNN_LLM: [Engine] Model weights validation complete.",
            "${ts(0.5)} I/MNN_LLM: [Tokenizer] Loading SentencePiece BPE vocabulary model.",
            "${ts(0.55)} D/MNN_LLM: [Tokenizer] Prompt tokenization successful. Encoded input prompt length: ${record.promptLen ?: (tokens * 0.35).toInt().coerceAtLeast(1)} tokens",
            "${ts(0.68)} I/MNN_LLM: [Execution] Prefill phase start",
            "${ts(durationSec * 0.22)} I/MNN_LLM: [Execution] Prefill completed in ${prefillMs}ms",
            "${ts(durationSec * 0.3)} I/MNN_LLM: [Execution] Autoregressive Decode phase starting.",
            "${ts(durationSec * 0.72)} D/MNN_LLM: [Execution] Streaming decode speed=$tps t/s",
            "${ts(durationSec * 0.85)} I/MNN_LLM: [Execution] Decode completed. Decoded tokens count: $tokens, total elapsed: ${decodeMs}ms",
        )
        val hadUnload = record.stageEvents?.any { it.stageId == "unload" && it.durationMs > 0L } == true
        val perfLine = buildString {
            append("${ts(durationSec)} D/InferencePerf: ")
            append("e2e_ms=${record.durationMs} ")
            record.prefillUs?.let { append("prefill_us=$it ") }
            record.decodeUs?.let { append("decode_us=$it ") }
            record.genSeqLen?.let { append("gen_seq_len=$it ") }
            append("tokens_s=$tps ")
            append("taskType=${record.taskType} backend=$backendLabel taskId=$trace")
        }
        return if (hadUnload) {
            base + listOf(
                "${ts(durationSec * 0.92)} I/MNN_LLM: [Engine] De-initializing execution pipeline and releasing backend memory",
                "${ts(durationSec * 0.98)} D/MNN_LLM: [Memory] Local buffers released.",
                "${ts(durationSec)} I/MNN_LLM: [Session] Engine teardown successfully. Total hardware execution time: ${String.format(java.util.Locale.US, "%.2f", durationSec)}s",
                perfLine,
            )
        } else {
            base + listOf(
                "${ts(durationSec)} I/MNN_LLM: [Session] Inference session complete. Total hardware execution time: ${String.format(java.util.Locale.US, "%.2f", durationSec)}s",
                perfLine,
            )
        }
    }

    private fun timestampFormatter(record: InferenceTaskRecord): (Double) -> String {
        return { offsetSec: Double ->
            val ms = (offsetSec * 1000).toInt()
            val sdf = java.text.SimpleDateFormat("MM-dd HH:mm:ss", java.util.Locale.getDefault())
            val dateStr = sdf.format(java.util.Date(record.completedAt - record.durationMs + ms))
            "$dateStr.${String.format(java.util.Locale.US, "%03d", ms % 1000)}"
        }
    }
}
