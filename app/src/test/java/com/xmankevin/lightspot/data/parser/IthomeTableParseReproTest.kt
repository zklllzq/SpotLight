package com.xmankevin.lightspot.data.parser

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.util.display.DisplayArticleBlocksFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class IthomeTableParseReproTest {

    private val fixtureHtml: String by lazy {
        val snippet = javaClass.getResource("/ithome_971376_table.html")?.readText()
            ?: error("missing fixture")
        snippet
    }

    @Test
    fun ithome971376_table_produces_single_table_block() {
        val blocks = ArticleContentParser.parse(fixtureHtml, "https://www.ithome.com/0/971/376.htm")
        val tables = blocks.filterIsInstance<ArticleBlock.TableBlock>()
        assertEquals("expected exactly one TableBlock", 1, tables.size)
        val table = tables.single()
        assertTrue("header row expected", table.rows.first().isHeader || table.rows.first().cells.any {
            it.spans.filterIsInstance<SpanSegment.TextSpan>().any { s -> s.text.contains("标的物调查表") }
        })
        assertTrue("expected 6 header columns in data row", table.rows.any { row ->
            row.cells.count { it.colSpan == 1 } >= 6 || row.cells.sumOf { it.colSpan } >= 6
        })
    }

    @Test
    fun ithome971376_table_not_flattened_to_paragraph_chain() {
        val blocks = ArticleContentParser.parse(fixtureHtml, "https://www.ithome.com/0/971/376.htm")
        val paragraphs = blocks.filterIsInstance<ArticleBlock.ParagraphBlock>()
        val flatChain = paragraphs.map { p ->
            p.spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text }.trim()
        }
        val seqIdx = flatChain.indexOf("序号")
        if (seqIdx >= 0 && seqIdx + 2 < flatChain.size) {
            assertFalse(
                "table cells must not appear as consecutive Paragraph blocks",
                flatChain[seqIdx + 1].contains("作品名称") && flatChain[seqIdx + 2].contains("登记号")
            )
        }
    }

    @Test
    fun normalize_and_display_formatter_preserve_table_block() {
        val normalized = ArticleContentNormalizer.normalizeFromHtml(fixtureHtml, "https://www.ithome.com/0/971/376.htm")
        val formatted = DisplayArticleBlocksFormatter.formatBlocksForDisplay(normalized.blocks)
        assertEquals(1, formatted.filterIsInstance<ArticleBlock.TableBlock>().size)
    }

    @Test
    fun ithome971376_table_in_paragraph_container() {
        val blocks = ArticleContentParser.parse(fixtureHtml, "https://www.ithome.com/0/971/376.htm")
        assertTrue(blocks.any { it is ArticleBlock.TableBlock })
    }
}
