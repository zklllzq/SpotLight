package com.xmankevin.lightspot.data.insight

import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.profile.AiProfileConsumptionBundle
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.insight.profile.AiUserProfileConsumer
import com.xmankevin.lightspot.data.insight.profile.FollowMatchSlice
class AiUserProfileConsumerTest {

    private val slice = FollowMatchSlice(
        topicNamesForMatch = setOf("人工智能"),
        tagsForMatch = setOf("大模型"),
        topicFollowCount = 2,
        tagFollowCount = 3,
    )

    private val item = FeedItem(
        title = "人工智能与大模型进展",
        link = "https://example.com/a",
        description = "摘要",
        pubDate = "2025-01-01",
        source = "测试",
    )

    @Test
    fun bundle_readLaterExtrasFlags_followPlanMatrix() {
        val profileWithNi = AiUserProfile(notInterestedThemes = listOf("娱乐"))
        assertFalse(AiUserProfileConsumer.shouldComputeNiVectorAffinityForInboxTriage(profileWithNi))
        val bundleFlags = AiProfileConsumptionBundle(
            profile = profileWithNi,
            slice = FollowMatchSlice(emptySet(), emptySet(), 0, 0),
            useNiVectorAffinity = false,
            useReadLaterFollowAndNiExtras = false,
        )
        assertFalse(bundleFlags.useNiVectorAffinity)
        assertFalse(bundleFlags.useReadLaterFollowAndNiExtras)
    }

    @Test
    fun matchedFollowSignals_returnsTopicAndTagHits() {
        val (topics, tags) = AiUserProfileConsumer.matchedFollowSignals(item, slice)
        assertEquals(listOf("人工智能"), topics)
        assertEquals(listOf("大模型"), tags)
    }

    @Test
    fun toTriagePromptBlock_includesReaderSummaryWhenPresent() {
        val profile = AiUserProfile(readerSummary = "偏好科技深度报道")
        val block = AiUserProfileConsumer.toTriagePromptBlock(profile, slice)
        assertTrue(block.contains("偏好科技深度报道"))
        assertFalse(block.contains("人工智能"))
        assertFalse(block.contains("关注度优先主题名"))
    }

    @Test
    fun toTriagePromptBlock_definesNowLaterAndSkip() {
        val block = AiUserProfileConsumer.toTriagePromptBlock(null, slice)
        assertTrue(block.contains("须据此判断 NOW/LATER/SKIP"))
        assertTrue(block.contains("- NOW："))
        assertTrue(block.contains("- LATER："))
        assertTrue(block.contains("- SKIP："))
        assertTrue(block.contains("勿把无关泛讯塞进 LATER"))
        assertFalse(block.contains("LATER：与关注无明显交集、泛资讯或可安全推迟。"))
    }

    @Test
    fun toTriagePromptBlock_profileSummary_omitsLiveFollowAndTitles() {
        val profile = AiUserProfile(
            readerSummary = "常读芯片，跳过娱乐",
            notInterestedThemes = listOf("娱乐八卦"),
            readingFacts = listOf(
                com.xmankevin.lightspot.data.insight.profile.AiProfileReadingFactRecord(
                    link = "https://example.com/a",
                    title = "某篇阅读标题",
                    lastReadAtMillis = 1L,
                    totalDwellMs = 5_000L,
                    wordCount = 100,
                    engagementRatio = 0.2f,
                ),
            ),
        )
        val block = AiUserProfileConsumer.toTriagePromptBlock(profile, slice)
        assertTrue(block.contains("读者画像总结"))
        assertFalse(block.contains("关注度优先主题名"))
        assertFalse(block.contains("关注度优先标签"))
        assertFalse(block.contains("某篇阅读标题"))
        assertFalse(block.contains("须参与分流"))
    }

    @Test
    fun toTriagePromptBlock_usesNiSignalAndSampleCopy() {
        val profile = AiUserProfile(
            notInterestedThemes = listOf("娱乐八卦"),
            notInterestedSampleTitles = listOf("某明星恋情曝光"),
        )
        val block = AiUserProfileConsumer.toTriagePromptBlock(profile, slice)
        assertTrue(block.contains("排斥信号（主题概括）"))
        assertTrue(block.contains("排斥样例（不感兴趣标题）"))
    }

    @Test
    fun scoreFollowMatch_countsLiteralHits() {
        assertTrue(AiUserProfileConsumer.scoreFollowMatch(item, slice) >= 4)
    }

    @Test
    fun followMatchSliceFromProfile_usesOnlyProfileBLayer() {
        val profile = AiUserProfile(
            topFollowTopics = listOf("AI芯片", "AI芯片"),
            topFollowTags = listOf("英伟达"),
            followTopicCount = 3,
            followTagMappingCount = 5,
        )
        val slice = AiUserProfileConsumer.followMatchSliceFromProfile(profile)
        assertEquals(setOf("AI芯片"), slice.topicNamesForMatch)
        assertEquals(setOf("英伟达"), slice.tagsForMatch)
        assertEquals(3, slice.topicFollowCount)
        assertEquals(5, slice.tagFollowCount)
    }

    @Test
    fun shouldComputeNiVectorAffinityForInboxTriage_falseWhenProfileHasNiLayer() {
        val profile = AiUserProfile(notInterestedThemes = listOf("娱乐八卦"))
        assertFalse(AiUserProfileConsumer.shouldComputeNiVectorAffinityForInboxTriage(profile))
    }

    @Test
    fun shouldComputeNiVectorAffinityForInboxTriage_trueWhenProfileNullOrNoNi() {
        assertTrue(AiUserProfileConsumer.shouldComputeNiVectorAffinityForInboxTriage(null))
        assertTrue(AiUserProfileConsumer.shouldComputeNiVectorAffinityForInboxTriage(AiUserProfile()))
    }
}
