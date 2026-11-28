package com.xmankevin.lightspot.data.insight

import org.junit.Assert.assertEquals
import org.junit.Test

import com.xmankevin.lightspot.data.insight.store.selectTopTagsOrderedByAttention
import com.xmankevin.lightspot.data.insight.store.selectTopTopicsOrderedByAttention
import com.xmankevin.lightspot.data.insight.store.sortTopicsByAttention
class FollowAttentionRankOrderTest {

    @Test
    fun selectTopTopicsOrderedByAttention_sortsByScoreNotAlphabetically() {
        val tagToTopic = mapOf(
            "互联网" to "互联网",
            "体育" to "体育",
            "财经" to "财经",
        )
        val customTopics = emptySet<String>()
        val hiddenTags = emptySet<String>()
        val tagMentionCounts = mapOf(
            "互联网" to 10,
            "体育" to 5,
            "财经" to 20,
        )
        val ordered = selectTopTopicsOrderedByAttention(
            allTopicNames = listOf("互联网", "体育", "财经"),
            tagToTopic = tagToTopic,
            customTopics = customTopics,
            hiddenTags = hiddenTags,
            tagMentionCounts = tagMentionCounts,
            max = 10,
        )
        assertEquals(listOf("财经", "互联网", "体育"), ordered)
    }

    @Test
    fun selectTopTagsOrderedByAttention_sortsByMentionCount() {
        val ordered = selectTopTagsOrderedByAttention(
            candidateTags = setOf("标签A", "标签B", "标签C"),
            hiddenTags = emptySet(),
            tagMentionCounts = mapOf(
                "标签A" to 1,
                "标签B" to 9,
                "标签C" to 3,
            ),
            max = 20,
        )
        assertEquals(listOf("标签B", "标签C", "标签A"), ordered)
    }

    @Test
    fun sortTopicsByAttention_reordersSubsetByScore() {
        val tagToTopic = mapOf("a" to "主题A", "b" to "主题B")
        val ordered = sortTopicsByAttention(
            topics = listOf("主题B", "主题A"),
            tagToTopic = tagToTopic,
            customTopics = emptySet(),
            hiddenTags = emptySet(),
            tagMentionCounts = mapOf("a" to 8, "b" to 2),
        )
        assertEquals(listOf("主题A", "主题B"), ordered)
    }

    @Test
    fun selectTopTopicsOrderedByAttention_excludesUngroupedOtherTopic() {
        val tagToTopic = mapOf(
            "其他" to "其他",
            "互联网" to "互联网",
            "财经" to "财经",
        )
        val ordered = selectTopTopicsOrderedByAttention(
            allTopicNames = listOf("其他", "互联网", "财经"),
            tagToTopic = tagToTopic,
            customTopics = emptySet(),
            hiddenTags = emptySet(),
            tagMentionCounts = mapOf(
                "其他" to 100,
                "互联网" to 8,
                "财经" to 3,
            ),
            max = 10,
        )
        assertEquals(listOf("互联网", "财经"), ordered)
    }
}
