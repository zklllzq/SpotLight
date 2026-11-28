package com.xmankevin.lightspot.util

import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.llm.InferenceBackendLabels
import com.xmankevin.lightspot.data.llm.inference.InferenceStageEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

import com.xmankevin.lightspot.util.power.appendOnDeviceStagePowerDetailIfMissing
import com.xmankevin.lightspot.util.power.estimateEnergyMWhFromStageEvents
import com.xmankevin.lightspot.util.power.parsePowerMwFromStageDetail
import com.xmankevin.lightspot.util.power.readInstantDevicePowerMw
import com.xmankevin.lightspot.util.power.typicalCloudPowerMw
import com.xmankevin.lightspot.util.power.typicalOnDevicePowerMw
@RunWith(RobolectricTestRunner::class)
class DevicePowerSamplingTest {

    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test
    fun estimateEnergyMWhFromStageEvents_integratesExplicitPowerMwPerStage() {
        val stages = listOf(
            InferenceStageEvent("request", "请求", durationMs = 1_000L, detail = "powerMw=3000"),
            InferenceStageEvent("tts_synth_round_1", "TTS 合成", durationMs = 2_000L, detail = "powerMw=2200"),
        )
        val taskType = "播客（单人云端）"
        val modelPipeline = InferenceBackendLabels.HYBRID_BACKEND
        val totalDurationMs = 4_000L
        val energy = estimateEnergyMWhFromStageEvents(
            stageEvents = stages,
            totalDurationMs = totalDurationMs,
            taskType = taskType,
            context = context,
            modelPipeline = modelPipeline,
            backendMode = InferenceBackendLabels.DetailBackendMode.Hybrid,
        )
        val stageEnergy = 3_000.0 * 1_000 / 3_600_000.0 + 2_200.0 * 2_000 / 3_600_000.0
        val remainingMs = totalDurationMs - stages.sumOf { it.durationMs }
        val fallbackMw = (typicalCloudPowerMw(taskType) + typicalOnDevicePowerMw(modelPipeline, taskType)) / 2.0
        val expected = stageEnergy + fallbackMw * remainingMs / 3_600_000.0
        assertEquals(expected, energy, 1e-9)
    }

    @Test
    fun estimateEnergyMWhFromStageEvents_fallsBackTypicalPowerWhenDetailMissing() {
        val stages = listOf(
            InferenceStageEvent("stream", "流式", durationMs = 3_000L),
        )
        val taskType = "AI 速览"
        val energy = estimateEnergyMWhFromStageEvents(
            stageEvents = stages,
            totalDurationMs = 3_000L,
            taskType = taskType,
            context = context,
            modelPipeline = "DeepSeek",
            backendMode = InferenceBackendLabels.DetailBackendMode.PureCloud,
        )
        val expectedMw = readInstantDevicePowerMw(context)?.takeIf { it in 80.0..25_000.0 }
            ?: typicalCloudPowerMw(taskType)
        val expected = expectedMw * 3_000 / 3_600_000.0
        assertEquals(expected, energy, 1e-9)
    }

    @Test
    fun estimateEnergyMWhFromStageEvents_returnsZeroWhenNoStages() {
        val energy = estimateEnergyMWhFromStageEvents(
            stageEvents = emptyList(),
            totalDurationMs = 1_000L,
            taskType = "翻译",
            context = context,
            modelPipeline = null,
            backendMode = InferenceBackendLabels.DetailBackendMode.PureCloud,
        )
        assertEquals(0.0, energy, 0.0)
    }

    @Test
    fun appendOnDeviceStagePowerDetailIfMissing_preservesExistingPowerMw() {
        val existing = "powerMw=1800,encoder=4"
        val merged = appendOnDeviceStagePowerDetailIfMissing(
            context = context,
            taskType = "文章播客",
            modelPipeline = "Main → TTS",
            existingDetail = existing,
        )
        assertEquals(existing, merged)
    }

    @Test
    fun appendOnDeviceStagePowerDetailIfMissing_addsPowerForPodcastRewriteStages() {
        val merged = appendOnDeviceStagePowerDetailIfMissing(
            context = context,
            taskType = "文章播客",
            modelPipeline = "Main → TTS",
            existingDetail = "backend=CPU",
        )
        assertTrue(merged!!.startsWith("powerMw="))
        assertTrue(merged.contains("backend=CPU"))
        assertEquals(2_200.0, parsePowerMwFromStageDetail(merged) ?: 0.0, 0.0)
    }
}
