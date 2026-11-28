package com.xmankevin.lightspot.data.insight

import com.xmankevin.lightspot.data.insight.triage.HomeTopicHeapArticle
import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapBucketRank
import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMemberOrderPolicy
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapMember
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord
import com.xmankevin.lightspot.util.time.epochMillisToRfc822PubDate
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class InboxTriageHeapMemberOrderPolicyTest {

    private val utc = TimeZone.getTimeZone("UTC")
    private val shanghai = TimeZone.getTimeZone("Asia/Shanghai")
    private val hourMs = 60L * 60L * 1000L
    private val dayMs = 24L * hourMs

    /** 2026-03-03 00:00:00 UTC */
    private val dayStartUtc = 1_772_496_000_000L

    private fun at(dayOffset: Int, hour: Int): Long = dayStartUtc + dayOffset * dayMs + hour * hourMs

    private fun article(link: String, pubMs: Long, rank: InboxTriageHeapBucketRank) = HomeTopicHeapArticle(
        item = FeedItem(
            title = link,
            link = link,
            description = "",
            pubDate = if (pubMs > 0L) epochMillisToRfc822PubDate(pubMs) else "",
            source = "S",
        ),
        bucket = rank.name,
        rank = rank,
    )

    private fun weighted(dayOffset: Int, rank: InboxTriageHeapBucketRank): Long? =
        InboxTriageHeapMemberOrderPolicy.weightedDay(at(dayOffset, 12), rank, utc)

    @Test
    fun verdictCountsAsDays_todayLaterTiesYesterdayNow_todaySkipTiesTwoDaysAgoNow() {
        assertEquals(weighted(-1, InboxTriageHeapBucketRank.NOW), weighted(0, InboxTriageHeapBucketRank.LATER))
        assertEquals(weighted(-2, InboxTriageHeapBucketRank.NOW), weighted(0, InboxTriageHeapBucketRank.SKIP))
        assertEquals(weighted(-1, InboxTriageHeapBucketRank.LATER), weighted(0, InboxTriageHeapBucketRank.SKIP))
        assertNull(InboxTriageHeapMemberOrderPolicy.weightedDay(0L, InboxTriageHeapBucketRank.NOW, utc))
    }

    @Test
    fun threeDayOldNow_ranksBelowTodaySkipAndYesterdayLater() {
        val oldNow = article("https://old-now", at(-3, 12), InboxTriageHeapBucketRank.NOW)
        val todaySkip = article("https://today-skip", at(0, 9), InboxTriageHeapBucketRank.SKIP)
        val yesterdayLater = article("https://yesterday-later", at(-1, 9), InboxTriageHeapBucketRank.LATER)
        val ordered = InboxTriageHeapMemberOrderPolicy.orderArticles(listOf(oldNow, yesterdayLater, todaySkip), utc)
        assertEquals(
            listOf("https://today-skip", "https://yesterday-later", "https://old-now"),
            ordered.map { it.item.link },
        )
    }

    @Test
    fun sameWeightedDay_newerPublishTimeFirst() {
        val yesterdayNowLate = article("https://y-now", at(-1, 22), InboxTriageHeapBucketRank.NOW)
        val todayLaterEarly = article("https://t-later", at(0, 1), InboxTriageHeapBucketRank.LATER)
        val ordered = InboxTriageHeapMemberOrderPolicy.orderArticles(listOf(yesterdayNowLate, todayLaterEarly), utc)
        assertEquals(listOf("https://t-later", "https://y-now"), ordered.map { it.item.link })
    }

    @Test
    fun sameDaySameRank_newestFirst_andHigherRankWinsWithinSameDay() {
        val nowEarly = article("https://now-early", at(0, 2), InboxTriageHeapBucketRank.NOW)
        val nowLate = article("https://now-late", at(0, 20), InboxTriageHeapBucketRank.NOW)
        val laterLate = article("https://later-late", at(0, 23), InboxTriageHeapBucketRank.LATER)
        val ordered = InboxTriageHeapMemberOrderPolicy.orderArticles(listOf(laterLate, nowEarly, nowLate), utc)
        assertEquals(
            listOf("https://now-late", "https://now-early", "https://later-late"),
            ordered.map { it.item.link },
        )
    }

    @Test
    fun unknownPublishTime_sinksToEnd_keepingRankOrderAmongThemselves() {
        val unknownSkip = article("https://u-skip", 0L, InboxTriageHeapBucketRank.SKIP)
        val unknownNow = article("https://u-now", 0L, InboxTriageHeapBucketRank.NOW)
        val oldSkip = article("https://old-skip", at(-30, 12), InboxTriageHeapBucketRank.SKIP)
        val ordered = InboxTriageHeapMemberOrderPolicy.orderArticles(listOf(unknownSkip, unknownNow, oldSkip), utc)
        assertEquals(listOf("https://old-skip", "https://u-now", "https://u-skip"), ordered.map { it.item.link })
    }

    @Test
    fun dayBoundary_followsLocalCalendarDay() {
        // 2026-03-03 23:30 UTC+8（UTC 15:30），现在读
        val lateNow = article("https://late-now", at(0, 15) + 30L * 60_000L, InboxTriageHeapBucketRank.NOW)
        // 2026-03-04 00:30 UTC+8（UTC 16:30），稍后读：本地次日，折算后与上一条同分，发布更新的在前
        val nextDayLater = article("https://next-later", at(0, 16) + 30L * 60_000L, InboxTriageHeapBucketRank.LATER)
        val local = InboxTriageHeapMemberOrderPolicy.orderArticles(listOf(lateNow, nextDayLater), shanghai)
        assertEquals(listOf("https://next-later", "https://late-now"), local.map { it.item.link })
        // UTC 下两条同一天，稍后读折算早一天，现在读在前
        val inUtc = InboxTriageHeapMemberOrderPolicy.orderArticles(listOf(lateNow, nextDayLater), utc)
        assertEquals(listOf("https://late-now", "https://next-later"), inUtc.map { it.item.link })
    }

    @Test
    fun orderRecords_reordersMembersOnly_andMissingItemsSinkToEnd() {
        val pubByLink = mapOf(
            "https://old-now" to at(-3, 12),
            "https://today-skip" to at(0, 9),
            "https://today-now" to at(0, 8),
        )
        val records = listOf(
            InboxTriageHeapRecord(
                heapId = "evt-b",
                title = "乙",
                members = listOf(
                    InboxTriageHeapMember("https://gone", "NOW"),
                    InboxTriageHeapMember("https://old-now", "NOW"),
                    InboxTriageHeapMember("https://today-skip", "SKIP"),
                ),
            ),
            InboxTriageHeapRecord(
                heapId = "evt-a",
                title = "甲",
                members = listOf(InboxTriageHeapMember("https://today-now", "现在读")),
            ),
        )
        val ordered = InboxTriageHeapMemberOrderPolicy.orderRecords(records, pubByLink, utc)
        assertEquals(listOf("evt-b", "evt-a"), ordered.map { it.heapId })
        assertEquals(
            listOf("https://today-skip", "https://old-now", "https://gone"),
            ordered.first().members.map { it.link },
        )
        assertEquals(listOf("SKIP", "NOW", "NOW"), ordered.first().members.map { it.bucket })
        assertSame(records[1], ordered[1])
        assertTrue(InboxTriageHeapMemberOrderPolicy.needsReorder(records, pubByLink, utc))
        assertSame(ordered, InboxTriageHeapMemberOrderPolicy.orderRecords(ordered, pubByLink, utc))
        assertFalse(InboxTriageHeapMemberOrderPolicy.needsReorder(ordered, pubByLink, utc))
    }

    @Test
    fun persistedOrder_staysValidAsWallClockAdvances() {
        val pubByLink = mapOf(
            "https://a" to at(0, 9),
            "https://b" to at(-1, 20),
            "https://c" to at(-1, 7),
        )
        val records = listOf(
            InboxTriageHeapRecord(
                heapId = "evt",
                title = "议题",
                members = listOf(
                    InboxTriageHeapMember("https://b", "LATER"),
                    InboxTriageHeapMember("https://a", "SKIP"),
                    InboxTriageHeapMember("https://c", "NOW"),
                ),
            ),
        )
        val ordered = InboxTriageHeapMemberOrderPolicy.orderRecords(records, pubByLink, utc)
        assertEquals(listOf("https://c", "https://a", "https://b"), ordered.single().members.map { it.link })
        val shifted = pubByLink.mapValues { it.value + 5 * dayMs }
        assertFalse(InboxTriageHeapMemberOrderPolicy.needsReorder(ordered, shifted, utc))
    }
}
