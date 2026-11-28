package com.xmankevin.lightspot.data.insight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.store.selectTopTagsForInboxTriageMatch
import com.xmankevin.lightspot.data.insight.store.selectTopTopicsForInboxTriageMatch
import com.xmankevin.lightspot.data.insight.store.topicAttentionScore
class InboxTriageAttentionRankTest {

    @Test
    fun topicAttentionScore_mappedTopic_sumsTagCounts() {
        val tagToTopic = mapOf("芯片" to "科技", "手机" to "科技")
        val m = mapOf("芯片" to 3, "手机" to 1)
        assertEquals(4, topicAttentionScore("科技", tagToTopic, emptySet(), emptySet(), m))
    }

    @Test
    fun selectTopTags_prefersHigherCounts() {
        val top = selectTopTagsForInboxTriageMatch(
            candidateTags = setOf("a", "b", "c"),
            hiddenTags = emptySet(),
            tagMentionCounts = mapOf("a" to 1, "b" to 5, "c" to 2),
            max = 2,
        )
        assertEquals(setOf("b", "c"), top)
    }

    @Test
    fun selectTopTopics_whenAllScoresZero_alphabetical() {
        val top = selectTopTopicsForInboxTriageMatch(
            allTopicNames = listOf("乙", "甲", "丙"),
            tagToTopic = mapOf("x" to "甲"),
            customTopics = setOf("乙", "丙"),
            hiddenTags = emptySet(),
            tagMentionCounts = emptyMap(),
            max = 2,
        )
        assertEquals(setOf("丙", "乙"), top)
    }

    @Test
    fun topicAttentionScore_customTopic_matchesTagNameOverlap() {
        val tagToTopic = mapOf("新能源车" to "出行", "电池" to "出行")
        val m = mapOf("新能源车" to 2, "电池" to 1)
        val s = topicAttentionScore("新能", tagToTopic, setOf("新能"), emptySet(), m)
        assertTrue(s >= 2)
    }
}
