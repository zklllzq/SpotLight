package com.xmankevin.lightspot.data.llm.inference

import kotlinx.serialization.Serializable
import com.xmankevin.lightspot.data.insight.profile.AiUserProfileHistorySnapshot
import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
/**
 * 推理执行情况详情（时间轴、MNN/云端分步遥测等），与列表卡片 [InferenceTaskRecord] 分库存储。
 * 键为 [com.xmankevin.lightspot.data.prefs.InferenceTaskHistoryDataStore.recordKey]。
 */
@Serializable
data class InferenceExecutionDetail(
    val stageEvents: List<InferenceStageEvent>? = null,
    val traceId: String? = null,
    val prefillUs: Long? = null,
    val decodeUs: Long? = null,
    val sampleUs: Long? = null,
    val promptLen: Int? = null,
    val genSeqLen: Int? = null,
    val hardwareBackend: String? = null,
    val httpStatus: Int? = null,
    val apiEndpoint: String? = null,
    /** 任务执行期捕获或回退合成的 logcat 行；删除历史卡片时一并移除。 */
    val executionLogLines: List<String>? = null,
    /** 完成瞬间 RAM/热状态等；详情展开与复制报表读此快照。 */
    val runtimeSnapshot: InferenceExecutionRuntimeSnapshot? = null,
    /** AI 画像推理成功时的更新前快照；列表 JSON 不持久化。 */
    val aiProfileBefore: AiUserProfileHistorySnapshot? = null,
    /** AI 画像推理成功时的更新后快照；列表 JSON 不持久化。 */
    val aiProfileAfter: AiUserProfileHistorySnapshot? = null,
)

internal fun InferenceTaskRecord.toExecutionDetail(): InferenceExecutionDetail? {
    if (stageEvents.isNullOrEmpty() &&
        traceId.isNullOrBlank() &&
        prefillUs == null &&
        decodeUs == null &&
        sampleUs == null &&
        promptLen == null &&
        genSeqLen == null &&
        hardwareBackend.isNullOrBlank() &&
        httpStatus == null &&
        apiEndpoint.isNullOrBlank() &&
        executionLogLines.isNullOrEmpty() &&
        runtimeSnapshot == null &&
        aiProfileBefore == null &&
        aiProfileAfter == null
    ) {
        return null
    }
    return InferenceExecutionDetail(
        stageEvents = stageEvents,
        traceId = traceId,
        prefillUs = prefillUs,
        decodeUs = decodeUs,
        sampleUs = sampleUs,
        promptLen = promptLen,
        genSeqLen = genSeqLen,
        hardwareBackend = hardwareBackend,
        httpStatus = httpStatus,
        apiEndpoint = apiEndpoint,
        executionLogLines = executionLogLines?.takeIf { it.isNotEmpty() },
        runtimeSnapshot = runtimeSnapshot,
        aiProfileBefore = aiProfileBefore,
        aiProfileAfter = aiProfileAfter,
    )
}

internal fun InferenceTaskRecord.withExecutionDetail(detail: InferenceExecutionDetail?): InferenceTaskRecord {
    if (detail == null) return this
    return copy(
        stageEvents = detail.stageEvents ?: stageEvents,
        traceId = detail.traceId ?: traceId,
        prefillUs = detail.prefillUs ?: prefillUs,
        decodeUs = detail.decodeUs ?: decodeUs,
        sampleUs = detail.sampleUs ?: sampleUs,
        promptLen = detail.promptLen ?: promptLen,
        genSeqLen = detail.genSeqLen ?: genSeqLen,
        hardwareBackend = detail.hardwareBackend ?: hardwareBackend,
        httpStatus = detail.httpStatus ?: httpStatus,
        apiEndpoint = detail.apiEndpoint ?: apiEndpoint,
        executionLogLines = detail.executionLogLines ?: executionLogLines,
        runtimeSnapshot = detail.runtimeSnapshot ?: runtimeSnapshot,
        aiProfileBefore = detail.aiProfileBefore ?: aiProfileBefore,
        aiProfileAfter = detail.aiProfileAfter ?: aiProfileAfter,
    )
}

/** 列表持久化用：保留卡片副指标所需的 [firstTokenMs]/[streamMs]，其余详情字段外置。 */
internal fun InferenceTaskRecord.stripExecutionDetailFields(): InferenceTaskRecord = copy(
    stageEvents = null,
    traceId = null,
    prefillUs = null,
    decodeUs = null,
    sampleUs = null,
    promptLen = null,
    genSeqLen = null,
    hardwareBackend = null,
    httpStatus = null,
    apiEndpoint = null,
    executionLogLines = null,
    runtimeSnapshot = null,
    aiProfileBefore = null,
    aiProfileAfter = null,
)
