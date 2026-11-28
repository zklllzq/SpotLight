package com.xmankevin.lightspot.data.insight

import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Test

import com.xmankevin.lightspot.data.insight.triage.InboxTriageBucketsResult
import com.xmankevin.lightspot.data.insight.triage.buildInboxTriageAllPreSkipResult
import com.xmankevin.lightspot.data.insight.triage.partitionInboxTriageByNotInterested
class InboxTriageNotInterestedPartitionTest {

    @Test
    fun partition_splitsPreSkipWithoutChangingOrder() {
        val items = listOf(
            FeedItem("a", "https://a", "", "2026-01-01", "s1"),
            FeedItem("b", "https://b", "", "2026-01-02", "s2"),
            FeedItem("c", "https://c", "", "2026-01-03", "s3"),
        )
        val result = partitionInboxTriageByNotInterested(items, setOf("https://b"))
        assertEquals(listOf(items[1]), result.preSkipItems)
        assertEquals(listOf(items[0], items[2]), result.toClassifyItems)
    }

    @Test
    fun buildAllPreSkipResult_putsEverythingInSkip() {
        val items = listOf(FeedItem("x", "https://x", "", "2026-01-01", "s"))
        val result = buildInboxTriageAllPreSkipResult(items)
        assertEquals(items, result.buckets[InboxTriageBucketsResult.BUCKET_SKIP])
        assertEquals(0, result.buckets[InboxTriageBucketsResult.BUCKET_NOW]?.size)
    }
}
