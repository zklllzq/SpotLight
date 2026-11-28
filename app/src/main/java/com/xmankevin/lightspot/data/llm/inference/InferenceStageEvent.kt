package com.xmankevin.lightspot.data.llm.inference

import kotlinx.serialization.Serializable

/** 推理任务单阶段事件，用于执行页时间轴与指标展示。 */
@Serializable
data class InferenceStageEvent(
    val stageId: String,
    val label: String,
    val startMs: Long = 0L,
    val durationMs: Long,
    val status: String = "ok",
    val detail: String? = null,
)

/** 从 MNN context JSON 解析的端侧推理遥测快照。 */
@Serializable
data class MnnContextMetrics(
    val totalTokens: Int?,
    val tokensPerSec: Double?,
    val prefillUs: Long?,
    val decodeUs: Long?,
    val sampleUs: Long?,
    val promptLen: Int?,
    val genSeqLen: Int?,
    val hardwareBackend: String?,
    val fallbackBackend: String? = null,
    val opEncoderUsed: Boolean? = null,
    val opEncoderSkippedReason: String? = null,
    val loadUs: Long? = null,
    val warmupUs: Long? = null,
    val waitUs: Long? = null,
    val resetUs: Long? = null,
    val gapUs: Long? = null,
)
