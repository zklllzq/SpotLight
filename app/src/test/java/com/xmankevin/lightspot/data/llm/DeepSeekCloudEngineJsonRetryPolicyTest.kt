package com.xmankevin.lightspot.data.llm

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeepSeekCloudEngineJsonRetryPolicyTest {

    @Test
    fun `should retry when finish reason is length on first attempt`() {
        assertTrue(DeepSeekCloudEngine.shouldRetryJsonTaskForLength("length", attempt = 0))
    }

    @Test
    fun `should not retry when finish reason is not length`() {
        assertFalse(DeepSeekCloudEngine.shouldRetryJsonTaskForLength("stop", attempt = 0))
    }

    @Test
    fun `should not retry on second attempt even with length`() {
        assertFalse(DeepSeekCloudEngine.shouldRetryJsonTaskForLength("length", attempt = 1))
    }

    @Test
    fun `retry max tokens should increase with cap`() {
        assertEquals(576, DeepSeekCloudEngine.bumpJsonRetryMaxTokens(384, 576))
        assertEquals(768, DeepSeekCloudEngine.bumpJsonRetryMaxTokens(512, 768))
        assertEquals(500, DeepSeekCloudEngine.bumpJsonRetryMaxTokens(400, 500))
    }

    @Test
    fun `json trace id should follow inference context task id`() = runBlocking {
        val traceId = withInferenceContext("task_trace_123") {
            DeepSeekCloudEngine.currentJsonTaskTraceId()
        }
        assertEquals("task_trace_123", traceId)
    }

    @Test
    fun `json task log line should include trace id and article link hash`() = runBlocking {
        val line = withInferenceContext("task_trace_e2e_001") {
            val traceId = DeepSeekCloudEngine.currentJsonTaskTraceId()
            val linkHash = DeepSeekCloudEngine.hashArticleLink("https://example.com/articles/abc")
            DeepSeekCloudEngine.buildJsonTaskLogLine(
                task = "article_insight_json",
                traceId = traceId,
                articleLinkHash = linkHash,
                stage = "json_parse",
                model = "deepseek-v4-pro",
                finishReason = "length",
                responseLength = 321,
                message = "invalid json object",
            )
        }
        assertTrue(line.contains("trace_id=task_trace_e2e_001"))
        assertTrue(line.contains("article_link_hash="))
        assertFalse(line.contains("article_link_hash=na"))
    }
}
