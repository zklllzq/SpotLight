package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.data.prefs.ArticleBlockCacheEntry
import com.xmankevin.lightspot.data.article.ARTICLE_BLOCK_CACHE_VERSION
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

import com.xmankevin.lightspot.data.article.ArticleDetailSnapshot
@RunWith(RobolectricTestRunner::class)
class FavoriteFeedItemRecoveryTest {

    @Test
    fun `returns null when no side cache`() {
        assertNull(FavoriteFeedItemRecovery.buildFeedItem("https://x/a", null, null))
    }

    @Test
    fun `builds from snapshot and block html`() {
        val snap = ArticleDetailSnapshot(
            link = "https://x/a",
            title = "标题",
            source = "源",
            pubDate = "Thu, 10 Jun 2026 12:00:00 +0000",
            blockJson = "[]",
            blockVersion = ARTICLE_BLOCK_CACHE_VERSION,
            favoriteOneLine = "一句话",
        )
        val block = ArticleBlockCacheEntry(
            blockJson = "[]",
            rawContentBackup = "<p>正文</p>",
        )
        val item = FavoriteFeedItemRecovery.buildFeedItem("https://x/a", snap, block)
        assertNotNull(item)
        assertEquals("标题", item!!.title)
        assertEquals("源", item.source)
        assertEquals("一句话", item.description)
        assertEquals("<p>正文</p>", item.descriptionHtml)
    }
}
