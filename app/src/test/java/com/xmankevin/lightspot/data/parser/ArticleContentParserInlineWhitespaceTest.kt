package com.xmankevin.lightspot.data.parser

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleContentParserInlineWhitespaceTest {

    @Test
    fun ithome_tougao_user_div_with_sibling_anchors_single_paragraph() {
        val html =
            """<div class="content"><div class='tougao-user' >感谢IT之家网友 <a href='https://m.ithome.com/u1'>西窗</a>、<a href='https://m.ithome.com/u2'>麻辣清补凉</a> 的线索投递！</div></div>"""
        val blocks = ArticleContentParser.parse(html, "https://www.ithome.com/0/943/599.htm")
        val paras = blocks.filterIsInstance<ArticleBlock.ParagraphBlock>()
        assertEquals(1, paras.size)
        val flat = paras.single().spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text }
        assertFalse(flat.contains('\n'))
        assertTrue(flat.contains("西窗"))
        assertTrue(flat.contains("麻辣清补凉"))
        assertTrue(flat.contains("、"))
    }

    @Test
    fun ithome_style_clue_line_br_between_anchor_flows_as_single_line() {
        val html = """<div class="content"><p>感谢IT之家网友<br /><a href="https://example.com/u">不一样的体验</a><br />的线索投递！</p></div>"""
        val blocks = ArticleContentParser.parse(html, "https://www.ithome.com/0/944/153.htm")
        val p = blocks.filterIsInstance<ArticleBlock.ParagraphBlock>().single()
        val flat = p.spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text }
        assertFalse(flat.contains('\n'))
        assertEquals("感谢IT之家网友 不一样的体验 的线索投递！", flat.replace("\u00A0", " "))
    }

    @Test
    fun newline_in_source_between_tags_collapses_to_spaces_in_one_paragraph() {
        val html = """<div class="content"><p>感谢IT之家网友
<a href="https://example.com/u">不一样的体验</a>
的线索投递！</p></div>"""
        val blocks = ArticleContentParser.parse(html, "https://www.ithome.com/")
        val p = blocks.filterIsInstance<ArticleBlock.ParagraphBlock>().single()
        val flat = p.spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text }
        assertFalse(flat.contains('\n'))
        assertTrue(flat.contains("网友"))
        assertTrue(flat.contains("不一样的体验"))
        assertTrue(flat.contains("的线索投递"))
    }

    @Test
    fun pre_wrap_paragraph_keeps_literal_newline_from_br() {
        val html =
            """<div class="content"><p style="white-space: pre-wrap">第一行<br />第二行</p></div>"""
        val blocks = ArticleContentParser.parse(html, "https://example.com/")
        val p = blocks.filterIsInstance<ArticleBlock.ParagraphBlock>().single()
        val joined = buildString {
            for (s in p.spans) {
                when (s) {
                    is SpanSegment.TextSpan -> append(s.text)
                    else -> {}
                }
            }
        }
        assertTrue(joined.contains('\n'))
        assertTrue(p.spans.any { it is SpanSegment.TextSpan && it.preserveWhitespace })
    }
}
