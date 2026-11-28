package com.xmankevin.lightspot.data.llm.inference
import com.xmankevin.lightspot.data.remote.VolcEngineTtsApi

import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.orchestration.InferenceTaskExecutionLogCapture
/**
 * 将火山 WebSocket TTS 分阶段回调写入 [InferenceTaskCoordinator.recordStage]，
 * stageId 与 [InferenceStageEventMerge.mergeCloudStageEvents] 对齐。
 */
object VolcEngineTtsTelemetryBridge {

    fun listener(coordinator: InferenceTaskCoordinator, taskId: String): VolcEngineTtsApi.TelemetryListener {
        var trackedConnectMs = 0L
        var trackedWaitMs = 0L
        var firstChunkRecorded = false
        var totalBytes = 0
        return object : VolcEngineTtsApi.TelemetryListener {
            override fun onConnectStart() = Unit

            override fun onSessionReady(connectMs: Long) {
                trackedConnectMs = connectMs.coerceAtLeast(1L)
                coordinator.recordStage(taskId, "auth", "WebSocket 建连", trackedConnectMs)
            }

            override fun onFirstAudioChunk(waitMs: Long, chunkBytes: Int) {
                if (firstChunkRecorded) return
                firstChunkRecorded = true
                trackedWaitMs = waitMs.coerceAtLeast(1L)
                coordinator.recordStage(taskId, "request", "等待首包", trackedWaitMs)
                coordinator.recordStage(
                    taskId,
                    "first_byte",
                    "首包音频",
                    1L,
                    detail = "bytes=$chunkBytes",
                )
            }

            override fun onStreamingProgress(totalAudioBytes: Int) {
                totalBytes = totalAudioBytes
            }

            override fun onComplete(
                streamMs: Long,
                totalAudioBytes: Int,
                roundCount: Int,
                audioSegmentBytes: List<Long>,
            ) {
                totalBytes = totalAudioBytes
                val firstTokenMs = (trackedConnectMs + trackedWaitMs).coerceAtLeast(1L)
                coordinator.setCloudMetricsForTask(
                    taskId,
                    httpStatus = 200,
                    firstTokenMs = firstTokenMs,
                    streamMs = streamMs.takeIf { it > 0L },
                    apiEndpoint = "volc.podcast_tts",
                )
                if (streamMs > 0L) {
                    coordinator.recordStage(
                        taskId,
                        "stream",
                        "流式音频",
                        streamMs.coerceAtLeast(1L),
                        detail = "bytes=$totalBytes,rounds=$roundCount",
                    )
                }
                coordinator.recordStage(taskId, "complete", "完成", 1L)
                InferenceTaskExecutionLogCapture.append(
                    taskId,
                    android.util.Log.INFO,
                    "VolcTts",
                    "complete bytes=$totalBytes rounds=$roundCount streamMs=$streamMs firstTokenMs=$firstTokenMs segments=${audioSegmentBytes.size}",
                )
            }
        }
    }
}
