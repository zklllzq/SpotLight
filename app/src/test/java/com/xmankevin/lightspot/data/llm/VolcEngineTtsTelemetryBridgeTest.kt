package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.inference.InferenceStageRecorder
import com.xmankevin.lightspot.data.llm.inference.VolcEngineTtsTelemetryBridge
class VolcEngineTtsTelemetryBridgeTest {

    @Test
    fun listener_recordsConnectFirstByteStreamAndComplete() {
        val recorder = InferenceStageRecorder()
        val coordinator = InferenceTaskCoordinator(stageRecorder = recorder)
        val taskId = "volc-tts-task"
        val listener = VolcEngineTtsTelemetryBridge.listener(coordinator, taskId)
        listener.onConnectStart()
        listener.onSessionReady(50L)
        listener.onFirstAudioChunk(120L, 512)
        listener.onStreamingProgress(2048)
        listener.onComplete(800L, 4096, 2, listOf(512L, 2048L, 1536L))
        val stages = recorder.drainForTask(taskId)
        assertEquals(
            listOf("auth", "request", "first_byte", "stream", "complete"),
            stages.map { it.stageId },
        )
        assertTrue(stages.any { it.stageId == "stream" && it.durationMs == 800L })
        val metrics = coordinator.snapshotCloudMetricsForTask(taskId)
        assertNotNull(metrics)
        assertEquals(170L, metrics?.firstTokenMs)
        assertEquals(800L, metrics?.streamMs)
    }
}
