package com.xmankevin.lightspot.data.article.svg

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.parser.ArticleContentParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** tabernet.es：脚本填充的空 `<svg>` 光栅空白后退到原生 WebView，首个 WebView 初始化卡主线程、抢焦点。 */
class SvgDrawableContentPolicyTest {

    @Test
    fun `script filled empty svg has nothing to draw`() {
        assertFalse(SvgDrawableContentPolicy.hasDrawableContent("""<svg id="topology" role="img" aria-label="x"></svg>"""))
        assertFalse(SvgDrawableContentPolicy.hasDrawableContent("""<svg><title>t</title><desc>d</desc></svg>"""))
        assertFalse(SvgDrawableContentPolicy.hasDrawableContent("""<svg><text>  </text></svg>"""))
    }

    @Test
    fun `shapes only inside defs are not drawn`() {
        assertFalse(
            SvgDrawableContentPolicy.hasDrawableContent("""<svg><defs><path d="M0 0L10 10"/></defs></svg>"""),
        )
        assertTrue(
            SvgDrawableContentPolicy.hasDrawableContent(
                """<svg><defs><symbol id="s"><path d="M0 0"/></symbol></defs><use href="#s"/></svg>""",
            ),
        )
    }

    @Test
    fun `real drawings keep rendering`() {
        assertTrue(SvgDrawableContentPolicy.hasDrawableContent("""<svg viewBox="0 0 10 10"><g><rect width="5" height="5"/></g></svg>"""))
        assertTrue(SvgDrawableContentPolicy.hasDrawableContent("""<svg><text x="0" y="10">Hello</text></svg>"""))
        assertTrue(SvgDrawableContentPolicy.hasDrawableContent("""<svg><foreignObject><div>hi</div></foreignObject></svg>"""))
    }

    @Test
    fun `unrecognized markup falls back to rendering`() {
        assertTrue(SvgDrawableContentPolicy.hasDrawableContent("<div>not svg</div>"))
    }

    @Test
    fun `parser drops empty svg but keeps drawn svg`() {
        val html = """
            <article>
              <p>${"正文段落。".repeat(20)}</p>
              <svg id="topology" role="img" aria-label="network" width="800" height="450"></svg>
              <p>${"第二段正文。".repeat(20)}</p>
              <svg width="800" height="450" viewBox="0 0 800 450"><circle cx="100" cy="100" r="50"/></svg>
            </article>
        """.trimIndent()
        val svgs = ArticleContentParser.parse(html, "https://tabernet.es/").filterIsInstance<ArticleBlock.SvgBlock>()
        assertEquals(1, svgs.size)
        assertTrue(SvgDrawableContentPolicy.hasDrawableContent(svgs.single().svgContent))
    }
}
