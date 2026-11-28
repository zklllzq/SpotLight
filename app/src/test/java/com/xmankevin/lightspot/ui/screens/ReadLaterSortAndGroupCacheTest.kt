package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.insight.profile.FollowMatchSlice
import com.xmankevin.lightspot.data.insight.store.ReadLaterEntry
import com.xmankevin.lightspot.data.insight.triage.InboxTriageBucketsResult
import com.xmankevin.lightspot.util.time.parsePubDateForLabelWithFallback
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

class ReadLaterSortAndGroupCacheTest {

    private val anchor = 1_760_000_000_000L

    private val pubDates = listOf(
        "2026-10-20T08:00:00",
        "2026-10-20T08:00:00",
        "2026-10-21T09:30:00",
        "Tue, 20 Oct 2026 07:00:00 GMT",
        "",
        "不是日期",
        "2026-10-19",
    )

    private fun randomEntries(seed: Int, count: Int): List<ReadLaterEntry> {
        val rnd = Random(seed)
        return List(count) { i ->
            ReadLaterEntry(
                link = "https://x/${rnd.nextInt(1000)}-$i",
                title = "t$i",
                source = "s",
                summary = "",
                pubDate = pubDates[rnd.nextInt(pubDates.size)],
            )
        }
    }

    @Test
    fun sortByPubDateDesc_matchesPerComparisonParsing() {
        repeat(20) { seed ->
            val entries = randomEntries(seed, 40)
            val expected = entries.sortedWith(
                compareByDescending<ReadLaterEntry> { readLaterEntryPubDateSortKey(it, anchor) }
                    .thenBy { it.link },
            )
            assertEquals(expected, sortReadLaterEntriesByPubDateDesc(entries, anchor))
        }
    }

    @Test
    fun deriveOrderFromBuckets_bucketRankThenPubDateThenLink() {
        val items = randomEntries(7, 30).map(::readLaterEntryToFeedItem)
        val buckets = listOf(
            InboxTriageBucketsResult.BUCKET_SKIP,
            InboxTriageBucketsResult.BUCKET_NOW,
            InboxTriageBucketsResult.BUCKET_LATER,
        )
        val bucketOf = items.withIndex().associate { (i, item) -> item.link to buckets[i % buckets.size] }
        val merged = items.groupBy { bucketOf.getValue(it.link) }
        val rank = mapOf(
            InboxTriageBucketsResult.BUCKET_NOW to 0,
            InboxTriageBucketsResult.BUCKET_LATER to 1,
            InboxTriageBucketsResult.BUCKET_SKIP to 2,
        )
        val anchorNow = System.currentTimeMillis()
        val expected = items.sortedWith(
            compareBy<com.xmankevin.lightspot.data.model.FeedItem> { rank.getValue(bucketOf.getValue(it.link)) }
                .thenByDescending { parsePubDateForLabelWithFallback(it.pubDate, anchorNow) }
                .thenBy { it.link },
        )
        assertEquals(expected.map { it.link }, deriveReadLaterOrderFromInboxBuckets(items, merged)?.map { it.link })
    }

    private val slice = FollowMatchSlice(
        topicFollowCount = 2,
        tagFollowCount = 0,
        topicNamesForMatch = setOf("人工智能", "芯片"),
        tagsForMatch = emptySet(),
    )

    private fun entry(link: String, title: String) =
        ReadLaterEntry(link = link, title = title, source = "s", summary = "")

    @Test
    fun groupCache_matchesUncachedGrouping_acrossRefreshAndInsert() {
        val cache = ReadLaterFollowGroupCache(slice)
        val first = listOf(entry("1", "人工智能新模型"), entry("2", "无关"), entry("3", "芯片产能"))
        assertEquals(groupReadLaterByFollowMatch(first, slice), cache.group(first))

        // 分流结果回来后新插入稍后阅读条目，且顺序被重排：分组必须立刻包含新条目并按新顺序排列。
        val afterInsert = listOf(entry("4", "芯片出口"), first[2], entry("5", "人工智能芯片"), first[0], first[1])
        assertEquals(groupReadLaterByFollowMatch(afterInsert, slice), cache.group(afterInsert))

        // 移除条目后不再出现在分组里。
        val afterRemove = afterInsert.drop(1)
        assertEquals(groupReadLaterByFollowMatch(afterRemove, slice), cache.group(afterRemove))
    }

    @Test
    fun groupCache_recomputesWhenEntryContentChanges() {
        val cache = ReadLaterFollowGroupCache(slice)
        val before = listOf(entry("1", "无关标题"))
        assertEquals(listOf("未匹配"), cache.group(before).map { it.first })
        val after = listOf(entry("1", "芯片新闻"))
        assertEquals(listOf("芯片"), cache.group(after).map { it.first })
    }

    @Test
    fun groupKeyOf_onlyInvokedForNewEntriesWhenCached() {
        val keyed = HashMap<ReadLaterEntry, String>()
        var computed = 0
        val keyOf: (ReadLaterEntry) -> String = { e ->
            keyed.getOrPut(e) { computed++; readLaterFollowGroupKey(e, slice) }
        }
        val base = List(10) { entry("$it", if (it % 2 == 0) "芯片$it" else "其它$it") }
        groupReadLaterByFollowMatch(base, slice, keyOf)
        assertEquals(10, computed)
        groupReadLaterByFollowMatch(listOf(entry("new", "人工智能")) + base, slice, keyOf)
        assertEquals(11, computed)
    }
}
