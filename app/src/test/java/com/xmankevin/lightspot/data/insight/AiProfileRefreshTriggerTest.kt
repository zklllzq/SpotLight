package com.xmankevin.lightspot.data.insight

import com.xmankevin.lightspot.data.remote.DeepSeekModel
import org.junit.Assert.assertEquals
import org.junit.Test

import com.xmankevin.lightspot.data.insight.profile.AiProfileRefreshTrigger
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.insight.profile.resolveAiProfileTriggerAfterClassification
import com.xmankevin.lightspot.data.insight.profile.resolveAiProfileTriggerAfterNiConsolidation
import com.xmankevin.lightspot.data.insight.profile.resolveNiCountsForProfileRefresh
class AiProfileRefreshTriggerTest {

    @Test
    fun afterNiConsolidation_defaultIsIncremental() {
        assertEquals(
            AiProfileRefreshTrigger.IncrementalNiConsolidation,
            resolveAiProfileTriggerAfterNiConsolidation(pendingFullRefreshAfterCleanup = false),
        )
    }

    @Test
    fun afterNiConsolidation_pendingCleanupUsesFull() {
        assertEquals(
            AiProfileRefreshTrigger.AfterCleanup,
            resolveAiProfileTriggerAfterNiConsolidation(pendingFullRefreshAfterCleanup = true),
        )
    }

    @Test
    fun afterClassification_pendingCleanupUsesAfterCleanup() {
        assertEquals(
            AiProfileRefreshTrigger.AfterCleanup,
            resolveAiProfileTriggerAfterClassification(
                profile = AiUserProfile(readerSummary = "x", generatedAtMillis = 1L),
                pendingFullRefreshAfterCleanup = true,
            ),
        )
    }

    @Test
    fun afterClassification_usesIncrementalWhenProfilePersisted() {
        val profile = AiUserProfile(
            readerSummary = "读者关注科技",
            generatedAtMillis = 1L,
        )
        assertEquals(
            AiProfileRefreshTrigger.IncrementalAfterClassification,
            resolveAiProfileTriggerAfterClassification(profile),
        )
    }

    @Test
    fun afterClassification_usesFullWhenNoProfile() {
        assertEquals(
            AiProfileRefreshTrigger.FullAfterClassification,
            resolveAiProfileTriggerAfterClassification(null),
        )
        assertEquals(
            AiProfileRefreshTrigger.FullAfterClassification,
            resolveAiProfileTriggerAfterClassification(AiUserProfile()),
        )
    }

    @Test
    fun classificationIncremental_preservesNiCountsFromPrevious() {
        val previous = AiUserProfile(notInterestedLinkCount = 5, notInterestedVectorCount = 4)
        val (links, vectors) = resolveNiCountsForProfileRefresh(
            previous = previous,
            trigger = AiProfileRefreshTrigger.IncrementalAfterClassification,
            liveLinkCount = 99,
            liveVectorCount = 88,
        )
        assertEquals(5, links)
        assertEquals(4, vectors)
    }

    @Test
    fun liveNiListEmpty_forcesZeroCountsRegardlessOfTrigger() {
        val previous = AiUserProfile(notInterestedLinkCount = 5, notInterestedVectorCount = 4)
        val (links, vectors) = resolveNiCountsForProfileRefresh(
            previous = previous,
            trigger = AiProfileRefreshTrigger.IncrementalAfterClassification,
            liveLinkCount = 0,
            liveVectorCount = 0,
        )
        assertEquals(0, links)
        assertEquals(0, vectors)
    }

    @Test
    fun allCloudRefreshTriggers_followAiUserProfileCapabilitySetting() {
        AiProfileRefreshTrigger.entries.forEach { trigger ->
            assertEquals(
                DeepSeekModel.modelIdForCapability(com.xmankevin.lightspot.data.prefs.AiCapability.AI_USER_PROFILE),
                DeepSeekModel.modelIdForAiProfileCloudRefresh(trigger),
            )
            assertEquals(
                DeepSeekModel.displayNameForCapability(com.xmankevin.lightspot.data.prefs.AiCapability.AI_USER_PROFILE),
                DeepSeekModel.displayNameForAiProfileCloudRefresh(trigger),
            )
        }
    }
}
