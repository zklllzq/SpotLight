package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.FeedDescriptionHtmlPolicy
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** 列表条目不带 HTML 时，正文部分改读存下的去标签文字，命中与条目自带 HTML 时一致。 */
class FeedKeywordSearchIndexTest {

    private val html = "<p>苹果<b>发布会</b>\n\n今晚举行</p><img src=\"x.png\">"
    private val full = FeedItem(
        title = "科技早报",
        link = "https://example.com/a",
        description = "摘要",
        pubDate = "",
        source = "src",
        descriptionHtml = html,
    )
    private val slim = full.copy(descriptionHtml = null)

    @Test
    fun slimItemWithStoredSearchText_matchesLikeInlineHtml() = runBlocking {
        val inline = FeedKeywordSearchIndex(loadSearchText = { emptyMap() })
        val stored = FeedKeywordSearchIndex(
            loadSearchText = { links -> links.associateWith { FeedDescriptionHtmlPolicy.searchText(html) } },
        )
        for (keyword in listOf("发布会", "苹果 今晚", "早报", "不存在")) {
            assertEquals(
                keyword,
                inline.searchInItems(listOf(full), keyword).map { it.link },
                stored.searchInItems(listOf(slim), keyword).map { it.link },
            )
        }
        stored.warm(listOf(slim))
        assertEquals(inline.getNormalizedText(full), stored.getNormalizedText(slim))
    }

    @Test
    fun charsInOrder_doesNotWidenKeywordRecall() = runBlocking {
        val index = FeedKeywordSearchIndex(loadSearchText = { emptyMap() })
        assertEquals(
            emptyList<String>(),
            index.searchInItems(listOf(full), "发布今晚").map { it.link },
        )
    }
}
