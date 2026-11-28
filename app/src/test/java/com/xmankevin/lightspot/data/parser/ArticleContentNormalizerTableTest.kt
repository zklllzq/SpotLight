package com.xmankevin.lightspot.data.parser

import com.xmankevin.lightspot.data.model.ArticleBlock
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleContentNormalizerTableTest {

    @Test
    fun fallback_does_not_flatten_table_to_paragraphs() {
        val html = """
            <table><tbody><tr><td><p>A</p></td><td><p>B</p></td></tr></tbody></table>
        """.trimIndent()
        val result = ArticleContentNormalizer.normalizeFromHtml(html)
        assertTrue(result.blocks.any { it is ArticleBlock.TableBlock })
    }
}
