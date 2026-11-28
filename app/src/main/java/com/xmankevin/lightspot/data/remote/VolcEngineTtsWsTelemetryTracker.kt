package com.xmankevin.lightspot.data.remote

/**
 * 火山播客 WebSocket 单次连接的分阶段计时（建连 → 会话就绪 → 首包 → 流式进度 → 收尾），
 * 把墙钟差值转成 [VolcEngineTtsApi.TelemetryListener] 回调；重试时 [reset]。
 */
internal class VolcEngineTtsWsTelemetryTracker(private val listener: VolcEngineTtsApi.TelemetryListener?) {
    private var connectStartMs = 0L
    private var sessionReadyMs = 0L
    private var firstChunkRecorded = false
    private var streamStartMs = 0L
    private var totalBytes = 0

    fun reset() {
        connectStartMs = 0L
        sessionReadyMs = 0L
        firstChunkRecorded = false
        streamStartMs = 0L
        totalBytes = 0
    }

    fun onOpen() {
        connectStartMs = System.currentTimeMillis()
        listener?.onConnectStart()
    }

    fun onSessionSent() {
        val now = System.currentTimeMillis()
        sessionReadyMs = now
        if (connectStartMs > 0L) {
            listener?.onSessionReady((now - connectStartMs).coerceAtLeast(1L))
        }
    }

    fun onAudioChunk(size: Int) {
        totalBytes += size
        listener?.onStreamingProgress(totalBytes)
        if (!firstChunkRecorded && sessionReadyMs > 0L) {
            firstChunkRecorded = true
            streamStartMs = System.currentTimeMillis()
            listener?.onFirstAudioChunk((streamStartMs - sessionReadyMs).coerceAtLeast(1L), size)
        }
    }

    fun onClosed(roundCount: Int, preRoundAudioBytes: Long, roundAudioSizes: List<Long>) {
        val now = System.currentTimeMillis()
        val streamMs = if (streamStartMs > 0L) (now - streamStartMs).coerceAtLeast(1L) else 0L
        val segments = buildList {
            if (preRoundAudioBytes > 0L) add(preRoundAudioBytes)
            addAll(roundAudioSizes.filter { it > 0L })
        }
        listener?.onComplete(streamMs, totalBytes, roundCount, segments)
    }
}
