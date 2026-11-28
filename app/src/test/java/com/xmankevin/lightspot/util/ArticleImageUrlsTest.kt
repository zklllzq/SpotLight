package com.xmankevin.lightspot.data.image

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleImageUrlsTest {

    @Test
    fun isLikelyGifUrl_matchesGifExtension() {
        assertTrue(ArticleImageUrls.isLikelyGifUrl("https://cdn.example.com/a.gif"))
        assertTrue(ArticleImageUrls.isLikelyGifUrl("https://cdn.example.com/a.GIF?w=1"))
    }

    @Test
    fun isLikelyGifUrl_rejectsNonGif() {
        assertFalse(ArticleImageUrls.isLikelyGifUrl("https://cdn.example.com/a.jpg"))
        assertFalse(ArticleImageUrls.isLikelyGifUrl("https://cdn.example.com/a.webp"))
        assertFalse(ArticleImageUrls.isLikelyGifUrl(""))
    }
}
