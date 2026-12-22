package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PreferRicherRssBodyTest {

    @Test
    fun shortCacheMarkedFullYieldsToLongerRss() = runBlocking {
        val teaser = listOf(paragraph("导语只有一句，配一张图。"))
        val rss = listOf(
            ArticleBlock.HeadingBlock(level = 2, spans = listOf(SpanSegment.TextSpan("哈苏"))),
            ArticleBlock.ImageBlock(url = "https://img.example/hero.jpg"),
        ) + List(6) { paragraph("爱范儿正文第${it}段。".repeat(12)) }
        val chosen = preferRicherRssBody(teaser to true, { rss }, "哈苏")
        assertSame(rss, chosen?.first)
        assertTrue(chosen?.second == true)
    }

    @Test
    fun incompleteFullTextFlagIsClearedWhenRssIsNotRicher() = runBlocking {
        val teaser = listOf(paragraph("导语只有一句。"))
        val chosen = preferRicherRssBody(teaser to true, { teaser }, "哈苏")
        assertSame(teaser, chosen?.first)
        assertFalse(chosen?.second == true)
    }

    @Test
    fun completeCacheStaysWithoutParsingRss() = runBlocking {
        val full = listOf(
            ArticleBlock.HeadingBlock(level = 2, spans = listOf(SpanSegment.TextSpan("标题"))),
            ArticleBlock.ImageBlock(url = "https://img.example/a.jpg"),
        ) + List(6) { paragraph("这是一段足够长的正文，用来确认完整文章不会被订阅源摘要换掉。".repeat(8)) }
        val cached = full to true
        var rssReads = 0
        val chosen = preferRicherRssBody(cached, {
            rssReads++
            listOf(paragraph("更短的订阅源。"))
        }, "标题")
        assertEquals(cached, chosen)
        assertEquals(0, rssReads)
    }

    private fun paragraph(text: String) = ArticleBlock.ParagraphBlock(listOf(SpanSegment.TextSpan(text)))
}
