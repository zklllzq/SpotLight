package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.remote.ChatMessage
import com.xmankevin.lightspot.data.remote.ChatResponse
import com.xmankevin.lightspot.data.remote.ChatUsage
import com.xmankevin.lightspot.data.remote.Choice
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

import com.xmankevin.lightspot.data.llm.cloud.CloudInferenceTelemetry
import com.xmankevin.lightspot.data.llm.inference.InferenceStageRecorder
class CloudInferenceTelemetryTest {

    private val recorder = InferenceStageRecorder()
    private val coordinator = InferenceTaskCoordinator(stageRecorder = recorder)

    @Test
    fun executeChat_success_recordsStageOrderAndCloudMetrics() = runBlocking {
        val taskId = "cloud-success-task"
        withInferenceContext(taskId) {
            CloudInferenceTelemetry.executeChat(coordinator = coordinator) { "ok" }
        }
        val stages = recorder.drainForTask(taskId)
        assertEquals(CloudInferenceTelemetry.SUCCESS_STAGE_IDS, stages.map { it.stageId })
        val metrics = coordinator.snapshotCloudMetricsForTask(taskId)
        assertNotNull(metrics)
        assertEquals(200, metrics?.httpStatus)
        assertEquals(CloudInferenceTelemetry.CHAT_COMPLETIONS_ENDPOINT, metrics?.apiEndpoint)
        assertTrue((metrics?.firstTokenMs ?: 0L) >= 1L)
        assertTrue((metrics?.streamMs ?: 0L) >= 1L)
        assertTrue((stages.firstOrNull { it.stageId == "stream" }?.durationMs ?: 0L) >= 1L)
    }

    @Test
    fun executeChat_httpException_recordsFailStageAndStatusCode() = runBlocking {
        val taskId = "cloud-http-fail-task"
        val response = Response.error<String>(
            401,
            "unauthorized".toResponseBody("text/plain".toMediaType()),
        )
        try {
            withInferenceContext(taskId) {
                CloudInferenceTelemetry.executeChat(coordinator = coordinator) {
                    throw HttpException(response)
                }
            }
            fail("expected HttpException")
        } catch (_: HttpException) {
            // expected
        }
        val stages = recorder.drainForTask(taskId)
        assertEquals(listOf("auth", "request"), stages.map { it.stageId })
        assertEquals("fail", stages.last().status)
        assertTrue(stages.last().detail.orEmpty().contains("unauthorized"))
        val metrics = coordinator.snapshotCloudMetricsForTask(taskId)
        assertEquals(401, metrics?.httpStatus)
        assertTrue((metrics?.firstTokenMs ?: 0L) >= 1L)
    }

    @Test
    fun clipHttpErrorBody_keepsShortBody_andCapsLongBody() {
        assertEquals("bad json", CloudInferenceTelemetry.clipHttpErrorBody("bad json"))
        val longBody = "x".repeat(CloudInferenceTelemetry.HTTP_ERROR_BODY_LOG_MAX + 8)
        val clipped = CloudInferenceTelemetry.clipHttpErrorBody(longBody)
        assertEquals(CloudInferenceTelemetry.HTTP_ERROR_BODY_LOG_MAX + 1, clipped.length)
        assertTrue(clipped.endsWith("…"))
    }

    @Test
    fun formatHttpFailureDetail_prefersBodyOverBareStatus() {
        assertEquals(
            "HTTP 400 Prompt must contain the word json",
            CloudInferenceTelemetry.formatHttpFailureDetail(
                httpStatus = 400,
                body = "Prompt must contain the word json",
                fallbackMessage = "HTTP 400",
            ),
        )
        assertEquals(
            "HTTP 400",
            CloudInferenceTelemetry.formatHttpFailureDetail(
                httpStatus = 400,
                body = "  ",
                fallbackMessage = "HTTP 400",
            ),
        )
    }

    @Test
    fun recordHttpFailure_setsMetricsWithoutSuccessStages() {
        val taskId = "cloud-http-helper-task"
        CloudInferenceTelemetry.recordHttpFailure(
            coord = coordinator,
            taskId = taskId,
            endpoint = "v1/chat/completions",
            requestStartMs = System.currentTimeMillis(),
            httpStatus = 429,
            detail = "rate limit",
        )
        val stages = recorder.drainForTask(taskId)
        assertEquals(1, stages.size)
        assertEquals("request", stages.single().stageId)
        assertEquals("fail", stages.single().status)
        assertEquals(429, coordinator.snapshotCloudMetricsForTask(taskId)?.httpStatus)
    }

    @Test
    fun executeChat_chatResponseWithUsage_recordsTokenMetrics() = runBlocking {
        val taskId = "cloud-usage-task"
        val response = ChatResponse(
            choices = listOf(Choice(message = ChatMessage(role = "assistant", content = "ok"))),
            usage = ChatUsage(prompt_tokens = 8, completion_tokens = 32, total_tokens = 40),
        )
        withInferenceContext(taskId) {
            CloudInferenceTelemetry.executeChat(coordinator = coordinator) { response }
        }
        val metrics = coordinator.snapshotCloudMetricsForTask(taskId)
        assertEquals(40, metrics?.totalTokens)
        assertNotNull(metrics?.tokensPerSec)
        assertTrue((metrics?.tokensPerSec ?: 0.0) > 0.0)
    }

    @Test
    fun cloudTokenFieldsForHistoryRecord_usesDurationForThroughput() {
        val taskId = "batch-history-tokens"
        coordinator.setCloudTokenMetricsForTask(taskId, totalTokens = 100, tokensPerSec = 5.0)
        val (tokens, tps) = coordinator.cloudTokenFieldsForHistoryRecord(taskId, durationMs = 10_000L)
        assertEquals(100, tokens)
        assertEquals(10.0, tps!!, 0.01)
    }

    @Test
    fun setCloudTokenMetricsForTask_accumulatesTotalTokensAcrossCalls() {
        val taskId = "batch-token-accum"
        coordinator.setCloudTokenMetricsForTask(taskId, totalTokens = 40, tokensPerSec = 10.0)
        coordinator.setCloudTokenMetricsForTask(taskId, totalTokens = 30, tokensPerSec = 15.0)
        val metrics = coordinator.snapshotCloudMetricsForTask(taskId)
        assertEquals(70, metrics?.totalTokens)
    }

    @Test
    fun executeChat_cancellation_isRethrownWithoutFailStage() = runBlocking {
        val taskId = "cloud-cancel-task"
        try {
            withInferenceContext(taskId) {
                CloudInferenceTelemetry.executeChat(coordinator = coordinator) {
                    throw kotlinx.coroutines.CancellationException("user stop")
                }
            }
            fail("expected CancellationException")
        } catch (_: kotlinx.coroutines.CancellationException) {
        }
        val stages = recorder.drainForTask(taskId)
        assertEquals(listOf("auth"), stages.map { it.stageId })
    }

    @Test
    fun executeChat_withoutTaskId_skipsTelemetry() = runBlocking {
        CloudInferenceTelemetry.executeChat(coordinator = coordinator) { "no-context" }
        assertTrue(recorder.drainForTask("missing").isEmpty())
    }
}
