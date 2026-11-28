package com.xmankevin.lightspot.data.llm.aisearch

import android.util.Log
import com.xmankevin.lightspot.data.llm.orchestration.InferenceTaskExecutionLogCapture
import kotlin.math.roundToLong

/** 预向量化分块日志 tag：统一前缀，便于与其它预向量化日志按会话关联分析。 */
private const val TAG_PREVEC = "LightSpot/VectorPrecompute"
private const val PREVEC_CHUNK_EVENT_RING_MAX = 180

/** 单个 encode chunk 的遥测事件（写入执行日志 + 环形缓冲）。 */
internal data class PreVecChunkEvent(
    val tsMs: Long,
    val phase: SemanticSearchHelper.PreVecPhase,
    val batchId: String,
    val chunkIndex: Int,
    val totalChunks: Int,
    val chunkSize: Int,
    val durationMs: Long,
    val interactiveProtected: Boolean,
)

/**
 * 预向量化 chunk 遥测环：按 batchId 取出分块耗时还原推理历史时间轴，按时间窗汇总近期分块负载。
 * 线程安全（内部锁）；不参与 encode 决策。
 */
internal class SemanticPreVecChunkTelemetry {
    private val preVecChunkEvents = ArrayDeque<PreVecChunkEvent>(PREVEC_CHUNK_EVENT_RING_MAX)
    private val preVecChunkEventsLock = Any()

    fun record(event: PreVecChunkEvent) {
        InferenceTaskExecutionLogCapture.append(
            event.batchId,
            android.util.Log.DEBUG,
            "SemanticPreVec",
            "phase=${event.phase} chunk=${event.chunkIndex}/${event.totalChunks} " +
                "size=${event.chunkSize} durationMs=${event.durationMs} interactive=${event.interactiveProtected}",
        )
        synchronized(preVecChunkEventsLock) {
            preVecChunkEvents.addLast(event)
            while (preVecChunkEvents.size > PREVEC_CHUNK_EVENT_RING_MAX) {
                preVecChunkEvents.removeFirst()
            }
        }
        Log.i(
            TAG_PREVEC,
            "event=chunk phase=${event.phase.name.lowercase()} batchId=${event.batchId} " +
                "chunkIndex=${event.chunkIndex}/${event.totalChunks} chunkSize=${event.chunkSize} " +
                "chunkMs=${event.durationMs} uiProtected=${event.interactiveProtected}"
        )
    }

    /** 取出并移除指定 [batchId] 的分块事件。 */
    fun drainChunkTimingsForBatch(batchId: String): List<SemanticSearchHelper.PreVecChunkTiming> {
        if (batchId.isBlank()) return emptyList()
        val drained = synchronized(preVecChunkEventsLock) {
            val matched = preVecChunkEvents.filter { it.batchId == batchId }
            preVecChunkEvents.removeAll { it.batchId == batchId }
            matched
        }
        return drained
            .sortedBy { it.chunkIndex }
            .map {
                SemanticSearchHelper.PreVecChunkTiming(
                    chunkIndex = it.chunkIndex,
                    totalChunks = it.totalChunks,
                    chunkSize = it.chunkSize,
                    durationMs = it.durationMs,
                    phase = it.phase,
                )
            }
    }

    fun snapshotRecentPreVecChunkSummary(windowMs: Long, nowMs: Long): SemanticSearchHelper.RecentPreVecChunkSummary {
        val safeWindow = windowMs.coerceAtLeast(0L)
        val fromTs = nowMs - safeWindow
        val events = synchronized(preVecChunkEventsLock) {
            preVecChunkEvents.filter { it.tsMs >= fromTs }
        }
        if (events.isEmpty()) {
            return SemanticSearchHelper.RecentPreVecChunkSummary(
                chunks = 0,
                stdChunks = 0,
                enhChunks = 0,
                totalMs = 0L,
                maxMs = 0L,
                avgMs = 0L,
            )
        }
        val totalMs = events.sumOf { it.durationMs }
        val maxMs = events.maxOf { it.durationMs }
        val avgMs = (totalMs.toDouble() / events.size.toDouble()).roundToLong()
        val stdChunks = events.count { it.phase == SemanticSearchHelper.PreVecPhase.STANDARD }
        val enhChunks = events.size - stdChunks
        return SemanticSearchHelper.RecentPreVecChunkSummary(
            chunks = events.size,
            stdChunks = stdChunks,
            enhChunks = enhChunks,
            totalMs = totalMs,
            maxMs = maxMs,
            avgMs = avgMs,
        )
    }
}
