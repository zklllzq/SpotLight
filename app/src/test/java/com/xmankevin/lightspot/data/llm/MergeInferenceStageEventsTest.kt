package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.engine.OpenClChunkCompileMetrics
import com.xmankevin.lightspot.data.llm.inference.InferenceStageEvent
import com.xmankevin.lightspot.data.llm.inference.MnnContextMetrics
import com.xmankevin.lightspot.data.llm.inference.mergeInferenceStageEvents
import com.xmankevin.lightspot.data.llm.inference.shouldCaptureOnDeviceMnnMetrics
import com.xmankevin.lightspot.data.llm.summary.SummaryInferenceStages
class MergeInferenceStageEventsTest {

    @Test
    fun mergesInfrastructureWithMnnDerivedExecutionWhenRecorderOnlyHasLoadModel() {
        val recorded = listOf(
            InferenceStageEvent(
                stageId = "load_model",
                label = "加载模型",
                durationMs = 1200L,
            ),
            InferenceStageEvent(
                stageId = "load_cache",
                label = "模型已驻留",
                durationMs = 1L,
                status = "skipped",
            ),
        )
        val merged = mergeInferenceStageEvents(
            recorded = recorded,
            mnnMetrics = MnnContextMetrics(
                totalTokens = 100,
                tokensPerSec = 10.0,
                prefillUs = 800_000L,
                decodeUs = 2_400_000L,
                sampleUs = null,
                promptLen = 50,
                genSeqLen = 50,
                hardwareBackend = "CPU",
            ),
        )
        assertNotNull(merged)
        val labels = merged!!.map { it.label }
        assertTrue(labels.contains("加载模型"))
        assertTrue(labels.contains("Prefill"))
        assertTrue(labels.contains("Decode"))
    }

    @Test
    fun prefersRecorderExecutionStagesOverDerived() {
        val recorded = listOf(
            InferenceStageEvent(stageId = "prefill", label = "预填充", durationMs = 50L),
            InferenceStageEvent(stageId = "decode", label = "解码", durationMs = 200L),
        )
        val merged = mergeInferenceStageEvents(
            recorded = recorded,
            mnnMetrics = MnnContextMetrics(
                totalTokens = 1,
                tokensPerSec = 1.0,
                prefillUs = 1L,
                decodeUs = 1L,
                sampleUs = null,
                promptLen = 1,
                genSeqLen = 1,
                hardwareBackend = "CPU",
            ),
        )
        assertEquals(listOf("预填充", "解码"), merged!!.map { it.label })
    }

    @Test
    fun attachesStagePowerDetailToRewriteStagesForPodcast() {
        val recorded = listOf(
            InferenceStageEvent(
                stageId = "load_model",
                label = "加载模型",
                durationMs = 900L,
            ),
        )
        val merged = mergeInferenceStageEvents(
            recorded = recorded,
            mnnMetrics = MnnContextMetrics(
                totalTokens = 80,
                tokensPerSec = 8.0,
                prefillUs = 500_000L,
                decodeUs = 1_500_000L,
                sampleUs = null,
                promptLen = 40,
                genSeqLen = 40,
                hardwareBackend = "CPU",
            ),
            stagePowerDetail = "powerMw=2200",
        )
        assertNotNull(merged)
        merged!!.forEach { stage ->
            if (stage.status == "skipped") return@forEach
            assertTrue(
                "stage ${stage.stageId} should carry powerMw",
                stage.detail?.contains("powerMw=2200") == true,
            )
        }
    }

    @Test
    fun openClCompileRecordedStages_doNotDerivePrefillDecodeFromLeftoverMnn() {
        val recorded = listOf(
            InferenceStageEvent("load_model", "加载模型中", durationMs = 800L),
            InferenceStageEvent(OpenClChunkCompileMetrics.STAGE_CLEAR, "清理旧缓存", durationMs = 20L),
            InferenceStageEvent(OpenClChunkCompileMetrics.chunkStageId(1), "编译 size=1", durationMs = 400L),
            InferenceStageEvent(OpenClChunkCompileMetrics.STAGE_FLUSH, "写盘缓存", durationMs = 200L),
        )
        val merged = mergeInferenceStageEvents(
            recorded = recorded,
            mnnMetrics = MnnContextMetrics(
                totalTokens = 32,
                tokensPerSec = 10.0,
                prefillUs = 800_000L,
                decodeUs = 2_400_000L,
                sampleUs = null,
                promptLen = 16,
                genSeqLen = 32,
                hardwareBackend = "opencl",
            ),
        )
        assertNotNull(merged)
        assertTrue(merged!!.none { it.stageId == "prefill" || it.stageId == "decode" })
        assertEquals("加载模型中", merged.first { it.stageId == "load_model" }.label)
        assertTrue(merged.any { it.stageId == OpenClChunkCompileMetrics.chunkStageId(1) })
    }

    @Test
    fun hybridBackendShouldCaptureOnDeviceMnnMetrics() {
        assertTrue(shouldCaptureOnDeviceMnnMetrics("端侧"))
        assertTrue(shouldCaptureOnDeviceMnnMetrics("云端+端侧"))
        assertTrue(shouldCaptureOnDeviceMnnMetrics("端侧+云端"))
        assertTrue(!shouldCaptureOnDeviceMnnMetrics("云端"))
    }

    @Test
    fun podcastPowerDetailMerge_preservesEmbeddingBackendForMetricsPanel() {
        val recorded = listOf(
            InferenceStageEvent(
                stageId = SummaryInferenceStages.STAGE_EMBED_ENCODE,
                label = SummaryInferenceStages.LABEL_EMBED_ENCODE,
                durationMs = 12L,
                detail = SummaryInferenceStages.embeddingSelectionStageDetail("mnn_opencl", "auto"),
            ),
        )
        val merged = mergeInferenceStageEvents(
            recorded = recorded,
            mnnMetrics = MnnContextMetrics(
                totalTokens = null,
                tokensPerSec = null,
                prefillUs = null,
                decodeUs = null,
                sampleUs = null,
                promptLen = null,
                genSeqLen = null,
                hardwareBackend = null,
            ),
            stagePowerDetail = "powerMw=2200",
        )
        assertEquals(
            "GPU (OpenCL)",
            SummaryInferenceStages.resolveEmbeddingBackendMetricsRow(merged),
        )
    }
}
