package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.remote.ChatUsage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

import com.xmankevin.lightspot.data.llm.cloud.CloudChatUsageMetrics
class CloudChatUsageMetricsTest {

    @Test
    fun fromUsage_totalAndCompletion_derivesTpsFromStreamMs() {
        val parsed = CloudChatUsageMetrics.fromUsage(
            ChatUsage(prompt_tokens = 10, completion_tokens = 50, total_tokens = 60),
            streamMs = 2000L,
        )
        assertNotNull(parsed)
        assertEquals(60, parsed!!.totalTokens)
        assertEquals(25.0, parsed.tokensPerSec!!, 0.01)
    }

    @Test
    fun fromUsage_sumPromptCompletion_whenTotalMissing() {
        val parsed = CloudChatUsageMetrics.fromUsage(
            ChatUsage(prompt_tokens = 5, completion_tokens = 15),
            streamMs = 1000L,
        )
        assertEquals(20, parsed?.totalTokens)
        assertEquals(15.0, parsed?.tokensPerSec!!, 0.01)
    }

    @Test
    fun fromUsage_returnsNullWhenNoTokens() {
        assertNull(CloudChatUsageMetrics.fromUsage(ChatUsage(), streamMs = 1000L))
    }
}
