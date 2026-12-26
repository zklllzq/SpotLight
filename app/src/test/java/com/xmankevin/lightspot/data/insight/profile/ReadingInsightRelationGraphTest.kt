package com.xmankevin.lightspot.data.insight.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingInsightRelationGraphTest {

    @Test
    fun topicTag_linksByTagToTopic_andPromotesMissingParent() {
        val graph = buildReadingInsightRelationGraph(
            followTopics = listOf("科技"),
            followTags = listOf("芯片", "光刻"),
            niThemes = listOf("娱乐"),
            tagToTopic = mapOf("芯片" to "科技", "光刻" to "数码"),
            favoriteTagsByLink = emptyMap(),
            articleVectorsByLink = emptyMap(),
        )
        val tech = graph.clusters.first { it.topic == "科技" }
        assertEquals(listOf("芯片"), tech.tags)
        val digital = graph.clusters.first { it.topic == "数码" }
        assertEquals(listOf("光刻"), digital.tags)
        assertTrue(graph.topicTagEdges.any { it.from == "科技" && it.to == "芯片" })
        assertTrue(graph.topicTagEdges.any { it.from == "数码" && it.to == "光刻" })
        assertEquals(listOf("娱乐"), graph.avoids)
        assertTrue(graph.orphanTags.isEmpty())
    }

    @Test
    fun otherOrBlankParent_leavesTagOrphan() {
        val graph = buildReadingInsightRelationGraph(
            followTopics = listOf("科技"),
            followTags = listOf("杂项", "无名"),
            niThemes = emptyList(),
            tagToTopic = mapOf("杂项" to "其他", "无名" to ""),
            favoriteTagsByLink = emptyMap(),
            articleVectorsByLink = emptyMap(),
        )
        assertEquals(listOf("杂项", "无名"), graph.orphanTags)
        assertTrue(graph.topicTagEdges.none { it.to == "杂项" || it.to == "无名" })
    }

    @Test
    fun tagEdge_opensWhenCooccurAtLeastTwo() {
        val graph = buildReadingInsightRelationGraph(
            followTopics = listOf("科技"),
            followTags = listOf("芯片", "封装"),
            niThemes = emptyList(),
            tagToTopic = mapOf("芯片" to "科技", "封装" to "科技"),
            favoriteTagsByLink = mapOf(
                "a" to listOf("芯片", "封装"),
                "b" to listOf("芯片", "封装"),
            ),
            articleVectorsByLink = emptyMap(),
        )
        assertTrue(graph.tagEdges.any { setOf(it.from, it.to) == setOf("芯片", "封装") })
    }

    @Test
    fun tagEdge_opensWhenArticleCosineAndCooccurOnce_sameTopic() {
        val graph = buildReadingInsightRelationGraph(
            followTopics = listOf("科技"),
            followTags = listOf("芯片", "封装"),
            niThemes = emptyList(),
            tagToTopic = mapOf("芯片" to "科技", "封装" to "科技"),
            favoriteTagsByLink = mapOf(
                "a" to listOf("芯片", "封装"),
                "b" to listOf("芯片"),
                "c" to listOf("封装"),
            ),
            articleVectorsByLink = mapOf(
                "a" to floatArrayOf(1f, 0f),
                "b" to floatArrayOf(0.99f, 0.01f),
                "c" to floatArrayOf(0.98f, 0.02f),
            ),
        )
        assertTrue(graph.tagEdges.any { setOf(it.from, it.to) == setOf("芯片", "封装") })
    }

    @Test
    fun tagEdge_phraseCosineNeedsSameTopic() {
        val same = buildReadingInsightRelationGraph(
            followTopics = listOf("科技"),
            followTags = listOf("芯片", "封装"),
            niThemes = emptyList(),
            tagToTopic = mapOf("芯片" to "科技", "封装" to "科技"),
            favoriteTagsByLink = emptyMap(),
            articleVectorsByLink = emptyMap(),
            tagPhraseVectors = mapOf(
                "芯片" to floatArrayOf(1f, 0f),
                "封装" to floatArrayOf(0.95f, 0.05f),
            ),
        )
        assertTrue(same.tagEdges.any { setOf(it.from, it.to) == setOf("芯片", "封装") })
        val cross = buildReadingInsightRelationGraph(
            followTopics = listOf("科技", "财经"),
            followTags = listOf("芯片", "利率"),
            niThemes = emptyList(),
            tagToTopic = mapOf("芯片" to "科技", "利率" to "财经"),
            favoriteTagsByLink = emptyMap(),
            articleVectorsByLink = emptyMap(),
            tagPhraseVectors = mapOf(
                "芯片" to floatArrayOf(1f, 0f),
                "利率" to floatArrayOf(0.95f, 0.05f),
            ),
        )
        assertTrue(cross.tagEdges.isEmpty())
    }

    @Test
    fun tagEdge_capsDegreeAndTotal() {
        val tags = (1..8).map { "标签$it" }
        val favorites = (1..20).associate { index ->
            "l$index" to tags
        }
        val graph = buildReadingInsightRelationGraph(
            followTopics = listOf("科技"),
            followTags = tags,
            niThemes = emptyList(),
            tagToTopic = tags.associateWith { "科技" },
            favoriteTagsByLink = favorites,
            articleVectorsByLink = emptyMap(),
        )
        assertTrue(graph.tagEdges.size <= 12)
        tags.forEach { tag ->
            val degree = graph.tagEdges.count { it.from == tag || it.to == tag }
            assertTrue("$tag degree=$degree", degree <= 2)
        }
    }

    @Test
    fun avoids_stayIsolated() {
        val graph = buildReadingInsightRelationGraph(
            followTopics = listOf("科技"),
            followTags = listOf("芯片"),
            niThemes = listOf("娱乐", "八卦"),
            tagToTopic = mapOf("芯片" to "科技"),
            favoriteTagsByLink = mapOf("a" to listOf("芯片", "娱乐")),
            articleVectorsByLink = emptyMap(),
        )
        assertEquals(listOf("娱乐", "八卦"), graph.avoids)
        assertFalse(graph.tagEdges.any { it.from in graph.avoids || it.to in graph.avoids })
        assertFalse(graph.topicTagEdges.any { it.to in graph.avoids || it.from in graph.avoids })
    }

    @Test
    fun clusterRows_chainLinkedTags_andKeepSingles() {
        val rows = com.xmankevin.lightspot.ui.unified.insightRelationClusterRows(
            tags = listOf("芯片架构", "先进制程", "封装"),
            tagEdges = listOf(
                com.xmankevin.lightspot.ui.unified.UnifiedInsightRelationEdge("芯片架构", "先进制程"),
            ),
        )
        assertEquals(listOf(listOf("芯片架构", "先进制程"), listOf("封装")), rows)
    }
}
