package com.xmankevin.lightspot.data.parser

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.ui.business.splitTableRowsForDisplay
import com.xmankevin.lightspot.ui.business.tableLogicalColumnCount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Ithome971389TableParseTest {

    private fun loadTable(): ArticleBlock.TableBlock {
        val html = javaClass.getResource("/ithome_971389_table.html")!!.readText()
        return ArticleContentParser.parse(html, "https://www.ithome.com/0/971/389.htm")
            .filterIsInstance<ArticleBlock.TableBlock>()
            .single()
    }

    @Test
    fun first_row_is_column_header_not_last_data_row() {
        val table = loadTable()
        assertTrue(table.rows.first().isHeader)
        assertTrue(
            table.rows.first().cells.any {
                it.spans.filterIsInstance<SpanSegment.TextSpan>().any { s -> s.text.contains("车企") }
            },
        )
        assertFalse(table.rows.last().isHeader)

        val split = splitTableRowsForDisplay(table.rows)
        assertEquals(0, split.introRows.size)
        assertEquals(1, split.columnHeaderRows.size)
        assertTrue(
            split.columnHeaderRows[0].cells.any {
                it.spans.filterIsInstance<SpanSegment.TextSpan>().any { s -> s.text.contains("销量") }
            },
        )
        assertTrue(split.bodyRows.size >= 2)
        assertTrue(
            split.bodyRows.last().cells.any {
                it.spans.filterIsInstance<SpanSegment.TextSpan>().any { s -> s.text.contains("极石") }
            },
        )
    }

    @Test
    fun byd_block_has_rowspan_on_brand_and_total_columns() {
        val table = loadTable()
        val bydStart = table.rows.indexOfFirst { row ->
            row.cells.any { cell ->
                cell.rowSpan >= 4 &&
                    cell.spans.filterIsInstance<SpanSegment.TextSpan>().any { it.text.contains("比亚迪") }
            }
        }
        assertEquals(1, bydStart)
        val bydRow = table.rows[bydStart]
        assertEquals(4, bydRow.cells.size)
        assertEquals(3, bydRow.cells.count { it.rowSpan >= 4 })
    }

    @Test
    fun logical_column_count_is_four() {
        val table = loadTable()
        assertEquals(4, tableLogicalColumnCount(table.rows))
    }
}
