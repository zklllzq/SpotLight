package com.xmankevin.lightspot.data.parser

import org.junit.Assert.assertEquals
import org.junit.Test

class ArticleContentParserSrcSetSvgTest {

    @Test
    fun srcset_only_svg_is_kept() {
        val srcset = "https://cdn.example.com/icon.svg 40w"
        assertEquals(
            "https://cdn.example.com/icon.svg",
            ArticleContentParser.pickBestRasterFromSrcSet(srcset),
        )
    }

    @Test
    fun srcset_prefers_raster_over_svg() {
        val srcset = "https://cdn.example.com/icon.svg 40w, https://cdn.example.com/photo.jpg 800w"
        assertEquals(
            "https://cdn.example.com/photo.jpg",
            ArticleContentParser.pickBestRasterFromSrcSet(srcset),
        )
    }
}
