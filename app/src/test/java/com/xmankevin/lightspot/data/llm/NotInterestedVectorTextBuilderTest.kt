package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.NotInterestedReasonType
import com.xmankevin.lightspot.data.search.buildDocumentTextForSemanticSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.prevec.NotInterestedTagContext
import com.xmankevin.lightspot.data.llm.prevec.NotInterestedVectorTextBuilder
class NotInterestedVectorTextBuilderTest {

    private fun feed(
        title: String = "测试标题",
        link: String = "https://example.com/article",
        description: String = "测试摘要",
        source: String = "36氪",
        descriptionHtml: String? = null,
        imageUrls: List<String> = emptyList(),
    ) = FeedItem(
        title = title,
        link = link,
        description = description,
        pubDate = "2026-03-01",
        source = source,
        descriptionHtml = descriptionHtml,
        imageUrls = imageUrls,
    )

    @Test
    fun emptyTypes_fallsBackToDocumentText() {
        val item = feed(description = "fallback body")
        val result = NotInterestedVectorTextBuilder.buildVectorText(
            feedItem = item,
            types = emptySet(),
            note = "",
            tagContext = NotInterestedTagContext(),
        )
        assertEquals(
            buildDocumentTextForSemanticSearch(item, null).take(2000),
            result,
        )
    }

    @Test
    fun topic_includesMatchedTopicsTagsAndFavoriteSummaryTags() {
        val result = NotInterestedVectorTextBuilder.buildVectorText(
            feedItem = feed(),
            types = setOf(NotInterestedReasonType.TOPIC),
            note = "",
            tagContext = NotInterestedTagContext(
                matchedTopics = listOf("人工智能"),
                matchedTags = listOf("大模型"),
                favoriteSummaryTags = listOf("AI"),
            ),
        )
        assertTrue(result.startsWith("[主题]"))
        assertTrue(result.contains("人工智能"))
        assertTrue(result.contains("大模型"))
        assertTrue(result.contains("AI"))
    }

    @Test
    fun topic_emptyContext_omitsSegment() {
        val item = feed(description = "only content fallback")
        val result = NotInterestedVectorTextBuilder.buildVectorText(
            feedItem = item,
            types = setOf(NotInterestedReasonType.TOPIC),
            note = "",
            tagContext = NotInterestedTagContext(),
        )
        assertEquals(
            buildDocumentTextForSemanticSearch(item, null).take(2000),
            result,
        )
    }

    @Test
    fun content_includesDocumentText() {
        val item = feed(title = "标题 A", description = "正文 B")
        val result = NotInterestedVectorTextBuilder.buildVectorText(
            feedItem = item,
            types = setOf(NotInterestedReasonType.CONTENT),
            note = "",
            tagContext = NotInterestedTagContext(),
        )
        assertTrue(result.startsWith("[内容]"))
        assertTrue(result.contains("标题 A"))
        assertTrue(result.contains("正文 B"))
    }

    @Test
    fun subject_includesAuthorButNeverRssSource() {
        // v14810 优化1：SUBJECT 只保留作者线索；RSS 订阅名（source）不得进入向量文本
        val item = feed(
            source = "虎嗅",
            descriptionHtml = """<html><head><meta name="author" content="张三"></head></html>""",
        )
        val result = NotInterestedVectorTextBuilder.buildVectorText(
            feedItem = item,
            types = setOf(NotInterestedReasonType.SUBJECT),
            note = "",
            tagContext = NotInterestedTagContext(),
        )
        assertTrue(result.startsWith("[主体]"))
        assertFalse(result.contains("虎嗅"))
        assertTrue(result.contains("张三"))
    }

    @Test
    fun format_podcast() {
        val result = NotInterestedVectorTextBuilder.buildVectorText(
            feedItem = feed(),
            types = setOf(NotInterestedReasonType.FORMAT),
            note = "",
            tagContext = NotInterestedTagContext(hasPodcast = true),
        )
        assertEquals("[形式] 播客", result)
    }

    @Test
    fun format_video() {
        val result = NotInterestedVectorTextBuilder.buildVectorText(
            feedItem = feed(descriptionHtml = "<video src=\"x.mp4\"></video>"),
            types = setOf(NotInterestedReasonType.FORMAT),
            note = "",
            tagContext = NotInterestedTagContext(),
        )
        assertEquals("[形式] 视频", result)
    }

    @Test
    fun format_newsflash() {
        val result = NotInterestedVectorTextBuilder.buildVectorText(
            feedItem = feed(title = "今日快讯：新品发布"),
            types = setOf(NotInterestedReasonType.FORMAT),
            note = "",
            tagContext = NotInterestedTagContext(),
        )
        assertEquals("[形式] 快讯", result)
    }

    @Test
    fun format_imageRich() {
        val result = NotInterestedVectorTextBuilder.buildVectorText(
            feedItem = feed(
                imageUrls = listOf("a.jpg", "b.jpg", "c.jpg", "d.jpg"),
            ),
            types = setOf(NotInterestedReasonType.FORMAT),
            note = "",
            tagContext = NotInterestedTagContext(),
        )
        assertEquals("[形式] 图文", result)
    }

    @Test
    fun multiSelect_joinsSegmentsInOrdinalOrder() {
        val item = feed(source = "来源名", description = "正文")
        val result = NotInterestedVectorTextBuilder.buildVectorText(
            feedItem = item,
            types = setOf(
                NotInterestedReasonType.FORMAT,
                NotInterestedReasonType.TOPIC,
                NotInterestedReasonType.CONTENT,
            ),
            note = "",
            tagContext = NotInterestedTagContext(matchedTopics = listOf("科技")),
        )
        val lines = result.lines()
        assertEquals("[主题] 科技", lines[0])
        assertTrue(lines[1].startsWith("[内容]"))
        assertTrue(lines[2].startsWith("[形式]"))
    }

    @Test
    fun note_appendedAfterSegments() {
        val result = NotInterestedVectorTextBuilder.buildVectorText(
            feedItem = feed(),
            types = setOf(NotInterestedReasonType.TOPIC),
            note = "  不想看营销稿  ",
            tagContext = NotInterestedTagContext(matchedTopics = listOf("营销")),
        )
        assertTrue(result.contains("[主题] 营销"))
        assertTrue(result.endsWith("[用户备注] 不想看营销稿"))
    }

    @Test
    fun noteOnlyWhenSegmentsBlank_usesNoteThenFallbackIfBlank() {
        val item = feed(description = "doc fallback")
        val noteOnly = NotInterestedVectorTextBuilder.buildVectorText(
            feedItem = item,
            types = setOf(NotInterestedReasonType.TOPIC),
            note = "仅备注",
            tagContext = NotInterestedTagContext(),
        )
        assertEquals("[用户备注] 仅备注", noteOnly)
    }

    @Test
    fun cap2000_truncatesLongOutput() {
        val longBody = "长".repeat(2500)
        val item = feed(description = longBody)
        val result = NotInterestedVectorTextBuilder.buildVectorText(
            feedItem = item,
            types = setOf(NotInterestedReasonType.CONTENT),
            note = "",
            tagContext = NotInterestedTagContext(),
        )
        assertEquals(2000, result.length)
        assertTrue(result.startsWith("[内容]"))
    }

    @Test
    fun cap2000_appliesAfterNoteAppend() {
        val longBody = "x".repeat(1990)
        val item = feed(description = longBody)
        val result = NotInterestedVectorTextBuilder.buildVectorText(
            feedItem = item,
            types = setOf(NotInterestedReasonType.CONTENT),
            note = "这是一段足够长的用户备注用于触发截断",
            tagContext = NotInterestedTagContext(),
        )
        assertEquals(2000, result.length)
    }
}
