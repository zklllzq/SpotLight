package com.xmankevin.lightspot.data.parser

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.data.model.TableRow
import com.xmankevin.lightspot.ui.business.splitTableRowsForDisplay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * IT 之家表格表头启发式：仅 `<th>` / `firstRow` / 首个全短文案列标题行 / 分区标题行。
 */
class IthomeTableHeaderHeuristicTest {

    private fun TableRow.cellText(col: Int = 0): String =
        cells[col].spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text }

    private fun tableFrom(resource: String, link: String): ArticleBlock.TableBlock {
        val html = javaClass.getResource(resource)!!.readText()
        return ArticleContentParser.parse(html, link)
            .filterIsInstance<ArticleBlock.TableBlock>()
            .single()
    }

    private fun isMultiColumnHeaderRow(row: TableRow): Boolean =
        row.isHeader && row.cells.size >= 2 && row.cells.all { it.colSpan == 1 }

    @Test
    fun ithome971389_firstRow_is_only_multi_column_header() {
        val table = tableFrom("/ithome_971389_paragraph.html", "https://www.ithome.com/0/971/389.htm")
        val multiColumnHeaders = table.rows.filter(::isMultiColumnHeaderRow)
        assertEquals(1, multiColumnHeaders.size)
        assertTrue(multiColumnHeaders[0].cellText().contains("车企"))
        assertFalse(table.rows.last().isHeader)

        val split = splitTableRowsForDisplay(table.rows)
        assertEquals(1, split.columnHeaderRows.size)
        assertTrue(split.bodyRows.last().cells.any {
            it.spans.filterIsInstance<SpanSegment.TextSpan>().any { s -> s.text.contains("极石") }
        })
    }

    @Test
    fun ithome971376_snippet_marks_intro_section_and_single_column_header_row() {
        val table = tableFrom("/ithome_971376_intro_snippet.html", "https://www.ithome.com/0/971/376.htm")
        val columnHeader = table.rows.first { row ->
            row.isHeader && row.cells.size == 6 && row.cells.all { it.colSpan == 1 }
        }
        assertTrue(columnHeader.cells.any { it.spans.filterIsInstance<SpanSegment.TextSpan>().any { s -> s.text.contains("序号") } })
        assertFalse(table.rows[1].isHeader)
        assertTrue(table.rows[0].isHeader)
        assertTrue(table.rows.last().isHeader)
        assertFalse(table.rows.last().cells[0].colSpan == 1 && table.rows.last().cells.size >= 2)

        val split = splitTableRowsForDisplay(table.rows)
        assertTrue(split.introRows.isNotEmpty())
        assertEquals(1, split.columnHeaderRows.size)
        assertTrue(split.bodyRows.isNotEmpty())
    }

    @Test
    fun ithome971376_full_fixture_still_has_single_six_column_header() {
        val table = tableFrom("/ithome_971376_table.html", "https://www.ithome.com/0/971/376.htm")
        val sixColHeaders = table.rows.filter { row ->
            row.isHeader && row.cells.size == 6 && row.cells.all { it.colSpan == 1 }
        }
        assertEquals(1, sixColHeaders.size)
    }

    @Test
    fun later_short_label_row_is_not_promoted_to_column_header() {
        val html = """
            <div id="paragraph">
              <table><tbody>
                <tr class="firstRow"><td><p>列 A</p></td><td><p>列 B</p></td></tr>
                <tr><td><p>1</p></td><td><p>100 亿</p></td></tr>
                <tr><td><p>标签</p></td><td><p>说明</p></td></tr>
              </tbody></table>
            </div>
        """.trimIndent()
        val table = ArticleContentParser.parse(html, "https://www.ithome.com/0/971/389.htm")
            .filterIsInstance<ArticleBlock.TableBlock>().single()
        assertTrue(table.rows[0].isHeader)
        assertFalse(table.rows[1].isHeader)
        assertFalse("later short pair must not become column header", table.rows[2].isHeader)
        assertEquals(1, table.rows.count(::isMultiColumnHeaderRow))
    }

    @Test
    fun thead_disables_short_text_heuristic_on_body_rows() {
        val html = """
            <div id="paragraph">
              <table>
                <thead><tr><th>指标</th><th>数值</th></tr></thead>
                <tbody>
                  <tr><td><p>营收</p></td><td><p>100 亿</p></td></tr>
                  <tr><td><p>标签</p></td><td><p>说明</p></td></tr>
                </tbody>
              </table>
            </div>
        """.trimIndent()
        val table = ArticleContentParser.parse(html, "https://www.ithome.com/0/971/376.htm")
            .filterIsInstance<ArticleBlock.TableBlock>().single()
        assertEquals(3, table.rows.size)
        assertTrue(table.rows[0].isHeader)
        assertFalse(table.rows[1].isHeader)
        assertFalse(table.rows[2].isHeader)
        assertEquals(1, table.rows.count(::isMultiColumnHeaderRow))
    }

    @Test
    fun first_short_text_row_without_firstRow_class_becomes_column_header() {
        val html = """
            <div id="paragraph">
              <table><tbody>
                <tr><td><p>参数</p></td><td><p>配置</p></td></tr>
                <tr><td><p>CPU</p></td><td><p>M4</p></td></tr>
              </tbody></table>
            </div>
        """.trimIndent()
        val table = ArticleContentParser.parse(html, "https://www.ithome.com/0/971/376.htm")
            .filterIsInstance<ArticleBlock.TableBlock>().single()
        assertTrue(table.rows[0].isHeader)
        assertFalse(table.rows[1].isHeader)
    }
}
