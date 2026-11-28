package com.xmankevin.lightspot.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleFullscreenGalleryArticleLinkTest {

    @Test
    fun `first mount with link does not dismiss`() {
        val (dismiss, next) = shouldDismissFullscreenGalleryOnArticleLinkChange(null, "https://a")
        assertFalse(dismiss)
        assertEquals("https://a", next)
    }

    @Test
    fun `same link remount after rotation does not dismiss`() {
        val (dismiss, next) = shouldDismissFullscreenGalleryOnArticleLinkChange(
            "https://a",
            "https://a",
        )
        assertFalse(dismiss)
        assertEquals("https://a", next)
    }

    @Test
    fun `article link change dismisses`() {
        val (dismiss, next) = shouldDismissFullscreenGalleryOnArticleLinkChange(
            "https://a",
            "https://b",
        )
        assertTrue(dismiss)
        assertEquals("https://b", next)
    }

    @Test
    fun `article close dismisses and clears bound link`() {
        val (dismiss, next) = shouldDismissFullscreenGalleryOnArticleLinkChange(
            "https://a",
            null,
        )
        assertTrue(dismiss)
        assertEquals(null, next)
    }
}
