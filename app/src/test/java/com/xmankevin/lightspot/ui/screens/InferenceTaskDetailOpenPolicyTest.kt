package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InferenceTaskDetailOpenPolicyTest {

    private fun record(id: String) = InferenceTaskRecord(
        taskId = id,
        taskType = "翻译",
        backend = "端侧",
        articleTitle = "t",
        articleLink = null,
        completedAt = 1L,
        durationMs = 1L,
    )

    @Test
    fun firstFrameBeforeHistoryEmission_doesNotPop() {
        assertFalse(
            InferenceTaskDetailOpenPolicy.shouldPopMissingRecord(
                presentedOnEnter = false,
                historyEmissionReceived = false,
                recordFound = false,
                hasNonEmptyHistorySnapshot = false,
            ),
        )
    }

    @Test
    fun emptyEmissionWithoutCache_doesNotPop() {
        assertFalse(
            InferenceTaskDetailOpenPolicy.shouldPopMissingRecord(
                presentedOnEnter = false,
                historyEmissionReceived = true,
                recordFound = false,
                hasNonEmptyHistorySnapshot = false,
            ),
        )
    }

    @Test
    fun nonEmptyHistoryStillMissing_pops() {
        assertTrue(
            InferenceTaskDetailOpenPolicy.shouldPopMissingRecord(
                presentedOnEnter = false,
                historyEmissionReceived = true,
                recordFound = false,
                hasNonEmptyHistorySnapshot = true,
            ),
        )
    }

    @Test
    fun recordFound_neverPops() {
        assertFalse(
            InferenceTaskDetailOpenPolicy.shouldPopMissingRecord(
                presentedOnEnter = false,
                historyEmissionReceived = true,
                recordFound = true,
                hasNonEmptyHistorySnapshot = true,
            ),
        )
    }

    @Test
    fun presentedOnEnterWaitingBootstrap_doesNotPop() {
        assertFalse(
            InferenceTaskDetailOpenPolicy.shouldPopMissingRecord(
                presentedOnEnter = true,
                historyEmissionReceived = false,
                recordFound = false,
                hasNonEmptyHistorySnapshot = false,
            ),
        )
    }

    @Test
    fun resolveHistory_prefersNonEmptyFlow() {
        val flow = listOf(record("a"))
        val holder = listOf(record("b"))
        assertEquals(flow, InferenceTaskDetailOpenPolicy.resolveHistoryRecords(flow, holder))
    }

    @Test
    fun resolveHistory_emptyFlowKeepsHolder() {
        val holder = listOf(record("seed"))
        assertEquals(
            holder,
            InferenceTaskDetailOpenPolicy.resolveHistoryRecords(emptyList(), holder),
        )
    }

    @Test
    fun resolveHistory_nullFlowUsesHolder() {
        val holder = listOf(record("seed"))
        assertEquals(
            holder,
            InferenceTaskDetailOpenPolicy.resolveHistoryRecords(null, holder),
        )
    }
}
