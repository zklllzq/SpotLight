package com.xmankevin.lightspot.data.llm.podcast

import com.xmankevin.lightspot.data.prefs.PodcastType
import org.junit.Assert.assertEquals
import org.junit.Test

class PodcastWebSearchPolicyTest {
    @Test
    fun topic_usesMostHitTagAndHottestDomain() {
        val query = PodcastWebSearchPolicy.query(
            type = PodcastType.TOPIC,
            topicQuery = "冷门 人工智能",
            topicTags = listOf("芯片"),
            articleTitle = null,
            corpusTexts = listOf(
                "人工智能 人工智能",
                "【芯片】\n" + "制程".repeat(20),
            ),
        )
        assertEquals("人工智能 芯片", query)
    }

    @Test
    fun daily_withoutDomain_doesNotSearch() {
        assertEquals(
            "",
            PodcastWebSearchPolicy.query(
                type = PodcastType.DAILY,
                topicQuery = null,
                topicTags = null,
                articleTitle = null,
                corpusTexts = listOf("今天没有领域标记"),
            ),
        )
    }

    @Test
    fun article_usesTitle() {
        assertEquals(
            "月球基地",
            PodcastWebSearchPolicy.query(
                type = PodcastType.ARTICLE,
                topicQuery = null,
                topicTags = null,
                articleTitle = "月球基地",
                corpusTexts = listOf("月球基地开始施工"),
            ),
        )
    }
}
