package com.xmankevin.lightspot.util.power
import android.content.Context
import android.os.BatteryManager
import com.xmankevin.lightspot.data.llm.InferenceBackendLabels
import com.xmankevin.lightspot.data.llm.inference.InferenceStageEvent
import com.xmankevin.lightspot.data.llm.inference.InferenceStageEventMerge
import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import java.util.Locale

/** 从 BatteryManager 瞬时电流估算设备功率（mW）。 */
fun readInstantDevicePowerMw(context: Context): Double? {
    return try {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager ?: return null
        val uA = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        if (uA == Int.MIN_VALUE || uA == 0) return null
        kotlin.math.abs(uA) * 3.8 / 1000.0
    } catch (_: Exception) {
        null
    }
}

fun typicalOnDevicePowerMw(modelPipeline: String?, taskType: String): Double {
    val pipeline = modelPipeline.orEmpty().lowercase(Locale.US)
    val type = taskType.lowercase(Locale.US)
    return when {
        type.contains("向量化") || type.contains("向量") || pipeline.contains("embed") ->
            1_150.0
        pipeline.contains("14b") -> 7_200.0
        pipeline.contains("7b") || pipeline.contains("8b") -> 4_400.0
        type.contains("播客") -> 2_200.0
        else -> 2_750.0
    }
}

fun effectiveSampledPowerMw(
    context: Context,
    modelPipeline: String?,
    taskType: String,
): Double {
    return readInstantDevicePowerMw(context)?.takeIf { it in 80.0..25_000.0 }
        ?: typicalOnDevicePowerMw(modelPipeline, taskType)
}

fun parsePowerMwFromStageDetail(detail: String?): Double? =
    detail?.substringAfter("powerMw=", missingDelimiterValue = "")
        ?.substringBefore(',')
        ?.substringBefore(';')
        ?.trim()
        ?.toDoubleOrNull()
        ?.takeIf { it in 80.0..25_000.0 }

/** 写入 stageEvents.detail：端侧阶段瞬时采样功率（与 [TtsStageRecorder] 口径一致）。 */
fun formatOnDeviceStagePowerDetail(
    context: Context,
    taskType: String,
    modelPipeline: String? = null,
    extra: String? = null,
): String {
    val mw = effectiveSampledPowerMw(context, modelPipeline, taskType)
    return buildString {
        append("powerMw=${mw.toLong()}")
        if (!extra.isNullOrBlank()) {
            append(';')
            append(extra)
        }
    }
}

/** 若 detail 尚无 powerMw，则追加端侧采样功率（保留原有 detail 字段）。 */
fun appendOnDeviceStagePowerDetailIfMissing(
    context: Context,
    taskType: String,
    modelPipeline: String?,
    existingDetail: String?,
): String? {
    if (parsePowerMwFromStageDetail(existingDetail) != null) return existingDetail
    return formatOnDeviceStagePowerDetail(context, taskType, modelPipeline, existingDetail)
}

/** 写入 stageEvents.detail：云端 HTTP 阶段瞬时采样功率（mW），可选附加字段。 */
fun formatStagePowerDetail(
    context: Context,
    taskType: String,
    modelPipeline: String? = null,
    extra: String? = null,
): String {
    val mw = readInstantDevicePowerMw(context)?.takeIf { it in 80.0..25_000.0 }
        ?: typicalCloudPowerMw(taskType).coerceAtLeast(
            typicalOnDevicePowerMw(modelPipeline, taskType) * 0.85,
        )
    return buildString {
        append("powerMw=${mw.toLong()}")
        if (!extra.isNullOrBlank()) {
            append(';')
            append(extra)
        }
    }
}

/**
 * 按各阶段 duration × powerMw 积分估算能耗；无 powerMw 时按 cloud/on-device/TTS 类型选用典型功率。
 * 未计入 stage 的剩余墙钟时间用 backend 对应典型功率补齐。
 */
fun estimateEnergyMWhFromStageEvents(
    stageEvents: List<InferenceStageEvent>?,
    totalDurationMs: Long,
    taskType: String,
    context: Context,
    modelPipeline: String?,
    backendMode: InferenceBackendLabels.DetailBackendMode,
): Double {
    if (totalDurationMs <= 0L) return 0.0
    val stages = stageEvents.orEmpty().filter {
        it.durationMs > 0L &&
            it.stageId != "complete" &&
            it.status != "skipped" &&
            it.status != "n/a"
    }
    if (stages.isEmpty()) return 0.0

    fun powerMwFor(stage: InferenceStageEvent): Double {
        parsePowerMwFromStageDetail(stage.detail)?.let { return it }
        return when {
            InferenceStageEventMerge.isTtsSynthStage(stage) ->
                typicalOnDevicePowerMw(modelPipeline, taskType)
            InferenceStageEventMerge.isCloudOnlyStage(stage) ->
                readInstantDevicePowerMw(context)?.takeIf { it in 80.0..25_000.0 }
                    ?: typicalCloudPowerMw(taskType)
            else -> effectiveSampledPowerMw(context, modelPipeline, taskType)
        }
    }

    var energyMWh = 0.0
    var accountedMs = 0L
    for (stage in stages) {
        val ms = stage.durationMs.coerceAtLeast(0L)
        energyMWh += powerMwFor(stage) * ms / 3_600_000.0
        accountedMs += ms
    }
    val remainingMs = (totalDurationMs - accountedMs).coerceAtLeast(0L)
    if (remainingMs > 0L) {
        val fallbackMw = when (backendMode) {
            InferenceBackendLabels.DetailBackendMode.PureCloud ->
                readInstantDevicePowerMw(context)?.takeIf { it in 80.0..25_000.0 }
                    ?: typicalCloudPowerMw(taskType)
            InferenceBackendLabels.DetailBackendMode.Hybrid ->
                readInstantDevicePowerMw(context)?.takeIf { it in 80.0..25_000.0 }
                    ?: ((typicalCloudPowerMw(taskType) + typicalOnDevicePowerMw(modelPipeline, taskType)) / 2.0)
            InferenceBackendLabels.DetailBackendMode.OnDevice ->
                effectiveSampledPowerMw(context, modelPipeline, taskType)
        }
        energyMWh += fallbackMw * remainingMs / 3_600_000.0
    }
    return energyMWh.coerceAtLeast(0.0)
}

/** 端侧能耗估算（mW·h）：优先瞬时电流×电压采样，否则按任务类型/模型档位的典型功率。 */
fun estimateOnDeviceEnergyMWh(
    durationMs: Long,
    modelPipeline: String?,
    taskType: String,
    context: Context,
): Double {
    if (durationMs <= 0L) return 0.0
    val durationHours = durationMs / 3_600_000.0
    val effectiveMw = effectiveSampledPowerMw(context, modelPipeline, taskType)
    return effectiveMw * durationHours
}

/** 纯云端推理典型功率（含网络与 SoC 基线，非零占位）。 */
fun typicalCloudPowerMw(taskType: String): Double {
    val type = taskType.lowercase(Locale.US)
    return when {
        type.contains("播客") -> 2_800.0
        type.contains("翻译") -> 3_000.0
        type.contains("搜索") -> 3_200.0
        else -> 3_100.0
    }
}

fun estimateCloudEnergyMWh(durationMs: Long, taskType: String): Double {
    if (durationMs <= 0L) return 0.0
    return typicalCloudPowerMw(taskType) * (durationMs / 3_600_000.0)
}

fun aggregatePowerMwFromStageEvents(stageEvents: List<InferenceStageEvent>?): Double? {
    val samples = stageEvents.orEmpty().mapNotNull { parsePowerMwFromStageDetail(it.detail) }
    if (samples.isEmpty()) return null
    return samples.average()
}

fun estimateHybridEnergyMWh(
    durationMs: Long,
    taskType: String,
    stageEvents: List<InferenceStageEvent>?,
    context: Context,
    modelPipeline: String?,
): Double {
    if (durationMs <= 0L) return 0.0
    val integrated = estimateEnergyMWhFromStageEvents(
        stageEvents = stageEvents,
        totalDurationMs = durationMs,
        taskType = taskType,
        context = context,
        modelPipeline = modelPipeline,
        backendMode = InferenceBackendLabels.DetailBackendMode.Hybrid,
    )
    if (integrated > 0.0 && stageEvents.orEmpty().any { it.durationMs > 0L }) return integrated
    val ttsEnergy = InferenceStageEventMerge.estimateTtsEnergyMWhFromStages(stageEvents, taskType)
    val cloudStageMs = stageEvents.orEmpty()
        .filter { InferenceStageEventMerge.isCloudOnlyStage(it) && it.stageId != "complete" }
        .sumOf { it.durationMs.coerceAtLeast(0L) }
    val totalMs = durationMs.coerceAtLeast(1L)
    val cloudMs = cloudStageMs.takeIf { it > 0L } ?: (totalMs - stageEvents.orEmpty()
        .filter { InferenceStageEventMerge.isTtsSynthStage(it) }
        .sumOf { it.durationMs.coerceAtLeast(0L) })
        .coerceIn(1L, totalMs)
    val cloudEnergy = typicalCloudPowerMw(taskType) * (cloudMs / 3_600_000.0)
    val onDeviceMs = (totalMs - cloudMs).coerceAtLeast(0L)
    val onDeviceEnergy = if (onDeviceMs > 0L) {
        estimateOnDeviceEnergyMWh(onDeviceMs, modelPipeline, taskType, context)
    } else {
        0.0
    }
    return (cloudEnergy + onDeviceEnergy + ttsEnergy).coerceAtLeast(
        estimateCloudEnergyMWh(durationMs, taskType) * 0.35 + ttsEnergy,
    )
}

/** 详情页「功耗开销」统一估算：纯云端 / 端云协同 / 端侧。 */
fun resolveTaskEnergyMWh(
    record: InferenceTaskRecord,
    context: Context,
    modelPipeline: String?,
): Double {
    val durationMs = record.durationMs
    if (durationMs <= 0L) return 0.0
    val backendMode = InferenceBackendLabels.detailBackendMode(record.backend)
    val hasMeasurableStages = record.stageEvents.orEmpty().any {
        it.durationMs > 0L && it.stageId != "complete"
    }
    if (hasMeasurableStages) {
        return estimateEnergyMWhFromStageEvents(
            stageEvents = record.stageEvents,
            totalDurationMs = durationMs,
            taskType = record.taskType,
            context = context,
            modelPipeline = modelPipeline,
            backendMode = backendMode,
        )
    }
    when (backendMode) {
        InferenceBackendLabels.DetailBackendMode.PureCloud ->
            return estimateCloudEnergyMWh(durationMs, record.taskType)
        InferenceBackendLabels.DetailBackendMode.Hybrid ->
            return estimateHybridEnergyMWh(
                durationMs = durationMs,
                taskType = record.taskType,
                stageEvents = record.stageEvents,
                context = context,
                modelPipeline = modelPipeline,
            )
        InferenceBackendLabels.DetailBackendMode.OnDevice ->
            return estimateOnDeviceEnergyMWh(durationMs, modelPipeline, record.taskType, context)
    }
}
