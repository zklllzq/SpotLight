package com.xmankevin.lightspot.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class TopicClassificationScreenLogicTest {

    @Test
    fun buildTopicClassificationTagSnapshot_filtersFavoritesAndHiddenTags() {
        val snapshot = buildTopicClassificationTagSnapshot(
            summaryTagsByLink = mapOf(
                "a" to listOf("芯片", "AI"),
                "b" to listOf("AI", "机器人"),
                "c" to listOf("汽车")
            ),
            favoriteLinks = setOf("a", "b"),
            hiddenTags = setOf("机器人")
        )

        assertEquals(setOf("a"), snapshot.tagToLinks.getValue("芯片"))
        assertEquals(setOf("a", "b"), snapshot.tagToLinks.getValue("AI"))
        assertEquals(1, snapshot.tagMentionCounts.getValue("芯片"))
        assertEquals(2, snapshot.tagMentionCounts.getValue("AI"))
    }

    @Test
    fun resolveTopicClassificationLinkSet_matchesSelectedTopicAndTags() {
        val snapshot = TopicClassificationTagSnapshot(
            tagToLinks = mapOf(
                "芯片" to setOf("a", "b"),
                "算力" to setOf("b"),
                "机器人" to setOf("c")
            ),
            tagMentionCounts = mapOf("芯片" to 2, "算力" to 1, "机器人" to 1)
        )

        val byTopic = resolveTopicClassificationLinkSet(
            snapshot = snapshot,
            tagToTopic = mapOf("芯片" to "半导体", "算力" to "半导体", "机器人" to "自动化"),
            customTopics = emptySet(),
            selectedTopic = "半导体",
            selectedTags = emptySet(),
            hiddenTags = emptySet()
        )
        val byTags = resolveTopicClassificationLinkSet(
            snapshot = snapshot,
            tagToTopic = mapOf("芯片" to "半导体", "算力" to "半导体", "机器人" to "自动化"),
            customTopics = emptySet(),
            selectedTopic = "全部",
            selectedTags = setOf("芯片", "算力"),
            hiddenTags = emptySet()
        )

        assertEquals(setOf("a", "b"), byTopic)
        assertEquals(setOf("b"), byTags)
    }

    @Test
    fun tagsAvailableForRename_excludesCurrentTagAndSortsByMentionCount() {
        val tags = tagsAvailableForRename(
            tagMentionCounts = mapOf("芯片" to 2, "AI" to 5, "汽车" to 1),
            currentTag = "芯片",
        )
        assertEquals(listOf("AI", "汽车"), tags)
    }

    @Test
    fun selectedRenameTagFromInput_highlightsMatchingExistingTag() {
        assertEquals(emptySet<String>(), selectedRenameTagFromInput("新名", listOf("AI", "汽车")))
        assertEquals(setOf("AI"), selectedRenameTagFromInput("AI", listOf("AI", "汽车")))
        assertEquals(setOf("AI"), selectedRenameTagFromInput("  AI  ", listOf("AI", "汽车")))
    }

    @Test
    fun buildFollowTopicDisplayCounts_excludesHiddenTagsFromCounts() {
        val tagToTopic = mapOf("芯片" to "半导体", "算力" to "半导体", "机器人" to "自动化")
        val tagMentionCounts = mapOf("芯片" to 2, "算力" to 1, "机器人" to 3)
        val topics = buildFollowTopicsOrdered(
            tagToTopic = tagToTopic,
            customTopics = emptySet(),
            hiddenTags = emptySet(),
            tagMentionCounts = tagMentionCounts,
        )
        val counts = buildFollowTopicDisplayCounts(
            topics = topics,
            tagToTopic = tagToTopic,
            customTopics = emptySet(),
            hiddenTags = emptySet(),
            tagMentionCounts = tagMentionCounts,
        )
        assertEquals(6, counts.getValue("全部"))
        assertEquals(3, counts.getValue("半导体"))
        assertEquals(3, counts.getValue("自动化"))
    }

    @Test
    fun buildFollowTopicsOrdered_excludesHiddenTagMentionsFromDefaultTopics() {
        val tagToTopic = mapOf("芯片" to "半导体", "机器人" to "自动化")
        val tagMentionCounts = com.xmankevin.lightspot.data.insight.topic.TopicTagSelectionRepository
            .tagMentionCountsForFollowUi(
            summaryTagsByLink = mapOf("a" to listOf("芯片"), "b" to listOf("机器人")),
            favoriteLinks = setOf("a", "b"),
            hiddenTags = setOf("机器人"),
        )
        val topics = buildFollowTopicsOrdered(
            tagToTopic = tagToTopic,
            customTopics = emptySet(),
            hiddenTags = setOf("机器人"),
            tagMentionCounts = tagMentionCounts,
        )
        assertEquals(listOf("全部", "半导体"), topics)
    }
}
