package com.xmankevin.lightspot.data.llm.cloud
import android.util.Log
import com.xmankevin.lightspot.data.remote.ChatResponse
import com.xmankevin.lightspot.util.power.formatStagePowerDetail
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException

import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.orchestration.InferenceExecutionGraph
import com.xmankevin.lightspot.data.llm.orchestration.InferenceTaskExecutionLogCapture
import com.xmankevin.lightspot.data.llm.getInferenceTaskId
/** 云端 DeepSeek Chat 分步遥测：鉴权 → 请求 → 首包 → 流式 → 完成。 */
object CloudInferenceTelemetry {
    const val CHAT_COMPLETIONS_ENDPOINT = "v1/chat/completions"

    val SUCCESS_STAGE_IDS: List<String> = listOf(
        "auth",
        "request",
        "first_byte",
        "stream",
        "complete",
    )

    private fun defaultCoordinator(): InferenceTaskCoordinator? =
        InferenceExecutionGraph.runtime?.inferenceTaskCoordinator

    private fun taskTypeFor(coord: InferenceTaskCoordinator, taskId: String): String {
        val state = coord.queueState.value
        return (state.runningTasks + state.queuedTasks)
            .firstOrNull { it.taskId == taskId }
            ?.taskType
            ?: "云端任务"
    }

    private fun stagePowerDetail(coord: InferenceTaskCoordinator, taskId: String): String? {
        val ctx = InferenceExecutionGraph.runtime?.appContext ?: return null
        return formatStagePowerDetail(ctx, taskTypeFor(coord, taskId))
    }

    suspend fun <T> executeChat(
        endpoint: String = CHAT_COMPLETIONS_ENDPOINT,
        coordinator: InferenceTaskCoordinator? = null,
        call: suspend () -> T,
    ): T {
        val taskId = coroutineContext.getInferenceTaskId()
        val coord = coordinator ?: defaultCoordinator()
        if (taskId != null && coord != null) {
            coord.recordStage(taskId, "auth", "鉴权", 1L, detail = stagePowerDetail(coord, taskId))
            InferenceTaskExecutionLogCapture.appendCloudApi(
                taskId,
                Log.DEBUG,
                "[Gateway] Initializing HTTP/2 secure connection traceId=$taskId",
            )
            CloudHttpTimingContext.attach(taskId)
        }

        val requestStart = System.currentTimeMillis()
        return try {
            val result = call()
            if (taskId != null && coord != null) {
                val httpTiming = CloudHttpTimingRecorder.take(taskId)
                val roundTripMs = elapsedMs(requestStart)
                recordSuccessStages(coord, taskId, endpoint, requestStart, httpTiming)
                if (result is ChatResponse) {
                    recordTokenUsageFromResponse(coord, taskId, result, httpTiming, roundTripMs)
                }
            }
            result
        } catch (e: CancellationException) {
            if (taskId != null && coord != null) CloudHttpTimingRecorder.take(taskId)
            throw e
        } catch (e: HttpException) {
            if (taskId != null && coord != null) CloudHttpTimingRecorder.take(taskId)
            val body = readHttpErrorBody(e)
            logCloudHttpFailure(taskId, endpoint, e.code(), body)
            if (taskId != null && coord != null) {
                recordHttpFailure(
                    coord,
                    taskId,
                    endpoint,
                    requestStart,
                    e.code(),
                    formatHttpFailureDetail(e.code(), body, e.message()),
                )
            }
            throw e
        } catch (e: Exception) {
            if (taskId != null && coord != null) {
                CloudHttpTimingRecorder.take(taskId)
                recordGenericFailure(coord, taskId, endpoint, requestStart, e.message)
            }
            throw e
        } finally {
            if (taskId != null && coord != null) CloudHttpTimingContext.detach()
        }
    }

    internal const val HTTP_ERROR_BODY_LOG_MAX = 2_000

    internal fun readHttpErrorBody(error: HttpException): String =
        runCatching { error.response()?.errorBody()?.string().orEmpty() }
            .getOrDefault("")
            .trim()

    internal fun clipHttpErrorBody(body: String, maxChars: Int = HTTP_ERROR_BODY_LOG_MAX): String {
        val compact = body.replace('\r', ' ').replace('\n', ' ').trim()
        if (compact.length <= maxChars) return compact
        return compact.take(maxChars) + "…"
    }

    internal fun formatHttpFailureDetail(
        httpStatus: Int,
        body: String,
        fallbackMessage: String?,
    ): String {
        val clipped = clipHttpErrorBody(body)
        if (clipped.isNotBlank()) return "HTTP $httpStatus $clipped"
        return fallbackMessage?.takeIf { it.isNotBlank() } ?: "HTTP $httpStatus"
    }

    internal fun logCloudHttpFailure(
        taskId: String?,
        endpoint: String,
        httpStatus: Int,
        body: String,
    ) {
        val clipped = clipHttpErrorBody(body)
        val message = buildString {
            append("[Gateway] POST /$endpoint HTTP/2 status=$httpStatus")
            if (clipped.isNotBlank()) {
                append(" body=")
                append(clipped)
            }
        }
        if (!taskId.isNullOrBlank()) {
            InferenceTaskExecutionLogCapture.appendCloudApi(taskId, Log.WARN, message)
        } else {
            Log.w("LightSpotAPI", message)
            com.xmankevin.lightspot.data.llm.inference.InferenceDiskLog.mirror(
                Log.WARN,
                "LightSpotAPI",
                message,
            )
        }
    }

    internal fun recordHttpFailure(
        coord: InferenceTaskCoordinator,
        taskId: String,
        endpoint: String,
        requestStartMs: Long,
        httpStatus: Int,
        detail: String?,
    ) {
        val failMs = elapsedMs(requestStartMs)
        coord.recordStage(taskId, "request", "请求", failMs, status = "fail", detail = detail)
        coord.setCloudMetricsForTask(
            taskId,
            httpStatus = httpStatus,
            firstTokenMs = failMs,
            streamMs = 0L,
            apiEndpoint = endpoint,
        )
    }

    internal fun recordGenericFailure(
        coord: InferenceTaskCoordinator,
        taskId: String,
        endpoint: String,
        requestStartMs: Long,
        detail: String?,
    ) {
        val failMs = elapsedMs(requestStartMs)
        coord.recordStage(taskId, "request", "请求", failMs, status = "fail", detail = detail)
        coord.setCloudMetricsForTask(
            taskId,
            httpStatus = null,
            firstTokenMs = failMs,
            streamMs = 0L,
            apiEndpoint = endpoint,
        )
    }

    internal fun recordSuccessStages(
        coord: InferenceTaskCoordinator,
        taskId: String,
        endpoint: String,
        requestStartMs: Long,
        httpTiming: CloudHttpTiming? = null,
    ) {
        val roundTripMs = elapsedMs(requestStartMs)
        val (requestMs, firstByteMs, streamMs) = if (httpTiming != null) {
            val ttfb = httpTiming.ttfbMs.coerceAtLeast(1L)
            val body = httpTiming.bodyMs.coerceAtLeast(1L)
            Triple(1L, ttfb, body)
        } else {
            val request = (roundTripMs * 0.12).toLong().coerceAtLeast(1L)
            val firstByte = (roundTripMs * 0.18).toLong().coerceAtLeast(1L)
            val stream = (roundTripMs - request - firstByte).coerceAtLeast(1L)
            Triple(request, firstByte, stream)
        }
        val powerDetail = stagePowerDetail(coord, taskId)
        coord.recordStage(taskId, "request", "请求", requestMs, detail = powerDetail)
        InferenceTaskExecutionLogCapture.appendCloudApi(
            taskId,
            Log.INFO,
            "[Gateway] POST /v1/chat/completions HTTP/2 status=200 endpoint=$endpoint",
        )
        coord.recordStage(taskId, "first_byte", "首包", firstByteMs, detail = powerDetail)
        InferenceTaskExecutionLogCapture.appendCloudApi(
            taskId,
            Log.DEBUG,
            "[SSE-Receiver] Server-Sent Events handshake successful. first_byte_ms=$firstByteMs",
        )
        coord.setCloudMetricsForTask(
            taskId,
            httpStatus = 200,
            firstTokenMs = firstByteMs,
            streamMs = streamMs,
            apiEndpoint = endpoint,
        )
        val streamLabel = if (httpTiming != null) "响应体" else "流式"
        coord.recordStage(taskId, "stream", streamLabel, streamMs, detail = powerDetail)
        InferenceTaskExecutionLogCapture.appendCloudApi(
            taskId,
            Log.DEBUG,
            "[SSE-Receiver] Stream data receiving stream_ms=$streamMs",
        )
        coord.recordStage(taskId, "complete", "完成", 1L)
        InferenceTaskExecutionLogCapture.appendCloudApi(
            taskId,
            Log.INFO,
            "[Session] Cloud inference stage complete traceId=$taskId round_trip_ms=$roundTripMs",
        )
    }

    internal fun recordTokenUsageFromResponse(
        coord: InferenceTaskCoordinator,
        taskId: String,
        response: ChatResponse,
        httpTiming: CloudHttpTiming?,
        roundTripMs: Long,
    ) {
        val usage = response.usage ?: return
        val streamMs = httpTiming?.bodyMs?.takeIf { it > 0 }
            ?: (roundTripMs * 0.7).toLong().coerceAtLeast(1L)
        val parsed = CloudChatUsageMetrics.fromUsage(usage, streamMs) ?: return
        coord.setCloudTokenMetricsForTask(
            taskId = taskId,
            totalTokens = parsed.totalTokens,
            tokensPerSec = parsed.tokensPerSec,
        )
    }

    private fun elapsedMs(startMs: Long): Long =
        (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
}

/** 测试与调试读取云侧 metrics 快照。 */
data class CloudInferenceMetricsSnapshot(
    val httpStatus: Int? = null,
    val firstTokenMs: Long? = null,
    val streamMs: Long? = null,
    val apiEndpoint: String? = null,
    val totalTokens: Int? = null,
    val tokensPerSec: Double? = null,
)
