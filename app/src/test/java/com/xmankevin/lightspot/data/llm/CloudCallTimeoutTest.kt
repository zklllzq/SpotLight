package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Test

class CloudCallTimeoutTest {
    @Test
    fun everyCloudClient_waitsAtMostSixtySeconds() {
        assertEquals(60_000L, DEEPSEEK_CLOUD_CALL_TIMEOUT_MS)
    }
}
