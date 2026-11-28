package com.xmankevin.lightspot.data.article.autocache

import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleContentAutoCacheSelectionTest {

    @Test
    fun `候选筛选仅保留近7天并按时间倒序且最多50条`() {
        val now = 1_700_000_000_000L
        val inWindow = (1..60).map { i ->
            feed("https://news.example/in-$i", now - i * 60_000L)
        }
        val outWindow = listOf(
            feed("https://news.example/old-1", now - 8L * 24 * 60 * 60 * 1000),
            feed("https://news.example/old-2", now - 30L * 24 * 60 * 60 * 1000)
        )
        val selected = ArticleContentAutoCache.selectEligibleItemsForRun(inWindow + outWindow, now)

        assertEquals(50, selected.size)
        assertTrue(selected.none { it.link.contains("/old-") })
        assertEquals("https://news.example/in-1", selected.first().link)
        assertEquals("https://news.example/in-50", selected.last().link)
    }

    @Test
    fun `空列表返回空候选`() {
        assertTrue(ArticleContentAutoCache.selectEligibleItemsForRun(emptyList(), 1_700_000_000_000L).isEmpty())
    }

    @Test
    fun `已知WAF_host在近7天窗口内优先占保底名额`() {
        val now = 1_700_000_000_000L
        // 更新的普通源占满前 50；更旧的 Ars 若不加权会被挤出
        val freshOther = (1..50).map { i ->
            feed("https://other.example/n-$i", now - i * 60_000L)
        }
        val olderArs = (1..10).map { i ->
            feed("https://arstechnica.com/a-$i", now - (100 + i) * 60_000L)
        }
        val selected = ArticleContentAutoCache.selectEligibleItemsForRun(
            freshOther + olderArs,
            now,
            priorityHosts = setOf("arstechnica.com"),
            prioritySlots = 15,
        )
        assertEquals(50, selected.size)
        val arsCount = selected.count { it.link.contains("arstechnica.com") }
        assertEquals(10, arsCount)
        assertTrue(selected.take(10).all { it.link.contains("arstechnica.com") })
    }

    private fun feed(link: String, epochMs: Long): FeedItem = FeedItem(
        title = link,
        link = link,
        description = "",
        pubDate = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
            .format(java.util.Date(epochMs)),
        source = "src"
    )
}
