package com.xmankevin.lightspot.data.remote

import com.xmankevin.lightspot.data.llm.DeepSeekCloudEngine
import okhttp3.OkHttpClient
import org.junit.Assert.assertTrue
import org.junit.Test

class DeepSeekChatRequestContractTest {

    @Test
    fun `chat request should expose official thinking and json mode fields`() {
        val fieldNames = ChatRequest::class.java.declaredFields.map { it.name }.toSet()

        // DeepSeek 官方 Chat Completions: thinking + response_format
        assertTrue("missing field: thinking", fieldNames.contains("thinking"))
        assertTrue("missing field: response_format", fieldNames.contains("response_format"))
    }

    @Test
    fun `insight cloud client read timeout should be at least 60 seconds`() {
        val field = DeepSeekCloudEngine::class.java.getDeclaredField("insightCloudClient")
        field.isAccessible = true
        val client = field.get(DeepSeekCloudEngine) as OkHttpClient

        assertTrue(
            "insight client read timeout too short: ${client.readTimeoutMillis}ms",
            client.readTimeoutMillis >= 60_000,
        )
    }
}
