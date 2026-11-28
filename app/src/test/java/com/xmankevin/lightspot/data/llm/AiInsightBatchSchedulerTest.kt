package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.orchestration.dropInsightPendingExcludedBySkip
import com.xmankevin.lightspot.data.llm.orchestration.shouldWriteAiInsightBatchHistory
import com.xmankevin.lightspot.data.llm.orchestration.shouldYieldInsightCloudLeaseWhileAwaitingTriage
/** [AiInsightBatchScheduler] 纯函数 / 编排门闩的 fake 行为测（不启 worker）。 */
class AiInsightBatchSchedulerTest {

    private fun item(link: String) = FeedItem(
        title = link,
        link = link,
        description = "",
        pubDate = "",
        source = "test",
    )

    @Test
    fun dropPending_removesOnlySkipLinks() {
        val pending = mutableListOf(item("a"), item("b"), item("c"))
        assertEquals(1, dropInsightPendingExcludedBySkip(pending, setOf("b")))
        assertEquals(listOf("a", "c"), pending.map { it.link })
    }

    @Test
    fun yieldCloudLease_onlyWhileAwaitingTriageAndHoldingLease() {
        assertTrue(shouldYieldInsightCloudLeaseWhileAwaitingTriage(triageBlockingInQueue = true, holdsCloudLease = true))
        assertFalse(shouldYieldInsightCloudLeaseWhileAwaitingTriage(triageBlockingInQueue = true, holdsCloudLease = false))
        assertFalse(shouldYieldInsightCloudLeaseWhileAwaitingTriage(triageBlockingInQueue = false, holdsCloudLease = true))
    }

    @Test
    fun historyWrite_requiresBatchStartedAndCount() {
        assertFalse(shouldWriteAiInsightBatchHistory(batchStarted = false, successLinkCount = 3))
        assertFalse(shouldWriteAiInsightBatchHistory(batchStarted = true, successLinkCount = 0))
        assertTrue(shouldWriteAiInsightBatchHistory(batchStarted = true, successLinkCount = 1))
    }
}
