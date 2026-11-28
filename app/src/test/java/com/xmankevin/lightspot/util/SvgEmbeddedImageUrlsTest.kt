package com.xmankevin.lightspot.data.article.svg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SvgEmbeddedImageUrlsTest {

    @Test
    fun preferredRasterUrl_extractsImageHrefFromInlineSvg() {
        val markup = """
            <svg xmlns="http://www.w3.org/2000/svg" width="1280" height="720">
              <image href="https://cdn.arstechnica.net/wp-content/uploads/2026/06/mac-ui.jpg" width="1280" height="720"/>
            </svg>
        """.trimIndent()
        assertEquals(
            "https://cdn.arstechnica.net/wp-content/uploads/2026/06/mac-ui.jpg",
            SvgEmbeddedImageUrls.preferredRasterUrl(markup),
        )
    }

    @Test
    fun preferredRasterUrl_supportsXlinkHref() {
        val markup = """<svg><image xlink:href="https://cdn.example.com/a.png"/></svg>"""
        assertEquals("https://cdn.example.com/a.png", SvgEmbeddedImageUrls.preferredRasterUrl(markup))
    }

    @Test
    fun preferredRasterUrl_nullWhenNoExternalImage() {
        val markup = """<svg xmlns="http://www.w3.org/2000/svg"><rect width="10" height="10" fill="red"/></svg>"""
        assertNull(SvgEmbeddedImageUrls.preferredRasterUrl(markup))
    }

    @Test
    fun extractHttpUrls_ignoresNonHttp() {
        val markup = """<svg><image href="#local"/><image href="https://cdn.example.com/x.webp"/></svg>"""
        assertEquals(listOf("https://cdn.example.com/x.webp"), SvgEmbeddedImageUrls.extractHttpUrls(markup))
    }

    @Test
    fun isLikelyArticleRaster_detectsWpUploads() {
        assertTrue(
            SvgEmbeddedImageUrls.isLikelyArticleRaster(
                "https://cdn.arstechnica.net/wp-content/uploads/2026/06/foo.jpg",
            ),
        )
    }
}
