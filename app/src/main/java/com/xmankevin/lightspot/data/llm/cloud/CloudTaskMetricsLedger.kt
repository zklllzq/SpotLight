package com.xmankevin.lightspot.data.llm.cloud

import java.util.concurrent.ConcurrentHashMap

/** 云侧分步耗时与端点，taskCompleted 时写入 record。 */
internal data class CloudTaskMetrics(
    val httpStatus: Int? = null,
    val firstTokenMs: Long? = null,
    val streamMs: Long? = null,
    val apiEndpoint: String? = null,
    val totalTokens: Int? = null,
    val tokensPerSec: Double? = null,
)

/**
 * L3 记录层：按 taskId 累积云端任务的 HTTP 分步耗时与 Token 用量，供历史落库与吞吐展示读取。
 * 分步字段「后写覆盖前写」；Token 总量多轮请求累加，t/s 取最近一轮。
 */
internal class CloudTaskMetricsLedger {
    private val byTaskId = ConcurrentHashMap<String, CloudTaskMetrics>()

    fun mergeStepMetrics(
        taskId: String,
        httpStatus: Int? = null,
        firstTokenMs: Long? = null,
        streamMs: Long? = null,
        apiEndpoint: String? = null,
    ) {
        byTaskId.merge(taskId, CloudTaskMetrics(httpStatus, firstTokenMs, streamMs, apiEndpoint)) { old, inc ->
            CloudTaskMetrics(
                httpStatus = inc.httpStatus ?: old.httpStatus,
                firstTokenMs = inc.firstTokenMs ?: old.firstTokenMs,
                streamMs = inc.streamMs ?: old.streamMs,
                apiEndpoint = inc.apiEndpoint ?: old.apiEndpoint,
                totalTokens = inc.totalTokens ?: old.totalTokens,
                tokensPerSec = inc.tokensPerSec ?: old.tokensPerSec,
            )
        }
    }

    /** DeepSeek Chat 响应 `usage` 写入任务 metrics，供 taskCompleted 落入历史记录。 */
    fun mergeTokenMetrics(
        taskId: String,
        totalTokens: Int,
        tokensPerSec: Double?,
    ) {
        byTaskId.merge(
            taskId,
            CloudTaskMetrics(totalTokens = totalTokens, tokensPerSec = tokensPerSec),
        ) { old, inc ->
            val mergedTokens = when {
                inc.totalTokens == null -> old.totalTokens
                old.totalTokens == null -> inc.totalTokens
                else -> old.totalTokens + inc.totalTokens
            }
            CloudTaskMetrics(
                httpStatus = old.httpStatus,
                firstTokenMs = old.firstTokenMs,
                streamMs = old.streamMs,
                apiEndpoint = old.apiEndpoint,
                totalTokens = mergedTokens,
                tokensPerSec = inc.tokensPerSec ?: old.tokensPerSec,
            )
        }
    }

    /** 读取尚未 taskCompleted 的云侧 metrics（单测与调试）。 */
    fun snapshot(taskId: String): CloudInferenceMetricsSnapshot? {
        val metrics = byTaskId[taskId] ?: return null
        return CloudInferenceMetricsSnapshot(
            httpStatus = metrics.httpStatus,
            firstTokenMs = metrics.firstTokenMs,
            streamMs = metrics.streamMs,
            apiEndpoint = metrics.apiEndpoint,
            totalTokens = metrics.totalTokens,
            tokensPerSec = metrics.tokensPerSec,
        )
    }

    /**
     * 手动写入推理历史（如批量 AI 速览）时，从云侧 metrics 解析 Token 与展示用吞吐。
     * [durationMs] 为任务墙钟总耗时，用于在有多轮 DeepSeek 请求时推算整体 t/s。
     */
    fun tokenFieldsForHistoryRecord(taskId: String, durationMs: Long): Pair<Int?, Double?> {
        val snap = snapshot(taskId) ?: return null to null
        val totalTokens = snap.totalTokens
        val tokensPerSec = when {
            totalTokens != null && durationMs > 0 -> totalTokens * 1000.0 / durationMs.toDouble()
            else -> snap.tokensPerSec
        }
        return totalTokens to tokensPerSec
    }

    /** 取出并移除（历史落库时与 [remove] 相同清理语义）。 */
    fun take(taskId: String): CloudTaskMetrics? = byTaskId.remove(taskId)

    fun remove(taskId: String) {
        byTaskId.remove(taskId)
    }

    fun pruneExcept(keep: Set<String>) {
        byTaskId.keys.removeIf { it !in keep }
    }
}
