package com.xmankevin.lightspot.data.article.svg

import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleSvgRendererHtmlTest {

    @Test
    fun buildInlineSvgHtml_embedsMarkupAndViewport() {
        val markup = """<svg xmlns="http://www.w3.org/2000/svg" width="100" height="50"><rect width="100" height="50" fill="red"/></svg>"""
        val html = ArticleSvgRenderer.buildInlineSvgHtml(markup, isDark = false)
        assertTrue(html.contains(markup))
        assertTrue(html.contains("viewport"))
    }

    @Test
    fun buildInlineSvgHtml_darkModeAddsFilter() {
        val html = ArticleSvgRenderer.buildInlineSvgHtml("<svg></svg>", isDark = true)
        assertTrue(html.contains("invert"))
    }
}
