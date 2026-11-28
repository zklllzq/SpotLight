package com.xmankevin.lightspot.data.parser

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleBodyContentSelectorsTest {

    @Test
    fun `解析器选择器与探针选择器同源且探针额外包含 article`() {
        assertTrue(ArticleBodyContentSelectors.cssSelectors.contains(".post-content"))
        assertTrue(ArticleBodyContentSelectors.cssSelectors.contains("article.c-article-content"))
        assertFalse(ArticleBodyContentSelectors.cssSelectors.contains("article"))
        assertTrue(ArticleBodyContentSelectors.probeCssSelectors.contains("article"))
        assertTrue(
            ArticleBodyContentSelectors.probeCssSelectors.containsAll(
                ArticleBodyContentSelectors.cssSelectors,
            ),
        )
    }

    @Test
    fun `Ars 与爱范儿类 DOM 标记可被验收`() {
        assertTrue(
            ArticleBodyContentSelectors.htmlContainsBodyMarker(
                """<html><body><article class="post-content"><p>hi</p></article></body></html>""",
            ),
        )
        assertTrue(
            ArticleBodyContentSelectors.htmlContainsBodyMarker(
                """<html><body><article class="c-article-content"><p>hi</p></article></body></html>""",
            ),
        )
        assertTrue(
            ArticleBodyContentSelectors.htmlContainsBodyMarker(
                """<html><body><div class="tmt-post-content"><p>hi</p></div></body></html>""",
            ),
        )
    }

    @Test
    fun `challenge 页无正文标记`() {
        assertFalse(
            ArticleBodyContentSelectors.htmlContainsBodyMarker(
                """
                <html><body>
                <script src="https://token.awswaf.com/challenge.js"></script>
                <div id="challenge-container"></div>
                </body></html>
                """.trimIndent(),
            ),
        )
    }

    @Test
    fun `探针脚本覆盖多候选选择器并以 textContent 取最长`() {
        val script = ArticleBodyContentSelectors.textLengthProbeScript()
        assertTrue(script.contains("querySelectorAll"))
        assertTrue(script.contains("textContent"))
        assertTrue(script.contains(".post-content"))
        assertTrue(script.contains("article.c-article-content"))
        assertTrue(script.contains("'article'"))
        assertFalse(script.contains("innerText"))
    }
}
