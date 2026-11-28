package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InboxTriageBatchHistoryCommitTest {

    @Test
    fun shouldSubmitBatchForegroundStats_respectsDuplicateAndEmpty() {
        assertFalse(shouldSubmitBatchForegroundStats(processedItemCount = 0, isDuplicateRun = false))
        assertFalse(shouldSubmitBatchForegroundStats(processedItemCount = 10, isDuplicateRun = true))
        assertTrue(shouldSubmitBatchForegroundStats(processedItemCount = 1, isDuplicateRun = false))
    }
}
