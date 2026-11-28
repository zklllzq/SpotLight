package com.xmankevin.lightspot.ui.article

import androidx.lifecycle.SavedStateHandle
import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleSessionPaneCacheTest {

    private fun item(n: Int) = FeedItem(
        title = "t$n",
        link = "https://lightspot.test/$n",
        description = "d",
        pubDate = "now",
        source = "src",
        descriptionHtml = "<p>" + "x".repeat(20_000) + "</p>",
    )

    @Test
    fun savedState_onlyKeepsLinks_neverFeedItemJson() {
        val handle = SavedStateHandle()
        val vm = ArticleSessionViewModel(handle)
        val a = item(1)
        vm.rememberPaneArticle(a)

        assertEquals(a, vm.paneArticleCache.value[a.link])
        val persisted = handle.get<ArrayList<String>>(ArticleSessionViewModel.KEY_PANE_ARTICLE_LINKS)
        assertEquals(listOf(a.link), persisted)
        assertTrue(handle.keys().none { it.contains("cache_json") })
        assertNull(handle.get<Any>("article_session_pane_cache_json"))
        persisted.orEmpty().forEach { assertFalse("SSH 不得含正文 HTML", it.contains("<p>")) }
    }

    @Test
    fun rememberPaneArticle_capsLinksAtMax() {
        val handle = SavedStateHandle()
        val vm = ArticleSessionViewModel(handle)
        repeat(ArticleSessionViewModel.MaxPaneArticleLinks + 3) { vm.rememberPaneArticle(item(it)) }

        assertEquals(ArticleSessionViewModel.MaxPaneArticleLinks, vm.paneArticleCache.value.size)
        val persisted = handle.get<ArrayList<String>>(ArticleSessionViewModel.KEY_PANE_ARTICLE_LINKS).orEmpty()
        assertEquals(ArticleSessionViewModel.MaxPaneArticleLinks, persisted.size)
        assertFalse(vm.paneArticleCache.value.containsKey(item(0).link))
        assertTrue(vm.paneArticleCache.value.containsKey(item(ArticleSessionViewModel.MaxPaneArticleLinks + 2).link))
    }

    @Test
    fun recreation_restoresPendingLinks_withoutFeedItemJson() {
        val handle = SavedStateHandle()
        val first = ArticleSessionViewModel(handle)
        val a = item(1)
        first.rememberPaneArticle(a)

        val restored = ArticleSessionViewModel(handle)
        assertTrue("FeedItem 不进 Bundle，重建后需经仓库懒恢复", restored.paneArticleCache.value.isEmpty())
        assertEquals(listOf(a.link), restored.persistedPaneLinks)
    }
}
