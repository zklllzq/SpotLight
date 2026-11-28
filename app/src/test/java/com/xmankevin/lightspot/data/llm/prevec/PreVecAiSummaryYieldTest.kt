package com.xmankevin.lightspot.data.llm.prevec

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreVecAiSummaryYieldTest {

    @Test
    fun concession_doesNotYieldToCloudSummaryWaitingForLease() {
        assertFalse(
            shouldPreVecYieldToAiSummary(
                includeAiSummary = true,
                onDeviceAiSummaryRunning = false,
            ),
        )
    }

    @Test
    fun concession_yieldsToOnDeviceMapReduce() {
        assertTrue(
            shouldPreVecYieldToAiSummary(
                includeAiSummary = true,
                onDeviceAiSummaryRunning = true,
            ),
        )
    }

    @Test
    fun backgroundGate_doesNotYieldToSummaryEvenIfOnDeviceFlagTrue() {
        assertFalse(
            shouldPreVecYieldToAiSummary(
                includeAiSummary = false,
                onDeviceAiSummaryRunning = true,
            ),
        )
    }

    @Test
    fun yieldPolicy_doesNotReadCloudSummaryQueued() {
        val blockers = locate("app/src/main/java/com/xmankevin/lightspot/data/llm/prevec/PreVecWorkBlockers.kt").readCode()
        assertFalse(blockers.hasCode("cloudSummaryQueued"))
        assertFalse(blockers.hasCode("hasCloudSummaryQueuedForDiagnostics"))
        assertTrue(blockers.hasCode("shouldPreVecYieldToAiSummary"))
    }

    private fun locate(relative: String): java.io.File {
        val candidates = listOf(java.io.File(relative), java.io.File("../$relative"))
        return candidates.firstOrNull { it.isFile } ?: error("找不到 $relative")
    }
}
