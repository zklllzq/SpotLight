package com.xmankevin.lightspot.data.insight

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.profile.AiProfileReadingFactRecord
import com.xmankevin.lightspot.data.insight.profile.shouldEnqueueReadingFactsProfileRefresh
class AiProfileReadingFactsEnqueueGateTest {

    private fun fact(link: String, lastReadAt: Long) = AiProfileReadingFactRecord(
        link = link,
        title = link,
        lastReadAtMillis = lastReadAt,
        totalDwellMs = 10_000L,
        wordCount = 500,
        engagementRatio = 0.5f,
    )

    @Test
    fun notEnqueued_whenReadingFactsAlreadySynced() {
        assertFalse(
            shouldEnqueueReadingFactsProfileRefresh(
                previousGeneratedAtMillis = 1_000L,
                readingFacts = listOf(fact("a", 900L), fact("b", 950L), fact("c", 990L)),
                readingFactsUpdatedAtMillis = 1_000L,
            ),
        )
    }

    @Test
    fun notEnqueued_whenNewFactsBelowThreshold() {
        assertFalse(
            shouldEnqueueReadingFactsProfileRefresh(
                previousGeneratedAtMillis = 1_000L,
                readingFacts = listOf(fact("a", 900L), fact("b", 1_100L), fact("c", 1_200L)),
                readingFactsUpdatedAtMillis = 1_200L,
            ),
        )
    }

    @Test
    fun enqueued_whenNewFactsReachThreshold() {
        assertTrue(
            shouldEnqueueReadingFactsProfileRefresh(
                previousGeneratedAtMillis = 1_000L,
                readingFacts = listOf(fact("a", 1_100L), fact("b", 1_200L), fact("c", 1_300L)),
                readingFactsUpdatedAtMillis = 1_300L,
            ),
        )
    }

    @Test
    fun reReadOfSyncedFact_countsAsNewEngagement() {
        // 重读已同步文章会刷新 lastReadAt，计入新事实数
        assertTrue(
            shouldEnqueueReadingFactsProfileRefresh(
                previousGeneratedAtMillis = 1_000L,
                readingFacts = listOf(fact("a", 2_000L), fact("b", 2_100L), fact("c", 2_200L)),
                readingFactsUpdatedAtMillis = 2_200L,
            ),
        )
    }
}
