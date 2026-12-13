package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.data.article.ArticleImageRatioCache
import com.xmankevin.lightspot.data.model.ArticleBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleImageBlockCachedRevealTest {

    @Test
    fun failureStoreMarksAndClearsOneUrl() {
        val url = "https://example.com/unreachable.gif"
        val store = ArticleImageFailureStore()
        store.mark(url)
        store.mark("")
        assertTrue(store.isFailed(url))
        assertFalse(store.isFailed(""))
        store.clear(url)
        assertFalse(store.isFailed(url))
    }

    @Test
    fun resolveLoadPhase_cached_when_ratio_present() {
        assertEquals(
            ArticleImageLoadPhase.Cached,
            resolveArticleImageLoadPhase(cachedRatio = 1.78f, hasReliableHtmlRatio = false),
        )
    }

    @Test
    fun resolveLoadPhase_reliableHtml_on_first_visit_with_dimensions() {
        assertEquals(
            ArticleImageLoadPhase.FirstLoadReliableHtml,
            resolveArticleImageLoadPhase(cachedRatio = null, hasReliableHtmlRatio = true),
        )
    }

    @Test
    fun resolveLoadPhase_full_first_load_without_cache_or_html() {
        assertEquals(
            ArticleImageLoadPhase.FirstLoad,
            resolveArticleImageLoadPhase(cachedRatio = null, hasReliableHtmlRatio = false),
        )
    }

    @Test
    fun resolveLoadPhase_cached_when_repository_hit() {
        assertEquals(
            ArticleImageLoadPhase.Cached,
            resolveArticleImageLoadPhase(
                cachedRatio = null,
                hasReliableHtmlRatio = false,
                repositoryCached = true,
            ),
        )
    }

    @Test
    fun cached_phase_takes_priority_over_reliable_html() {
        assertEquals(
            ArticleImageLoadPhase.Cached,
            resolveArticleImageLoadPhase(cachedRatio = 1.2f, hasReliableHtmlRatio = true),
        )
    }

    @Test
    fun hasAnyIn_detects_decoded_image_in_blocks() {
        ArticleImageRatioCache.set("https://example.com/a.gif", 1.5f)
        val blocks = listOf(
            ArticleBlock.ParagraphBlock(spans = emptyList()),
            ArticleBlock.ImageBlock(url = "https://example.com/a.gif", caption = null),
        )
        assertTrue(ArticleImageRatioCache.hasAnyIn(blocks))
        assertFalse(
            ArticleImageRatioCache.hasAnyIn(
                listOf(ArticleBlock.ImageBlock(url = "https://example.com/other.gif", caption = null)),
            ),
        )
    }
}
