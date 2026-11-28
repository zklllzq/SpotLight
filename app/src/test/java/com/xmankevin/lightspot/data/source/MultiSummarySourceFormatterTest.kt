package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.util.summary.MultiSummarySourceFormatter
class MultiSummarySourceFormatterTest {

    private fun item(link: String, title: String, description: String) = FeedItem(
        title = title,
        link = link,
        description = description,
        pubDate = "Wed, 11 Jun 2025 10:00:00 GMT",
        source = "src",
    )

    @Test
    fun formatTitleDescription_joinsTitleAndDescription() {
        val text = MultiSummarySourceFormatter.formatTitleDescription(
            listOf(
                item("a", "标题一", "描述一"),
                item("b", "标题二", "描述二"),
            ),
        )
        assertEquals("标题一\n描述一\n\n标题二\n描述二", text)
    }

    @Test
    fun formatFavoriteSummarySource_appendsOneLineSummaryAndTags() {
        val link = "https://example.com/fav"
        val text = MultiSummarySourceFormatter.formatFavoriteSummarySource(
            items = listOf(item(link, "收藏标题", "收藏描述")),
            existingSummaries = mapOf(
                link to FavoriteAutoSummaryEntry(
                    oneLineSummary = "一句话总结",
                    tags = listOf("AI", "芯片"),
                    generatedAt = 1L,
                ),
            ),
        )
        assertTrue(text.contains("收藏标题"))
        assertTrue(text.contains("收藏描述"))
        assertTrue(text.contains("一句话摘要: 一句话总结"))
        assertTrue(text.contains("标签: AI, 芯片"))
    }

    @Test
    fun formatFavoriteSummarySource_withoutEntry_titleDescriptionOnly() {
        val text = MultiSummarySourceFormatter.formatFavoriteSummarySource(
            items = listOf(item("https://example.com/x", "标题", "描述")),
            existingSummaries = emptyMap(),
        )
        assertEquals("标题\n描述", text)
        assertFalse(text.contains("一句话摘要"))
    }
}
