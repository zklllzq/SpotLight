package com.xmankevin.lightspot.util.display

import androidx.compose.ui.graphics.Color
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.util.time.epochMillisToRfc822PubDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayCopyHighlightTest {

    @Test
    fun keywordHighlighted_inAnnotatedString() {
        val annotated = DisplayCopyHighlight.annotatedWithKeyword(
            text = "Hello LightSpot world",
            keyword = "Light",
            highlightColor = Color.Red,
        )
        assertEquals("Hello LightSpot world", annotated.text)
        val styles = annotated.spanStyles
        assertTrue(styles.any { it.item.color == Color.Red })
    }

    @Test
    fun blankKeyword_returnsPlainText() {
        val annotated = DisplayCopyHighlight.annotatedWithKeyword(
            text = "Hello",
            keyword = "",
            highlightColor = Color.Red,
        )
        assertEquals("Hello", annotated.text)
        assertTrue(annotated.spanStyles.isEmpty())
    }
}

class DisplayCopyFeedBundleTest {

    @Test
    fun buildFormattedTitles_usesGateway() {
        val item = FeedItem(
            title = "LightSpot阅读",
            link = "https://example.com/1",
            description = "",
            pubDate = "",
            source = "test",
        )
        val titles = DisplayCopyFeedBundle.buildFormattedTitles(
            items = listOf(item),
            translations = emptyMap(),
            perItemShowOriginal = emptyMap(),
        )
        assertTrue(titles[item.link]!!.contains("LightSpot"))
    }

    @Test
    fun itemsForFormattedTitleBudget_includesRecentAndViewportLookahead() {
        val now = 1_800_000_000_000L
        fun item(title: String, ageMs: Long) = FeedItem(
            title = title,
            link = "https://example.com/$title",
            description = "",
            pubDate = epochMillisToRfc822PubDate(now - ageMs),
            source = "test",
        )
        val recent = item("recent", 3_600_000L)
        val oldTop = item("old-top", 48L * 60L * 60L * 1000L)
        val oldView = item("old-view", 72L * 60L * 60L * 1000L)
        val oldFar = item("old-far", 96L * 60L * 60L * 1000L)
        val items = listOf(recent, oldTop, oldView, oldFar)
        val budget = DisplayCopyFeedBundle.itemsForFormattedTitleBudget(
            items = items,
            nowMs = now,
            viewportStart = 2,
            viewportEnd = 2,
            lookahead = 0,
            fullListMax = 0,
        )
        val links = budget.map { it.link }.toSet()
        assertTrue(links.contains(recent.link))
        assertTrue(links.contains(oldView.link))
        assertTrue("远离视口且超过 24h 的条目不得进预算", !links.contains(oldFar.link))
        assertTrue("视口外的旧条目不得仅因靠前而进预算", !links.contains(oldTop.link))
        val withLookahead = DisplayCopyFeedBundle.itemsForFormattedTitleBudget(
            items = items,
            nowMs = now,
            viewportStart = 2,
            viewportEnd = 2,
            lookahead = 1,
            fullListMax = 0,
        ).map { it.link }.toSet()
        assertTrue(withLookahead.contains(oldTop.link))
        assertTrue(withLookahead.contains(oldFar.link))
    }

    @Test
    fun itemsForFormattedTitleBudget_smallList_returnsAll() {
        val now = 1_800_000_000_000L
        val items = (0 until 4).map { i ->
            FeedItem(
                title = "t$i",
                link = "https://example.com/$i",
                description = "",
                pubDate = epochMillisToRfc822PubDate(now - 96L * 60L * 60L * 1000L),
                source = "test",
            )
        }
        val budget = DisplayCopyFeedBundle.itemsForFormattedTitleBudget(
            items = items,
            nowMs = now,
            viewportStart = 0,
            viewportEnd = 0,
            lookahead = 0,
        )
        assertEquals(items.map { it.link }, budget.map { it.link })
    }

    @Test
    fun mergeLiveFormattedTitles_keepsPreviousInFeed() {
        val previous = mapOf(
            "https://a" to "A",
            "https://gone" to "G",
        )
        val computed = mapOf("https://b" to "B")
        val merged = DisplayCopyFeedBundle.mergeLiveFormattedTitles(
            computed = computed,
            previous = previous,
            liveLinks = listOf("https://a", "https://b"),
        )
        assertEquals("A", merged["https://a"])
        assertEquals("B", merged["https://b"])
        assertTrue("已离表条目不得残留", !merged.containsKey("https://gone"))
    }

    @Test
    fun extractSnippetContainingKeyword_findsSentence() {
        val snippet = DisplayCopyFeedBundle.extractSnippetContainingKeyword(
            text = "前言。关键词在这里。后记。",
            keyword = "关键词",
        )
        assertEquals("关键词在这里", snippet)
    }
}
