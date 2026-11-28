package com.xmankevin.lightspot.data.image

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleImageCacheKeysTest {

    @Test
    fun previewKey_includesScreenWidth() {
        val url = "https://example.com/a.jpg"
        assertEquals("img_${url}_preview_1080", ArticleImageCacheKeys.preview(url, 1080))
        assertNotEquals(
            ArticleImageCacheKeys.preview(url, 1080),
            ArticleImageCacheKeys.preview(url, 1440),
        )
    }

    @Test
    fun fullKey_isStableWithoutSize() {
        val url = "https://example.com/a.jpg"
        assertEquals("img_${url}_full", ArticleImageCacheKeys.full(url))
    }

    @Test
    fun coilKeysForHttpImageUrl_includesCustomPanePreviewWidth() {
        val url = "https://example.com/a.gif"
        val keys = ArticleImageCacheKeys.coilKeysForHttpImageUrl(url)
        assertTrue(ArticleImageCacheKeys.preview(url, 1205) in keys)
        assertTrue(ArticleImageCacheKeys.full(url) in keys)
    }

    @Test
    fun coilKeysForHttpImageUrl_usesSparseSamples_notDenseRange() {
        assertTrue(ArticleImageCacheKeys.previewKeepWidthSamplesPx.size <= 40)
        val url = "https://example.com/a.jpg"
        assertTrue(ArticleImageCacheKeys.coilKeysForHttpImageUrl(url).size <= 41)
    }
}
