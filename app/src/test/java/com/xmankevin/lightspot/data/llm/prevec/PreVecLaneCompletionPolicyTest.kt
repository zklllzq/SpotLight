package com.xmankevin.lightspot.data.llm.prevec

import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationStatus
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreVecLaneCompletionPolicyTest {

    @Test
    fun shouldTreatStandardLanePendingZeroAsComplete_whenNoWorkQueued() {
        assertTrue(
            shouldTreatStandardLanePendingZeroAsComplete(
                totalCount = 0,
                executedCount = 0,
                batchProcessedThisRun = 0,
            ),
        )
    }

    @Test
    fun shouldTreatStandardLanePendingZeroAsComplete_whenExecutedReachedTotal() {
        assertTrue(
            shouldTreatStandardLanePendingZeroAsComplete(
                totalCount = 10,
                executedCount = 10,
                batchProcessedThisRun = 0,
            ),
        )
    }

    @Test
    fun shouldTreatStandardLanePendingZeroAsComplete_whenRunMadeProgress() {
        assertTrue(
            shouldTreatStandardLanePendingZeroAsComplete(
                totalCount = 10,
                executedCount = 0,
                batchProcessedThisRun = 1,
            ),
        )
    }

    @Test
    fun shouldTreatStandardLanePendingZeroAsComplete_falseWhenStuckAtZeroProgress() {
        assertFalse(
            shouldTreatStandardLanePendingZeroAsComplete(
                totalCount = 50,
                executedCount = 0,
                batchProcessedThisRun = 0,
            ),
        )
    }

    @Test
    fun shouldMarkFailedOnNullBatchExit_falseWhenDeferPaused() {
        assertFalse(
            shouldMarkFailedOnNullBatchExit(
                batchProcessedThisRun = 0,
                executedCount = 0,
                deferPaused = true,
            ),
        )
    }

    @Test
    fun shouldMarkFailedOnNullBatchExit_onlyWhenNoProgressEver() {
        assertTrue(shouldMarkFailedOnNullBatchExit(batchProcessedThisRun = 0, executedCount = 0))
        assertFalse(shouldMarkFailedOnNullBatchExit(batchProcessedThisRun = 1, executedCount = 0))
        assertFalse(shouldMarkFailedOnNullBatchExit(batchProcessedThisRun = 0, executedCount = 3))
    }

    @Test
    fun shouldCompletePreVectorizationLaneAfterBatch_trueWhenRunningProgressReachedTotal() {
        assertTrue(
            shouldCompletePreVectorizationLaneAfterBatch(
                status = BackgroundPreVectorizationStatus.Running,
                totalCount = 10,
                executedCount = 10,
                batchProcessedThisRun = 10,
            ),
        )
    }

    @Test
    fun shouldCompletePreVectorizationLaneAfterBatch_falseWhenNotRunningOrNotComplete() {
        assertFalse(
            shouldCompletePreVectorizationLaneAfterBatch(
                status = BackgroundPreVectorizationStatus.Completed,
                totalCount = 10,
                executedCount = 10,
                batchProcessedThisRun = 10,
            ),
        )
        assertFalse(
            shouldCompletePreVectorizationLaneAfterBatch(
                status = BackgroundPreVectorizationStatus.Running,
                totalCount = 10,
                executedCount = 9,
                batchProcessedThisRun = 9,
            ),
        )
        assertFalse(
            shouldCompletePreVectorizationLaneAfterBatch(
                status = BackgroundPreVectorizationStatus.Running,
                totalCount = 10,
                executedCount = 10,
                batchProcessedThisRun = 0,
            ),
        )
    }
}
