package com.xmankevin.lightspot.data.image

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class FeedCoverImageCacheKeysTest {

    @Test
    fun forHttpCoverUrl_usesSingleCanonicalKey() {
        val url = "https://cdn.example.com/cover.jpg"
        val key = FeedCoverImageCacheKeys.forHttpCoverUrl(url)
        assertEquals("feed_cover_v1|$url", key)
        assertFalse(key.endsWith("|ref"))
    }

    @Test
    fun forHttpCoverUrl_trimsWhitespace() {
        assertEquals(
            "feed_cover_v1|https://cdn.example.com/x.jpg",
            FeedCoverImageCacheKeys.forHttpCoverUrl("  https://cdn.example.com/x.jpg  "),
        )
    }
}
