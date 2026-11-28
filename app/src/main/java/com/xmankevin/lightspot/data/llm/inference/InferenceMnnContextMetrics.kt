package com.xmankevin.lightspot.data.llm.inference
import org.json.JSONObject
import com.xmankevin.lightspot.util.power.parsePowerMwFromStageDetail
import com.xmankevin.lightspot.data.llm.InferenceBackendLabels
import com.xmankevin.lightspot.data.llm.InferenceTaskQueueState
import com.xmankevin.lightspot.data.llm.InferenceTaskState
internal object InferenceTaskCoordinatorMetrics {
/** 从 MNN context JSON 解析 token 与阶段遥测。 */
fun parseMnnContextMetrics(contextJson: String?): MnnContextMetrics {
    if (contextJson.isNullOrBlank()) {
        return MnnContextMetrics(null, null, null, null, null, null, null, null)
    }
    return try {
        val obj = JSONObject(contextJson)
        val genSeqLen = obj.optInt("gen_seq_len", 0)
        val decodeUs = obj.optLong("decode_us", 0L)
        val prefillUs = obj.optLong("prefill_us", 0L).takeIf { it > 0 }
        val sampleUs = obj.optLong("sample_us", 0L).takeIf { it > 0 }
        val promptLen = obj.optInt("prompt_len", 0).takeIf { it > 0 }
        val totalTokens = if (genSeqLen > 0) genSeqLen else null
        val tokensPerSec = if (decodeUs > 0 && genSeqLen > 0) {
            genSeqLen / (decodeUs / 1_000_000.0)
        } else null
        val backend = obj.optString("backend", "").takeIf { it.isNotBlank() }
            ?: obj.optString("device", "").takeIf { it.isNotBlank() }
        fun optPositiveLong(key: String): Long? = obj.optLong(key, 0L).takeIf { it > 0L }
        val opEncoderUsed = when (obj.optString("op_encoder_used", "").lowercase()) {
            "true" -> true
            "false" -> false
            else -> null
        }
        MnnContextMetrics(
            totalTokens = totalTokens,
            tokensPerSec = tokensPerSec,
            prefillUs = prefillUs,
            decodeUs = decodeUs.takeIf { it > 0 },
            sampleUs = sampleUs,
            promptLen = promptLen,
            genSeqLen = genSeqLen.takeIf { it > 0 },
            hardwareBackend = backend,
            fallbackBackend = obj.optString("fallback_backend", "").takeIf { it.isNotBlank() },
            opEncoderUsed = opEncoderUsed,
            opEncoderSkippedReason = obj.optString("op_encoder_skipped_reason", "").takeIf { it.isNotBlank() },
            loadUs = optPositiveLong("load_us"),
            warmupUs = optPositiveLong("warmup_us"),
            waitUs = optPositiveLong("wait_us"),
            resetUs = optPositiveLong("reset_us"),
            gapUs = optPositiveLong("gap_us"),
        )
    } catch (_: Exception) {
        parseMnnContextMetricsFallback(contextJson)
    }
}

private fun parseMnnContextMetricsFallback(contextJson: String): MnnContextMetrics {
    fun longValue(key: String): Long? =
        """"$key"\s*:\s*(\d+)""".toRegex().find(contextJson)?.groupValues?.getOrNull(1)?.toLongOrNull()
    fun intValue(key: String): Int? = longValue(key)?.toInt()
    fun stringValue(key: String): String? =
        """"$key"\s*:\s*"([^"]*)"""".toRegex().find(contextJson)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
    fun booleanValue(key: String): Boolean? =
        """"$key"\s*:\s*(true|false)""".toRegex().find(contextJson)?.groupValues?.getOrNull(1)?.toBooleanStrictOrNull()
    val genSeqLen = intValue("gen_seq_len")
    val decodeUs = longValue("decode_us")
    val tokensPerSec = if ((decodeUs ?: 0L) > 0L && (genSeqLen ?: 0) > 0) {
        genSeqLen!! / (decodeUs!! / 1_000_000.0)
    } else null
    return MnnContextMetrics(
        totalTokens = genSeqLen,
        tokensPerSec = tokensPerSec,
        prefillUs = longValue("prefill_us"),
        decodeUs = decodeUs,
        sampleUs = longValue("sample_us"),
        promptLen = intValue("prompt_len"),
        genSeqLen = genSeqLen,
        hardwareBackend = stringValue("backend") ?: stringValue("device"),
        fallbackBackend = stringValue("fallback_backend"),
        opEncoderUsed = booleanValue("op_encoder_used"),
        opEncoderSkippedReason = stringValue("op_encoder_skipped_reason"),
        loadUs = longValue("load_us"),
        warmupUs = longValue("warmup_us"),
        waitUs = longValue("wait_us"),
        resetUs = longValue("reset_us"),
        gapUs = longValue("gap_us"),
    )
}

/** 多段端侧生成时累加 gen_seq_len / decode_us 等，避免仅保留最后一段 metrics。 */
internal fun mergeMnnContextJson(existingJson: String?, incomingJson: String): String {
    val inc = parseMnnContextMetrics(incomingJson)
    if (existingJson.isNullOrBlank()) return incomingJson
    val old = parseMnnContextMetrics(existingJson)
    val genSeqLen = (old.genSeqLen ?: 0) + (inc.genSeqLen ?: 0)
    val decodeUs = (old.decodeUs ?: 0L) + (inc.decodeUs ?: 0L)
    val prefillUs = (old.prefillUs ?: 0L) + (inc.prefillUs ?: 0L)
    val sampleUs = (old.sampleUs ?: 0L) + (inc.sampleUs ?: 0L)
    val promptLen = (old.promptLen ?: 0) + (inc.promptLen ?: 0)
    return JSONObject().apply {
        if (genSeqLen > 0) put("gen_seq_len", genSeqLen)
        if (decodeUs > 0) put("decode_us", decodeUs)
        if (prefillUs > 0) put("prefill_us", prefillUs)
        if (sampleUs > 0) put("sample_us", sampleUs)
        if (promptLen > 0) put("prompt_len", promptLen)
        inc.hardwareBackend?.let { put("backend", it) }
        inc.fallbackBackend?.let { put("fallback_backend", it) }
        inc.opEncoderUsed?.let { put("op_encoder_used", it) }
        inc.opEncoderSkippedReason?.let { put("op_encoder_skipped_reason", it) }
        inc.loadUs?.let { put("load_us", (old.loadUs ?: 0L) + it) }
        inc.warmupUs?.let { put("warmup_us", (old.warmupUs ?: 0L) + it) }
        inc.waitUs?.let { put("wait_us", (old.waitUs ?: 0L) + it) }
        inc.resetUs?.let { put("reset_us", (old.resetUs ?: 0L) + it) }
        inc.gapUs?.let { put("gap_us", (old.gapUs ?: 0L) + it) }
    }.toString()
}

/**
 * 历史记录 Token / 吞吐：端云协同优先云侧 usage；纯端侧用累加 MNN；禁止误用全局 stale MNN。
 */
internal fun resolveTokenMetricsForHistory(
    backend: String,
    mnnMetrics: MnnContextMetrics,
    cloudTotalTokens: Int?,
    cloudTokensPerSec: Double?,
    durationMs: Long,
): Pair<Int?, Double?> {
    val cloudTokens = cloudTotalTokens?.takeIf { it > 0 }
    val mnnTokens = mnnMetrics.totalTokens?.takeIf { it > 0 }
    if (InferenceBackendLabels.isHybridBackend(backend)) {
        if (cloudTokens != null) {
            val tps = cloudTokensPerSec
                ?: if (durationMs > 0) cloudTokens * 1000.0 / durationMs.toDouble() else null
            return cloudTokens to tps
        }
        return null to null
    }
    if (mnnTokens != null) {
        return mnnTokens to mnnMetrics.tokensPerSec
    }
    if (cloudTokens != null) {
        val tps = cloudTokensPerSec
            ?: if (durationMs > 0) cloudTokens * 1000.0 / durationMs.toDouble() else null
        return cloudTokens to tps
    }
    return null to null
}

private fun parseTokenMetrics(contextJson: String?): Pair<Int?, Double?> {
    val m = parseMnnContextMetrics(contextJson)
    return m.totalTokens to m.tokensPerSec
}

/** 是否云端通道（含端云协同等 cloud-like 后端）。 */
internal fun isCloudLane(backend: String): Boolean =
    InferenceBackendLabels.isCloudLikeBackend(backend)

internal fun isOnDeviceLane(backend: String): Boolean =
    !InferenceBackendLabels.isCloudLikeBackend(backend)

/**
 * 前台任务双 lane 互斥：同 lane（云端/端云协同 vs 端侧）内非后台批量任务互斥；
 * 跨 lane（一个 cloud-like + 一个 on-device）允许并行。
 */
internal fun blocksSameForegroundLane(running: InferenceTaskState, newBackend: String): Boolean =
    !running.isBackgroundBatch && isCloudLane(running.backend) == isCloudLane(newBackend)

/**
 * 分流还排在同后端任务后面时，列表不该写成已经在刷新。
 * 运行组里别的同后端任务，或排队组里排在它前面的同后端任务，都算前序。
 */
internal fun sameExecutionLaneAheadOf(
    state: InferenceTaskQueueState,
    taskId: String,
    fallbackBackend: String,
): Boolean {
    val self = (state.runningTasks + state.queuedTasks).firstOrNull { it.taskId == taskId }
    val backend = self?.backend?.takeIf { it.isNotBlank() } ?: fallbackBackend
    fun sameLane(task: InferenceTaskState): Boolean =
        task.taskId != taskId && isCloudLane(task.backend) == isCloudLane(backend)
    if (state.runningTasks.any(::sameLane)) return true
    val index = state.queuedTasks.indexOfFirst { it.taskId == taskId }
    if (index <= 0) return false
    return state.queuedTasks.take(index).any(::sameLane)
}

/** 失败/取消后按同后端优先提升下一个任务，避免云端与端侧任务互相“抢显示/抢执行感知”。 */
fun pickNextTaskToPromote(
    queuedTasks: List<InferenceTaskState>,
    completedTask: InferenceTaskState?,
): InferenceTaskState? {
    if (queuedTasks.isEmpty()) return null
    val promoteCloud = completedTask?.let { isCloudLane(it.backend) } ?: false
    return queuedTasks.firstOrNull {
        it.dependencyPhase == null &&
            isCloudLane(it.backend) == promoteCloud
    }
}
}

/** 纯云端任务不采集端侧 MNN 指标；「云端+端侧」等混合后端仍需采集。 */
internal fun shouldCaptureOnDeviceMnnMetrics(backend: String): Boolean = backend != "云端"

/** 合并实时阶段记录与 MNN 上下文指标，避免历史页时间轴仅剩「加载模型」。 */
internal fun mergeInferenceStageEvents(
    recorded: List<InferenceStageEvent>,
    mnnMetrics: MnnContextMetrics,
    stagePowerDetail: String? = null,
): List<InferenceStageEvent>? {
    val infrastructureIds = setOf(
        "load_model",
        "load_cache",
        "unload",
        "unload_skipped",
        "cloud_buffer",
    )
    val infrastructure = recorded.filter {
        it.stageId in infrastructureIds &&
            it.durationMs > 0L &&
            it.status != "skipped"
    }
    val executionFromRecorder = recorded.filter {
        it.stageId !in infrastructureIds && it.durationMs > 0L
    }
    val derivedExecution = buildList {
        mnnMetrics.prefillUs?.let { us ->
            add(
                InferenceStageEvent(
                    stageId = "prefill",
                    label = "Prefill",
                    durationMs = (us / 1000).coerceAtLeast(1L),
                ),
            )
        }
        mnnMetrics.decodeUs?.let { us ->
            add(
                InferenceStageEvent(
                    stageId = "decode",
                    label = "Decode",
                    durationMs = (us / 1000).coerceAtLeast(1L),
                ),
            )
        }
        mnnMetrics.sampleUs?.let { us ->
            if (isNotEmpty()) {
                add(
                    InferenceStageEvent(
                        stageId = "sample",
                        label = "采样",
                        durationMs = (us / 1000).coerceAtLeast(1L),
                    ),
                )
            }
        }
    }
    val execution = when {
        executionFromRecorder.isNotEmpty() -> executionFromRecorder
        derivedExecution.isNotEmpty() -> derivedExecution
        else -> emptyList()
    }
    fun attachPowerIfNeeded(event: InferenceStageEvent): InferenceStageEvent {
        if (stagePowerDetail.isNullOrBlank() || event.status == "skipped") return event
        if (parsePowerMwFromStageDetail(event.detail) != null) return event
        val mergedDetail = when {
            event.detail.isNullOrBlank() -> stagePowerDetail
            else -> "$stagePowerDetail;${event.detail}"
        }
        return event.copy(detail = mergedDetail)
    }
    val merged = (infrastructure + execution).map { attachPowerIfNeeded(it) }
    return merged.takeIf { it.isNotEmpty() }
}
