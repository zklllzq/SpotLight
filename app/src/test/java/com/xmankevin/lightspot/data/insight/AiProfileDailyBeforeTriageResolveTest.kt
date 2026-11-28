package com.xmankevin.lightspot.data.insight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.profile.AiProfilePendingChanges
import com.xmankevin.lightspot.data.insight.profile.AiProfileReadingFactRecord
import com.xmankevin.lightspot.data.insight.profile.AiProfileRefreshTrigger
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.insight.profile.resolveDailyBeforeInboxTriageTrigger
import com.xmankevin.lightspot.data.insight.profile.shouldSkipAiProfileRefresh
class AiProfileDailyBeforeTriageResolveTest {

    @Test
    fun resolve_noProfile_returnsFull() {
        val trigger = resolveDailyBeforeInboxTriageTrigger(null, AiProfilePendingChanges())
        assertEquals(AiProfileRefreshTrigger.FullAfterClassification, trigger)
    }

    @Test
    fun resolve_readingFactsNewerThanGenerated_returnsIncrementalReadingFacts() {
        val profile = AiUserProfile(
            readerSummary = "已有画像",
            generatedAtMillis = 100L,
            readingFactsUpdatedAtMillis = 200L,
            readingFacts = listOf(
                AiProfileReadingFactRecord(
                    link = "a",
                    title = "t",
                    lastReadAtMillis = 200L,
                    totalDwellMs = 5_000L,
                    wordCount = 100,
                    engagementRatio = 0.5f,
                ),
            ),
        )
        val trigger = resolveDailyBeforeInboxTriageTrigger(profile, AiProfilePendingChanges())
        assertEquals(AiProfileRefreshTrigger.IncrementalReadingFacts, trigger)
    }

    @Test
    fun resolve_noChanges_returnsNull() {
        val profile = AiUserProfile(
            readerSummary = "已有画像",
            generatedAtMillis = 200L,
            readingFactsUpdatedAtMillis = 100L,
        )
        val trigger = resolveDailyBeforeInboxTriageTrigger(profile, AiProfilePendingChanges())
        assertNull(trigger)
    }

    @Test
    fun resolve_staleReadingFactsPendingButAlreadySynced_returnsNull() {
        val profile = AiUserProfile(
            readerSummary = "已有画像",
            generatedAtMillis = 300L,
            readingFactsUpdatedAtMillis = 200L,
        )
        val pending = AiProfilePendingChanges(readingFactsSide = true)
        assertNull(resolveDailyBeforeInboxTriageTrigger(profile, pending))
    }

    @Test
    fun shouldSkip_readingFactsIncrementalWhenSynced() {
        val profile = AiUserProfile(
            readerSummary = "x",
            generatedAtMillis = 500L,
            readingFactsUpdatedAtMillis = 400L,
        )
        assertTrue(
            shouldSkipAiProfileRefresh(AiProfileRefreshTrigger.IncrementalReadingFacts, profile),
        )
    }

    @Test
    fun shouldSkip_classificationIncrementalWhenFollowLayerHasNoDiffHint() {
        val profile = AiUserProfile(
            readerSummary = "已有画像",
            generatedAtMillis = 500L,
            readingFactsUpdatedAtMillis = 400L,
            followLayerDiffHint = "",
        )
        assertTrue(
            shouldSkipAiProfileRefresh(AiProfileRefreshTrigger.IncrementalAfterClassification, profile),
        )
    }

    @Test
    fun shouldSkip_notWhenFollowLayerDiffHintPresent() {
        val profile = AiUserProfile(
            readerSummary = "已有画像",
            generatedAtMillis = 100L,
            readingFactsUpdatedAtMillis = 50L,
            followLayerDiffHint = "【关注侧 Top 变更】\n- 新增标签：AI",
        )
        assertEquals(
            false,
            shouldSkipAiProfileRefresh(AiProfileRefreshTrigger.IncrementalAfterClassification, profile),
        )
    }
}
