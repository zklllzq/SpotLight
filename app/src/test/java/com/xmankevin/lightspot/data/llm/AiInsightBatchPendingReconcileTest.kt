package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Test

import com.xmankevin.lightspot.data.llm.orchestration.dropInsightPendingExcludedBySkip
class AiInsightBatchPendingReconcileTest {

    private fun item(link: String) = FeedItem(
        title = link,
        link = link,
        description = "",
        pubDate = "",
        source = "test",
    )

    @Test
    fun dropInsightPendingExcludedBySkip_removesOnlySkipBucketLinks() {
        val pending = mutableListOf(item("a"), item("b"), item("c"))
        val removed = dropInsightPendingExcludedBySkip(pending, setOf("b", "x"))
        assertEquals(1, removed)
        assertEquals(listOf("a", "c"), pending.map { it.link })
    }

    @Test
    fun dropInsightPendingExcludedBySkip_emptySkip_isNoOp() {
        val pending = mutableListOf(item("a"))
        assertEquals(0, dropInsightPendingExcludedBySkip(pending, emptySet()))
        assertEquals(1, pending.size)
    }
}
