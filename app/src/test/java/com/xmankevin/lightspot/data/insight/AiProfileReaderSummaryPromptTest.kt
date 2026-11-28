package com.xmankevin.lightspot.data.insight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.profile.AiProfileRefreshTrigger
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.insight.profile.buildNoNotInterestedRecordsProfileHint
import com.xmankevin.lightspot.data.insight.profile.resolveNotInterestedThemesForProfileWrite
import com.xmankevin.lightspot.data.insight.profile.shouldFreezeNotInterestedThemesInProfileOutput
class AiProfileReaderSummaryPromptTest {

    @Test
    fun shouldFreezeNotInterestedThemes_forReadingFactsIncremental() {
        val previous = AiUserProfile(notInterestedThemes = listOf("营销", "八卦"))
        assertTrue(
            shouldFreezeNotInterestedThemesInProfileOutput(
                AiProfileRefreshTrigger.IncrementalReadingFacts,
                previous,
                liveNiLinkCount = 3,
            ),
        )
    }

    @Test
    fun shouldFreezeNotInterestedThemes_forClassificationIncremental() {
        val previous = AiUserProfile(notInterestedThemes = listOf("营销"))
        assertTrue(
            shouldFreezeNotInterestedThemesInProfileOutput(
                AiProfileRefreshTrigger.IncrementalAfterClassification,
                previous,
                liveNiLinkCount = 2,
            ),
        )
    }

    @Test
    fun shouldNotFreezeNotInterestedThemes_whenLiveNiListEmpty() {
        val previous = AiUserProfile(notInterestedThemes = listOf("营销"))
        assertFalse(
            shouldFreezeNotInterestedThemesInProfileOutput(
                AiProfileRefreshTrigger.IncrementalAfterClassification,
                previous,
                liveNiLinkCount = 0,
            ),
        )
    }

    @Test
    fun shouldNotFreezeNotInterestedThemes_forNiConsolidation() {
        val previous = AiUserProfile(notInterestedThemes = listOf("营销"))
        assertFalse(
            shouldFreezeNotInterestedThemesInProfileOutput(
                AiProfileRefreshTrigger.IncrementalNiConsolidation,
                previous,
                liveNiLinkCount = 1,
            ),
        )
    }

    @Test
    fun resolveNotInterestedThemes_keepsPreviousWhenFrozen() {
        val previous = AiUserProfile(notInterestedThemes = listOf("营销", "八卦"))
        val resolved = resolveNotInterestedThemesForProfileWrite(
            trigger = AiProfileRefreshTrigger.IncrementalReadingFacts,
            previous = previous,
            llmThemes = listOf("科技"),
            fallbackThemes = emptyList(),
            liveNiLinkCount = 2,
        )
        assertEquals(listOf("营销", "八卦"), resolved)
    }

    @Test
    fun resolveNotInterestedThemes_emptyWhenLiveNiListEmpty() {
        val previous = AiUserProfile(notInterestedThemes = listOf("营销", "八卦"))
        val resolved = resolveNotInterestedThemesForProfileWrite(
            trigger = AiProfileRefreshTrigger.IncrementalAfterClassification,
            previous = previous,
            llmThemes = listOf("科技", "体育"),
            fallbackThemes = listOf("财经"),
            liveNiLinkCount = 0,
        )
        assertEquals(emptyList<String>(), resolved)
    }

    @Test
    fun resolveNotInterestedThemes_usesLlmWhenNotFrozen() {
        val previous = AiUserProfile(notInterestedThemes = listOf("营销"))
        val resolved = resolveNotInterestedThemesForProfileWrite(
            trigger = AiProfileRefreshTrigger.IncrementalNiConsolidation,
            previous = previous,
            llmThemes = listOf("体育", "财经"),
            fallbackThemes = emptyList(),
            liveNiLinkCount = 1,
        )
        assertEquals(listOf("体育", "财经"), resolved)
    }

    @Test
    fun resolveNotInterestedThemes_fallsBackToFeaturesWhenLlmEmpty() {
        val resolved = resolveNotInterestedThemesForProfileWrite(
            trigger = AiProfileRefreshTrigger.ManualRefresh,
            previous = null,
            llmThemes = emptyList(),
            fallbackThemes = listOf("游戏", "游戏", "  "),
            liveNiLinkCount = 1,
        )
        assertEquals(listOf("游戏"), resolved)
    }

    @Test
    fun resolveNotInterestedThemes_emptyWhenLiveNiListEmpty_manualRefresh() {
        val previous = AiUserProfile(notInterestedThemes = listOf("营销", "八卦"))
        val resolved = resolveNotInterestedThemesForProfileWrite(
            trigger = AiProfileRefreshTrigger.ManualRefresh,
            previous = previous,
            llmThemes = listOf("科技"),
            fallbackThemes = listOf("财经"),
            liveNiLinkCount = 0,
        )
        assertEquals(emptyList<String>(), resolved)
    }

    @Test
    fun buildNoNotInterestedRecordsProfileHint_includesManualRefreshRewrite() {
        val hint = buildNoNotInterestedRecordsProfileHint(
            trigger = AiProfileRefreshTrigger.ManualRefresh,
            followLayerDiffHint = "",
        )
        assertTrue(hint.contains("不感兴趣列表为空"))
        assertTrue(hint.contains("完整重写"))
    }
}
