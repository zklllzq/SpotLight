package com.xmankevin.lightspot.data.article.svg

import org.junit.Assert.assertEquals
import org.junit.Test

class ArticleSvgRendererTest {

    @Test
    fun articleSvgTargetWidthPx_doublesViewportAndCapsAtMaxEdge() {
        assertEquals(800, ArticleSvgRenderer.articleSvgTargetWidthPx(400))
        assertEquals(ArticleSvgRenderer.MAX_RASTER_EDGE_PX, ArticleSvgRenderer.articleSvgTargetWidthPx(3000))
    }

    @Test
    fun articleSvgTargetWidthPx_coercesNonPositiveViewportToOne() {
        assertEquals(2, ArticleSvgRenderer.articleSvgTargetWidthPx(0))
    }
}
