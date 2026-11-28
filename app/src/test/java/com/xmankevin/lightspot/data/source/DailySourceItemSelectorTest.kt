package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.data.insight.triage.InboxTriageBucketsResult
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.InboxTriageHomeSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DailySourceItemSelectorTest {

    private fun item(link: String, pub: String, title: String = link) = FeedItem(
        title = title,
        link = link,
        description = "desc",
        pubDate = pub,
        source = "src",
    )

    @Test
    fun selectDailySourceItems_favoritesBeforeNowThenLater() {
        val dayItems = listOf(
            item("rest", "Wed, 11 Jun 2025 08:00:00 GMT"),
            item("later", "Wed, 11 Jun 2025 09:00:00 GMT"),
            item("now", "Wed, 11 Jun 2025 10:00:00 GMT"),
            item("fav", "Wed, 11 Jun 2025 07:00:00 GMT"),
        )
        val snapshot = InboxTriageHomeSnapshot(
            buckets = mapOf(
                InboxTriageBucketsResult.BUCKET_NOW to listOf(dayItems[2]),
                InboxTriageBucketsResult.BUCKET_LATER to listOf(dayItems[1]),
                InboxTriageBucketsResult.BUCKET_SKIP to emptyList(),
            ),
        )
        val selected = DailySourceItemSelector.selectDailySourceItems(
            dayItems = dayItems,
            favoriteLinks = setOf("fav"),
            triageSnapshot = snapshot,
        )
        assertEquals(listOf("fav", "now", "later", "rest"), selected.map { it.link })
    }

    @Test
    fun selectDailySourceItems_excludesSkip() {
        val skip = item("skip-me", "Wed, 11 Jun 2025 12:00:00 GMT")
        val keep = item("keep", "Wed, 11 Jun 2025 11:00:00 GMT")
        val selected = DailySourceItemSelector.selectDailySourceItems(
            dayItems = listOf(skip, keep),
            favoriteLinks = emptySet(),
            triageSnapshot = InboxTriageHomeSnapshot(
                buckets = mapOf(InboxTriageBucketsResult.BUCKET_SKIP to listOf(skip)),
            ),
        )
        assertEquals(listOf("keep"), selected.map { it.link })
    }

    @Test
    fun selectDailySourceItems_capsAt50() {
        val dayItems = (1..60).map { i ->
            item("l$i", "Wed, 11 Jun 2025 ${String.format("%02d", i % 24)}:00:00 GMT", "t$i")
        }
        val selected = DailySourceItemSelector.selectDailySourceItems(dayItems, emptySet(), null)
        assertEquals(50, selected.size)
    }

    @Test
    fun selectWeeklySourceItems_capsAt100() {
        val weekItems = (1..120).map { i ->
            item("w$i", "Wed, 11 Jun 2025 ${String.format("%02d", i % 24)}:00:00 GMT", "t$i")
        }
        val selected = DailySourceItemSelector.selectWeeklySourceItems(weekItems, emptySet(), null)
        assertEquals(100, selected.size)
    }
}
