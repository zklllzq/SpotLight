package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.insight.triage.HomeTopicHeapArticle
import com.xmankevin.lightspot.data.insight.triage.HomeTopicVisibleHeap
import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapBucketRank
import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Test

class HeapItemsForDisplayCopyTest {

    @Test
    fun sameLinkInFeed_usesFullFeedItem_heapOnlyKeptAsIs() {
        val strippedInHeap = item("a", description = "")
        val strippedMember = item("b", description = "")
        val heapOnly = item("c", description = "")
        val fullA = item("a", description = "完整摘要 A")
        val fullB = item("b", description = "", descriptionHtml = "<p>正文 B</p>")
        val heap = HomeTopicVisibleHeap(
            heapId = "h",
            title = "组",
            articles = listOf(
                HomeTopicHeapArticle(strippedInHeap, "NOW", InboxTriageHeapBucketRank.NOW),
                HomeTopicHeapArticle(heapOnly, "NOW", InboxTriageHeapBucketRank.NOW),
            ),
            hero = null,
            bestRank = InboxTriageHeapBucketRank.NOW,
        )

        val out = heapItemsForDisplayCopy(
            visibleHeaps = listOf(heap),
            coldStartMembers = listOf(strippedMember, strippedInHeap),
            feedItems = listOf(fullB, fullA),
        )

        assertEquals(listOf("a", "c", "b"), out.map { it.link })
        assertEquals(fullA, out[0])
        assertEquals(heapOnly, out[1])
        assertEquals(fullB, out[2])
    }

    private fun item(link: String, description: String, descriptionHtml: String? = null) = FeedItem(
        title = "t-$link",
        link = link,
        description = description,
        pubDate = "2026-03-21 12:00:00",
        source = "src",
        descriptionHtml = descriptionHtml,
    )
}
