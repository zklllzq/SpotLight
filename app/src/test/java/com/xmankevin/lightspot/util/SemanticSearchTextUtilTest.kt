package com.xmankevin.lightspot.data.search

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.search.buildDocumentTextForSemanticSearch
import org.junit.Assert.assertTrue
import org.junit.Test

class SemanticSearchTextUtilTest {

    @Test
    fun short_base_merges_description_html_plain_text() {
        val html = "<p>更长正文段落用于向量检索不应只有 RSS 一行摘要</p>"
        val item = FeedItem(
            title = "短标题",
            link = "https://ex.com/1",
            description = "短摘",
            pubDate = "",
            source = "s",
            descriptionHtml = html,
        )
        val text = buildDocumentTextForSemanticSearch(item, entry = null)
        assertTrue(text.contains("短标题"))
        assertTrue(text.contains("短摘"))
        assertTrue(text.contains("更长正文段落"))
    }

    @Test
    fun long_base_skips_html_merge() {
        val longDesc = "x".repeat(250)
        val item = FeedItem(
            title = "T",
            link = "https://ex.com/2",
            description = longDesc,
            pubDate = "",
            source = "s",
            descriptionHtml = "<p>不应并入</p>",
        )
        val text = buildDocumentTextForSemanticSearch(item, entry = null)
        assertTrue(text.contains(longDesc))
        assertTrue(!text.contains("不应并入"))
    }
}
