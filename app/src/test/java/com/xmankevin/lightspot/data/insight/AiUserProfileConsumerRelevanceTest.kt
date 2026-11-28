package com.xmankevin.lightspot.data.insight

import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.article.buildArticleInsightReaderContextBlockFromSnapshot
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.insight.profile.AiUserProfileConsumer
import com.xmankevin.lightspot.data.insight.profile.FollowMatchSlice
class AiUserProfileConsumerRelevanceTest {

    private val item = FeedItem(
        title = "英伟达下一代推理芯片发布时间提前",
        link = "https://example.com/current",
        description = "云厂商同步上修算力资本开支",
        pubDate = "Thu, 02 Apr 2026 10:00:00 +0800",
        source = "测试源",
    )

    @Test
    fun articleInsightRelevanceEligible_usesProfileSliceWhenPresent() {
        val profile = AiUserProfile(
            topFollowTopics = listOf("AI芯片"),
            topFollowTags = listOf("英伟达"),
            followTopicCount = 3,
            followTagMappingCount = 5,
        )
        val slice = FollowMatchSlice(
            topicNamesForMatch = setOf("AI芯片"),
            tagsForMatch = setOf("英伟达"),
            topicFollowCount = 3,
            tagFollowCount = 5,
        )
        assertTrue(
            AiUserProfileConsumer.articleInsightRelevanceEligible(
                item = item,
                profile = profile,
                slice = slice,
                tagToTopic = emptyMap(),
                customTopics = emptySet(),
            )
        )
    }

    @Test
    fun articleInsightRelevanceEligible_fallsBackToFullConfigWithoutSliceAnchors() {
        val slice = FollowMatchSlice(
            topicNamesForMatch = emptySet(),
            tagsForMatch = emptySet(),
            topicFollowCount = 2,
            tagFollowCount = 4,
        )
        assertTrue(
            AiUserProfileConsumer.articleInsightRelevanceEligible(
                item = item,
                profile = null,
                slice = slice,
                tagToTopic = mapOf("英伟达" to "AI芯片"),
                customTopics = setOf("半导体"),
            )
        )
    }

    @Test
    fun relevanceAnchorTerms_prefersSliceOverFullConfig() {
        val profile = AiUserProfile(topFollowTopics = listOf("AI芯片"), topFollowTags = listOf("英伟达"))
        val slice = FollowMatchSlice(
            topicNamesForMatch = setOf("AI芯片"),
            tagsForMatch = setOf("英伟达"),
            topicFollowCount = 1,
            tagFollowCount = 1,
        )
        val (tagToTopic, customTopics) = AiUserProfileConsumer.relevanceAnchorTerms(
            profile = profile,
            slice = slice,
            tagToTopic = mapOf("英伟达" to "AI芯片", "云计算" to "云基础设施"),
            customTopics = setOf("半导体", "算力链条"),
        )
        assertTrue(tagToTopic.containsKey("英伟达"))
        assertTrue(tagToTopic.values.contains("AI芯片"))
        assertFalse(customTopics.contains("半导体"))
    }

    @Test
    fun buildArticleInsightReaderContextBlockFromSnapshot_includesFollowSliceWithoutProfileLayers() {
        val profile = AiUserProfile(
            readerSummary = "偏好 AI 芯片与算力链条深度资讯",
            topFollowTopics = listOf("AI芯片"),
            topFollowTags = listOf("英伟达"),
            notInterestedThemes = listOf("娱乐八卦"),
            notInterestedSampleTitles = listOf("某明星恋情曝光"),
            followTopicCount = 2,
            followTagMappingCount = 3,
        )
        val slice = FollowMatchSlice(
            topicNamesForMatch = setOf("AI芯片"),
            tagsForMatch = setOf("英伟达"),
            topicFollowCount = 2,
            tagFollowCount = 3,
        )
        val context = buildArticleInsightReaderContextBlockFromSnapshot(
            currentItem = item,
            tagToTopic = mapOf("英伟达" to "AI芯片"),
            customTopics = setOf("半导体"),
            recentReadItems = emptyList(),
            cachedFeedItems = emptyList(),
            favoriteLinks = emptySet(),
            favoriteSummaries = emptyMap(),
            profile = profile,
            slice = slice,
        )
        assertTrue(!context.contains("读者画像总结"))
        assertTrue(!context.contains("读者倾向排斥"))
        assertTrue(context.contains("关注度优先主题名"))
        assertTrue(context.contains("AI芯片"))
        assertTrue(context.contains("英伟达"))
    }
}
