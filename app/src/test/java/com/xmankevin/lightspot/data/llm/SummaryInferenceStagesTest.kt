package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Test

import com.xmankevin.lightspot.data.llm.inference.InferenceStageEvent
import com.xmankevin.lightspot.data.llm.summary.SummaryInferenceStages
class SummaryInferenceStagesTest {

    @Test
    fun decoratePhase_keepsSourceSelectionPhase() {
        assertEquals("选材中", SummaryInferenceStages.decoratePhase("选材中", "Main"))
        assertEquals("选材", SummaryInferenceStages.decoratePhase("选材", "Main"))
    }

    @Test
    fun decoratePhase_keepsGenerationPhase() {
        assertEquals("生成中", SummaryInferenceStages.decoratePhase("生成中", "Main"))
        assertEquals("请求中", SummaryInferenceStages.decoratePhase("请求中", "DeepSeek V4 Pro"))
        assertEquals("准备中", SummaryInferenceStages.decoratePhase("准备中", "Main"))
    }

    @Test
    fun phaseForMain_showsEmbeddingArrowMainModel() {
        assertEquals("Embedding → Main", SummaryInferenceStages.phaseForMain("Main"))
        assertEquals("Embedding → DeepSeek V4 Pro", SummaryInferenceStages.phaseForMain("DeepSeek V4 Pro"))
    }

    @Test
    fun resolveEmbeddingBackendDisplayLabel_fromStageDetail() {
        val events = listOf(
            InferenceStageEvent(
                stageId = SummaryInferenceStages.STAGE_EMBED_ENCODE,
                label = SummaryInferenceStages.LABEL_EMBED_ENCODE,
                durationMs = 10L,
                detail = "${SummaryInferenceStages.EMBEDDING_BACKEND_DETAIL_PREFIX}mnn_opencl",
            ),
        )
        assertEquals("GPU (OpenCL)", SummaryInferenceStages.resolveEmbeddingBackendDisplayLabel(events))
    }

    @Test
    fun resolveEmbeddingBackendDisplayLabel_afterPodcastPowerDetailPrefix() {
        val events = listOf(
            InferenceStageEvent(
                stageId = SummaryInferenceStages.STAGE_EMBED_KNN,
                label = SummaryInferenceStages.LABEL_EMBED_KNN,
                durationMs = 5L,
                detail = "powerMw=2200;${SummaryInferenceStages.EMBEDDING_BACKEND_DETAIL_PREFIX}mnn_cpu;" +
                    "${SummaryInferenceStages.EMBEDDING_MODE_DETAIL_PREFIX}auto",
            ),
        )
        assertEquals("CPU", SummaryInferenceStages.resolveEmbeddingBackendDisplayLabel(events))
    }

    @Test
    fun resolveEmbeddingBackendMetricsRow_keywordOnlySourceSelection() {
        val events = listOf(
            InferenceStageEvent(
                stageId = SummaryInferenceStages.STAGE_SOURCE_SELECTION,
                label = SummaryInferenceStages.LABEL_SOURCE_SELECTION,
                durationMs = 8L,
            ),
        )
        assertEquals(
            SummaryInferenceStages.KEYWORD_ONLY_SOURCE_SELECTION_METRICS,
            SummaryInferenceStages.resolveEmbeddingBackendMetricsRow(events),
        )
    }

    @Test
    fun resolveEmbeddingBackendMetricsRow_noSourceSelection_returnsNull() {
        assertEquals(null, SummaryInferenceStages.resolveEmbeddingBackendMetricsRow(emptyList()))
        assertEquals(
            null,
            SummaryInferenceStages.resolveEmbeddingBackendMetricsRow(
                listOf(InferenceStageEvent("prefill", "Prefill", durationMs = 10L)),
            ),
        )
    }
}
