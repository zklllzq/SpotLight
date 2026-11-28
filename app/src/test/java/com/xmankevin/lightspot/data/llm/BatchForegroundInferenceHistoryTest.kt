package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.orchestration.BatchForegroundInferenceHistory
import com.xmankevin.lightspot.data.llm.orchestration.BatchForegroundTerminalOutcome
class BatchForegroundInferenceHistoryTest {

    @Test
    fun shouldWriteHistory_requiresAtLeastOneProcessedItem() {
        assertFalse(BatchForegroundInferenceHistory.shouldWriteHistory(0))
        assertTrue(BatchForegroundInferenceHistory.shouldWriteHistory(1))
    }

    @Test
    fun recordSuccessFlags_marksCancelledPartialAsPartialSuccess() {
        assertEquals(true to false, BatchForegroundInferenceHistory.recordSuccessFlags(BatchForegroundTerminalOutcome.Completed))
        assertEquals(
            true to true,
            BatchForegroundInferenceHistory.recordSuccessFlags(BatchForegroundTerminalOutcome.CancelledWithProgress),
        )
        assertEquals(
            true to true,
            BatchForegroundInferenceHistory.recordSuccessFlags(BatchForegroundTerminalOutcome.FailedWithProgress),
        )
    }

    @Test
    fun shouldWriteBatchHistory_insightCompletedRequiresSuccess() {
        val stats = BatchWorkStats(
            durationMs = 100L,
            processedItemCount = 28,
            executedSuccessCount = 0,
        )
        assertFalse(
            BatchForegroundInferenceHistory.shouldWriteBatchHistory(
                stats = stats,
                outcome = BatchForegroundTerminalOutcome.Completed,
                taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
            ),
        )
        assertTrue(
            BatchForegroundInferenceHistory.shouldWriteBatchHistory(
                stats = stats.copy(executedSuccessCount = 1),
                outcome = BatchForegroundTerminalOutcome.Completed,
                taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
            ),
        )
    }

    @Test
    fun shouldWriteBatchHistory_triageCompletedAllowsProcessedOnly() {
        val stats = BatchWorkStats(durationMs = 100L, processedItemCount = 145)
        assertTrue(
            BatchForegroundInferenceHistory.shouldWriteBatchHistory(
                stats = stats,
                outcome = BatchForegroundTerminalOutcome.Completed,
                taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
            ),
        )
    }
}
