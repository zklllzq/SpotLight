package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.data.remote.CloudPipelineLabel
import com.xmankevin.lightspot.data.remote.DeepSeekModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.inference.InferenceStageEvent
class InferenceBackendLabelsTest {

    @Test
    fun isHybridBackend_matchesCloudPlusOnDevice() {
        assertTrue(InferenceBackendLabels.isHybridBackend("云端+端侧"))
        assertTrue(InferenceBackendLabels.isHybridBackend("端侧+云端"))
    }

    @Test
    fun isPureCloudBackend_excludesHybrid() {
        assertTrue(InferenceBackendLabels.isPureCloudBackend("云端"))
        assertFalse(InferenceBackendLabels.isPureCloudBackend(InferenceBackendLabels.HYBRID_BACKEND))
    }

    @Test
    fun cardBackendLabel_hybridIgnoresCloudModelPipeline() {
        assertEquals(
            InferenceBackendLabels.HYBRID_BACKEND,
            InferenceBackendLabels.cardBackendLabel(
                InferenceBackendLabels.HYBRID_BACKEND,
                "云端",
            ),
        )
    }

    @Test
    fun cardBackendLabel_nonHybridPrefersModelPipeline() {
        assertEquals("CPU", InferenceBackendLabels.cardBackendLabel("端侧", "CPU"))
        assertEquals("云端", InferenceBackendLabels.cardBackendLabel("云端", null))
    }

    @Test
    fun needsStaleHybridModelPipelineFix_detectsHybridBackendWithCloudPipeline() {
        assertTrue(
            InferenceBackendLabels.needsStaleHybridModelPipelineFix(
                InferenceBackendLabels.HYBRID_BACKEND,
                "云端",
            ),
        )
        assertTrue(
            InferenceBackendLabels.needsStaleHybridModelPipelineFix(
                "端侧+云端",
                "云端",
            ),
        )
    }

    @Test
    fun needsStaleHybridModelPipelineFix_skipsAlreadyFixedOrNonHybrid() {
        assertFalse(
            InferenceBackendLabels.needsStaleHybridModelPipelineFix(
                InferenceBackendLabels.HYBRID_BACKEND,
                InferenceBackendLabels.HYBRID_BACKEND,
            ),
        )
        assertFalse(
            InferenceBackendLabels.needsStaleHybridModelPipelineFix(
                "云端",
                "云端",
            ),
        )
        assertFalse(
            InferenceBackendLabels.needsStaleHybridModelPipelineFix(
                InferenceBackendLabels.HYBRID_BACKEND,
                null,
            ),
        )
        assertFalse(
            InferenceBackendLabels.needsStaleHybridModelPipelineFix(
                InferenceBackendLabels.HYBRID_BACKEND,
                "DeepSeek → 系统 TTS",
            ),
        )
    }

    @Test
    fun needsStaleHybridBackendFix_detectsCloudBackendWithSystemTtsPipeline() {
        val record = InferenceTaskRecord(
            taskId = "hybrid_old",
            taskType = "播客（单人云端）",
            backend = "云端",
            articleTitle = "t",
            articleLink = null,
            completedAt = 1L,
            durationMs = 3000L,
            success = true,
            pipelineDescription = CloudPipelineLabel.podcastCloudDeepSeekAndSystemTts(DeepSeekModel.DISPLAY_V4_PRO),
            modelPipeline = "云端",
        )
        assertTrue(InferenceBackendLabels.needsStaleHybridBackendFix(record))
    }

    @Test
    fun needsStaleHybridBackendFix_detectsCloudBackendWithTtsAndCloudStages() {
        val record = InferenceTaskRecord(
            taskId = "hybrid_stages",
            taskType = "播客（双人对话）",
            backend = "云端",
            articleTitle = null,
            articleLink = null,
            completedAt = 1L,
            durationMs = 4000L,
            success = true,
            stageEvents = listOf(
                InferenceStageEvent("request", "请求", durationMs = 200L),
                InferenceStageEvent("tts_synth_round_1", "TTS 合成", durationMs = 300L),
            ),
        )
        assertTrue(InferenceBackendLabels.needsStaleHybridBackendFix(record))
    }

    @Test
    fun needsStaleHybridBackendFix_skipsPureCloudVolcPodcast() {
        val record = InferenceTaskRecord(
            taskId = "cloud_only",
            taskType = "播客（单人云端）",
            backend = "云端",
            articleTitle = null,
            articleLink = null,
            completedAt = 1L,
            durationMs = 2000L,
            success = true,
            pipelineDescription = CloudPipelineLabel.VOLCENGINE_DISPLAY,
            stageEvents = listOf(
                InferenceStageEvent("request", "请求", durationMs = 200L),
                InferenceStageEvent("stream", "流式", durationMs = 800L),
            ),
        )
        assertFalse(InferenceBackendLabels.needsStaleHybridBackendFix(record))
    }

    @Test
    fun interruptedTaskBackendLabel_mapsOnDeviceQueueSlots() {
        assertEquals("端侧", InferenceBackendLabels.interruptedTaskBackendLabel(ModelSlot.SUMMARY))
        assertEquals("Embedding", InferenceBackendLabels.interruptedTaskBackendLabel(ModelSlot.EMBED))
        assertEquals("端侧", InferenceBackendLabels.interruptedTaskBackendLabel(ModelSlot.TTS))
    }

    @Test
    fun backendIconKind_matchesTaskCardIcons() {
        assertEquals(
            InferenceBackendLabels.BackendIconKind.Cloud,
            InferenceBackendLabels.backendIconKind("云端"),
        )
        assertEquals(
            InferenceBackendLabels.BackendIconKind.CloudSync,
            InferenceBackendLabels.backendIconKind("云端+端侧"),
        )
        assertEquals(
            InferenceBackendLabels.BackendIconKind.Memory,
            InferenceBackendLabels.backendIconKind("QNN NPU"),
        )
        assertEquals(
            InferenceBackendLabels.BackendIconKind.Speed,
            InferenceBackendLabels.backendIconKind("GPU (OpenCL)"),
        )
        assertEquals(
            InferenceBackendLabels.BackendIconKind.DeveloperBoard,
            InferenceBackendLabels.backendIconKind("CPU"),
        )
        assertEquals(
            "端侧模型名含 DeepSeek 不得画成云朵",
            InferenceBackendLabels.BackendIconKind.Memory,
            InferenceBackendLabels.backendIconKind("DeepSeek-R1 端侧"),
        )
        assertEquals(
            InferenceBackendLabels.BackendIconKind.Memory,
            InferenceBackendLabels.backendIconKind("DeepSeek-R1"),
        )
        assertEquals(
            InferenceBackendLabels.BackendIconKind.Cloud,
            InferenceBackendLabels.backendIconKind("DeepSeek 云端"),
        )
    }

}
