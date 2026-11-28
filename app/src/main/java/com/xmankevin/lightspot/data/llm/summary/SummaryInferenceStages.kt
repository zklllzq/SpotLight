package com.xmankevin.lightspot.data.llm.summary

import com.xmankevin.lightspot.data.llm.inference.InferenceStageEvent
import com.xmankevin.lightspot.data.llm.pipelineLabelFromEmbeddingBackend
/** 7 天档案 / 收藏摘要 / 每日简报推理任务分步阶段（主题 embedding 选材等）。 */
object SummaryInferenceStages {
    const val STAGE_SOURCE_SELECTION = "summary_source_selection"
    const val STAGE_EMBED_ENCODE = "summary_embed_encode"
    const val STAGE_EMBED_KNN = "summary_embed_knn"

    const val LABEL_SOURCE_SELECTION = "选材"
    const val LABEL_EMBED_ENCODE = "Embedding 编码"
    const val LABEL_EMBED_KNN = "KNN 检索"

    /** 推理卡片「使用模型」行：Embedding 选材 + 主模型链路（非 phase 文案）。 */
    const val PHASE_EMBEDDING_SELECTION = "Embedding · 选材"

    /** 推理任务卡片 phase：主题 Embedding 选材进行中。 */
    const val PHASE_SOURCE_SELECTION = "选材中"

    /** UI 上「选材中」最短展示时长，避免选材过快一闪而过。 */
    const val MIN_SOURCE_SELECTION_PHASE_MS = 500L

    const val EMBEDDING_BACKEND_DETAIL_PREFIX = "embeddingBackend="
    const val EMBEDDING_MODE_DETAIL_PREFIX = "embeddingMode="

    const val STAGE_EMBED_LOAD = "embed_load_model"

    const val LABEL_EMBED_LOAD = "加载 Embedding"

    fun isSummarySourceStage(event: InferenceStageEvent): Boolean =
        event.stageId == STAGE_SOURCE_SELECTION ||
            event.stageId == STAGE_EMBED_LOAD ||
            event.stageId == STAGE_EMBED_ENCODE ||
            event.stageId == STAGE_EMBED_KNN

    fun isSourceSelectionStage(event: InferenceStageEvent): Boolean = isSummarySourceStage(event)

    /** 推理卡片「使用模型」行：Embedding → 主模型（端侧 Main / 云端 DeepSeek V4 Pro 等）。 */
    fun phaseForMain(mainModelLabel: String): String =
        "Embedding → ${mainModelLabel.trim()}"

    /**
     * phase 文案保持原样（选材中 / 生成中 / 请求中）；Embedding 链路仅写入 pipelineDescription。
     */
    fun decoratePhase(rawPhase: String, @Suppress("UNUSED_PARAMETER") mainModelLabel: String): String =
        rawPhase.trim()

    fun embeddingBackendDetail(backend: String): String? =
        backend.trim().takeIf { it.isNotBlank() }?.let { "$EMBEDDING_BACKEND_DETAIL_PREFIX$it" }

    /** 选材 stage detail：实际后端 + 用户向量化档位（auto/opencl/cpu）。 */
    fun embeddingSelectionStageDetail(loadedBackend: String, configuredMode: String): String? {
        val parts = listOfNotNull(
            embeddingBackendDetail(loadedBackend),
            configuredMode.trim().lowercase().takeIf { it.isNotBlank() }
                ?.let { "$EMBEDDING_MODE_DETAIL_PREFIX$it" },
        )
        return parts.takeIf { it.isNotEmpty() }?.joinToString(";")
    }

    fun embeddingBackendFromDetail(detail: String?): String? {
        if (detail.isNullOrBlank()) return null
        if (!detail.contains(EMBEDDING_BACKEND_DETAIL_PREFIX)) return null
        // 播客任务 attachPowerIfNeeded 会在前部追加 powerMw=…;embeddingBackend=…
        return detail.substringAfter(EMBEDDING_BACKEND_DETAIL_PREFIX)
            .substringBefore(";")
            .substringBefore(",")
            .trim()
            .takeIf { it.isNotBlank() }
    }

    fun embeddingBackendFromStages(stageEvents: List<InferenceStageEvent>?): String? =
        stageEvents.orEmpty()
            .filter { isSummarySourceStage(it) }
            .firstNotNullOfOrNull { embeddingBackendFromDetail(it.detail) }

    /** 推理概况详情页指标区：Embedding 后端展示标签（如 GPU (OpenCL) / CPU）。 */
    fun resolveEmbeddingBackendDisplayLabel(stageEvents: List<InferenceStageEvent>?): String? {
        val loaded = embeddingBackendFromStages(stageEvents) ?: return null
        return pipelineLabelFromEmbeddingBackend(loaded)
    }

    /** 仅关键词字面匹配、未走 Embedding KNN 时的指标行占位文案。 */
    const val KEYWORD_ONLY_SOURCE_SELECTION_METRICS = "—（仅关键词选材）"

    /**
     * 概况页「Embedding 后端」指标行：KNN 选材展示后端；仅关键词选材展示 [KEYWORD_ONLY_SOURCE_SELECTION_METRICS]；
     * 无主题选材阶段则不展示（null）。
     */
    fun resolveEmbeddingBackendMetricsRow(stageEvents: List<InferenceStageEvent>?): String? {
        resolveEmbeddingBackendDisplayLabel(stageEvents)?.let { return it }
        val events = stageEvents.orEmpty()
        val hasKeywordOnlySelection = events.any { it.stageId == STAGE_SOURCE_SELECTION } &&
            events.none { it.stageId == STAGE_EMBED_ENCODE || it.stageId == STAGE_EMBED_KNN }
        return if (hasKeywordOnlySelection) KEYWORD_ONLY_SOURCE_SELECTION_METRICS else null
    }
}
