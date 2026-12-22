package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.insight.triage.HomeTopicHeapArticle
import com.xmankevin.lightspot.data.insight.triage.HomeTopicVisibleHeap
import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapBucketRank
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.insight.triage.InboxTriageUserRules
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeInboxHeapPublishTest {

    @Test
    fun mergeHeapsInPlace_doesNotPermuteOrAppend() {
        val a = item("https://a", "A")
        val b = item("https://b", "B")
        val c = item("https://c", "C")
        val previous = listOf(heap("topic_a", listOf(a)), heap("topic_b", listOf(b)))
        val next = listOf(
            heap("topic_b", listOf(b)),
            heap("topic_a", listOf(a)),
            heap("topic_c", listOf(c)),
        )
        val aligned = mergeHeapsInPlace(previous, next)
        assertEquals(listOf("topic_a", "topic_b"), aligned.map { it.heapId })
    }

    @Test
    fun mergeHeapsInPlace_prependsFreshAnomalyWithoutAppendingTopics() {
        val previous = listOf(heap("topic_a", listOf(item("https://a", "A"))))
        val surge = heap(
            "anomaly_sig",
            listOf(item("https://n", "N")),
            anomaly = true,
            signature = "sig",
        )
        val next = listOf(
            surge,
            heap("topic_b", listOf(item("https://b", "B"))),
            heap("topic_a", listOf(item("https://a", "A"))),
        )
        val aligned = mergeHeapsInPlace(previous, next)
        assertEquals(listOf("anomaly_sig", "topic_a"), aligned.map { it.heapId })
    }

    @Test
    fun pinHeapImmediatelyAfter_insertsNewGroupAfterSource() {
        val before = listOf(heap("source", listOf(item("https://a", "A"))), heap("later", listOf(item("https://b", "B"))))
        val seated = listOf(
            heap("source", listOf(item("https://a", "A"))),
            heap("later", listOf(item("https://b", "B"))),
            heap("fresh", listOf(item("https://c", "C"))),
        )
        val pinned = pinHeapImmediatelyAfter(before, seated, "fresh", "source")
        assertEquals(listOf("source", "fresh", "later"), pinned.map { it.heapId })
    }

    @Test
    fun pinHeapImmediatelyAfter_takesSourceSlotWhenSourceIsGone() {
        val before = listOf(heap("source", listOf(item("https://a", "A"))), heap("later", listOf(item("https://b", "B"))))
        val seated = listOf(heap("later", listOf(item("https://b", "B"))), heap("fresh", listOf(item("https://c", "C"))))
        val pinned = pinHeapImmediatelyAfter(before, seated, "fresh", "source")
        assertEquals(listOf("fresh", "later"), pinned.map { it.heapId })
    }

    @Test
    fun mergeHeapsInPlace_dropsReadAnomaly_keepsTopicOrder() {
        val anomaly = heap("anomaly_sig1", listOf(item("https://a", "A")), anomaly = true, signature = "sig1")
        val topic = heap("topic_a", listOf(item("https://b", "B")))
        val previous = listOf(anomaly, topic)
        val next = listOf(topic)
        val aligned = mergeHeapsInPlace(previous, next, readSignatures = setOf("sig1"))
        assertEquals(listOf("topic_a"), aligned.map { it.heapId })
    }

    @Test
    fun mergeHeapsInPlace_keepsUnreadAnomalyWhenNextOmitsIt() {
        val anomaly = heap("anomaly_sig1", listOf(item("https://a", "A")), anomaly = true, signature = "sig1")
        val topic = heap("topic_a", listOf(item("https://b", "B")))
        val previous = listOf(anomaly, topic)
        val next = listOf(topic)
        val aligned = mergeHeapsInPlace(previous, next, readSignatures = emptySet())
        assertEquals(listOf("anomaly_sig1", "topic_a"), aligned.map { it.heapId })
    }

    @Test
    fun mergeHeapsInPlace_dropsIgnoredSurgeWhenNextOmitsIt() {
        val surge = heap(
            "anomaly_sig",
            listOf(item("https://a", "A")),
            anomaly = true,
            signature = "sig",
        ).copy(title = "「芯片」话题骤增", surgeTopic = "芯片")
        val topic = heap("topic_a", listOf(item("https://b", "B")))
        val aligned = mergeHeapsInPlace(
            previous = listOf(surge, topic),
            next = listOf(topic),
            userRules = InboxTriageUserRules(ignoredSurgeTopics = listOf("芯片")),
        )
        assertEquals(listOf("topic_a"), aligned.map { it.heapId })
    }

    @Test
    fun mergeFeedItemsByLink_keepsPrimaryOverSidecar() {
        val peek = item("https://a", "日期前缀")
        val sidecar = item("https://a", "旧钉")
        val extra = item("https://b", "组成员")
        val merged = mergeFeedItemsByLink(listOf(peek), listOf(sidecar, extra))
        assertEquals(listOf("https://a", "https://b"), merged.map { it.link })
        assertEquals("日期前缀", merged.first().title)
    }

    private fun item(link: String, title: String) = FeedItem(
        title = title,
        link = link,
        description = "d",
        pubDate = "Mon, 01 Jan 2024 00:00:00 GMT",
        source = "s",
    )

    private fun heap(
        id: String,
        items: List<FeedItem>,
        anomaly: Boolean = false,
        signature: String? = null,
    ): HomeTopicVisibleHeap {
        val articles = items.map {
            HomeTopicHeapArticle(it, "NOW", InboxTriageHeapBucketRank.NOW)
        }
        return HomeTopicVisibleHeap(
            heapId = id,
            title = id,
            articles = articles,
            hero = items.firstOrNull(),
            bestRank = InboxTriageHeapBucketRank.NOW,
            isAnomaly = anomaly,
            anomalySignature = signature,
        )
    }
}
