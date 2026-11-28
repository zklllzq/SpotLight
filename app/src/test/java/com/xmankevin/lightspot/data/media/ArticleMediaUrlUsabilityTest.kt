package com.xmankevin.lightspot.data.media

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleMediaUrlUsabilityTest {

    @Test
    fun sentinel_literals_are_unusable() {
        listOf("undefined", "null", "NULL", "  n/a ", "#", "javascript:void(0)", "about:blank")
            .forEach { raw ->
                assertFalse(raw, ArticleMediaUrlUsability.isUsableMediaCandidate(raw))
            }
    }

    @Test
    fun sentinel_last_path_segment_is_unusable() {
        assertFalse(
            ArticleMediaUrlUsability.isUsableMediaCandidate("https://news.example.com/0/998/undefined"),
        )
    }

    @Test
    fun real_http_image_is_usable() {
        assertTrue(
            ArticleMediaUrlUsability.isUsableMediaCandidate(
                "https://cdn.example.com/newsuploadfiles/2026/9/cover.jpg",
            ),
        )
    }

    @Test
    fun real_poster_is_usable_and_sentinel_is_not() {
        assertTrue(
            ArticleMediaUrlUsability.isUsableRemotePoster(
                "https://cdn.example.com/uploads/hero-1200.jpg",
            ),
        )
        assertFalse(ArticleMediaUrlUsability.isUsableRemotePoster("undefined"))
        assertFalse(ArticleMediaUrlUsability.isUsableRemotePoster("https://news.example.com/0/998/undefined"))
    }
}
