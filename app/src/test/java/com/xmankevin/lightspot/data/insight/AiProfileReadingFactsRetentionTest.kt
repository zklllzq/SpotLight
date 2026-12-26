package com.xmankevin.lightspot.data.insight

import com.xmankevin.lightspot.data.prefs.ReadLinksDataStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.profile.AiProfileReadingFactRecord
import com.xmankevin.lightspot.data.insight.profile.READING_FACT_INSIGHT_RECENT_MS
import com.xmankevin.lightspot.data.insight.profile.READING_FACT_INSIGHT_RETENTION_MS
import com.xmankevin.lightspot.data.insight.profile.READING_FACT_PROMPT_WINDOW_MS
import com.xmankevin.lightspot.data.insight.profile.computeReadingEngagementRatio
import com.xmankevin.lightspot.data.insight.profile.filterRecentReadingFactsForInsight
import com.xmankevin.lightspot.data.insight.profile.filterRetainedReadingFacts
import com.xmankevin.lightspot.data.insight.profile.readingFactsNeedDepthRecompute
import com.xmankevin.lightspot.data.insight.profile.recomputeReadingFactEngagement
class AiProfileReadingFactsRetentionTest {

    @Test
    fun filterRetained_keepsFavoritesAndInsightYear() {
        val now = 1_700_000_000_000L
        val facts = listOf(
            fact("week-old", now - ReadLinksDataStore.READ_LINK_RETENTION_MS - 1),
            fact("year-old", now - READING_FACT_INSIGHT_RETENTION_MS - 1),
            fact("fav-old", now - READING_FACT_INSIGHT_RETENTION_MS - 1),
            fact("recent", now - 1_000L),
        )
        val retained = filterRetainedReadingFacts(facts, favoriteLinks = setOf("fav-old"), now = now)
        assertEquals(setOf("week-old", "fav-old", "recent"), retained.map { it.link }.toSet())
    }

    @Test
    fun promptWindow_staysSevenDaysWhileStorageKeepsYear() {
        val now = 1_700_000_000_000L
        assertEquals(ReadLinksDataStore.READ_LINK_RETENTION_MS, READING_FACT_PROMPT_WINDOW_MS)
        val facts = listOf(
            fact("month-old", now - 30L * 24L * 60L * 60L * 1000L),
            fact("fav-old", now - 30L * 24L * 60L * 60L * 1000L),
            fact("recent", now - 1_000L),
        )
        val forPrompt = filterRetainedReadingFacts(facts, setOf("fav-old"), now, READING_FACT_PROMPT_WINDOW_MS)
        assertEquals(setOf("fav-old", "recent"), forPrompt.map { it.link }.toSet())
    }

    @Test
    fun filterRecentReadingFactsForInsight_usesThreeDayWindow() {
        val now = 1_700_000_000_000L
        val facts = listOf(
            fact("in", now - READING_FACT_INSIGHT_RECENT_MS + 1_000L),
            fact("out", now - READING_FACT_INSIGHT_RECENT_MS - 1L),
        )
        val recent = filterRecentReadingFactsForInsight(facts, now)
        assertEquals(listOf("in"), recent.map { it.link })
    }

    @Test
    fun computeReadingEngagementRatio_usesFiveHundredCharactersPerMinute() {
        val ratio = computeReadingEngagementRatio(totalDwellMs = 30_000L, wordCount = 500)
        assertEquals(0.5f, ratio, 0.001f)
    }

    @Test
    fun recomputeReadingFactEngagement_replacesStale350Ratio() {
        val stale = fact("old", lastReadAt = 1L).copy(
            totalDwellMs = 30_000L,
            wordCount = 500,
            engagementRatio = 0.35f,
        )
        val refreshed = recomputeReadingFactEngagement(stale)
        assertEquals(0.5f, refreshed.engagementRatio, 0.001f)
        assertTrue(readingFactsNeedDepthRecompute(listOf(stale)))
        assertFalse(readingFactsNeedDepthRecompute(listOf(refreshed)))
    }

    @Test
    fun computeReadingEngagementRatio_capsAtOne() {
        val ratio = computeReadingEngagementRatio(totalDwellMs = 600_000L, wordCount = 100)
        assertTrue(ratio <= 1f)
        assertTrue(ratio > 0f)
    }

    private fun fact(link: String, lastReadAt: Long) = AiProfileReadingFactRecord(
        link = link,
        title = link,
        lastReadAtMillis = lastReadAt,
        totalDwellMs = 5_000L,
        wordCount = 500,
        engagementRatio = 0.5f,
    )
}
