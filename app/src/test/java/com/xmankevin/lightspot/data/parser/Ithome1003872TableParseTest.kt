package com.xmankevin.lightspot.data.parser

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.data.model.TableCell
import com.xmankevin.lightspot.ui.business.buildGridCells
import com.xmankevin.lightspot.ui.business.splitTableRowsForDisplay
import com.xmankevin.lightspot.ui.business.tableLogicalColumnCount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** IT 之家 1003872「核心参数对比」：空 tr 占 rowspan 位，显示/6.3 不得重叠。 */
class Ithome1003872TableParseTest {

    private fun TableCell.text(): String =
        spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text }

    private fun loadTable(): ArticleBlock.TableBlock {
        val html = javaClass.getResource("/ithome_1003872_table.html")!!.readText()
        return ArticleContentParser.parse(html, "https://www.ithome.com/1/003/872.htm")
            .filterIsInstance<ArticleBlock.TableBlock>()
            .single()
    }

    @Test
    fun keeps_ueditor_empty_spacer_rows() {
        val table = loadTable()
        assertEquals(35, table.rows.size)
        assertEquals(17, table.rows.count { it.cells.isEmpty() })
        assertEquals(3, tableLogicalColumnCount(table.rows))
    }

    @Test
    fun display_rowspan_does_not_overlap_size_cells() {
        val table = loadTable()
        val displayRow = table.rows.indexOfFirst { row ->
            row.cells.any { it.text().contains("显示") && it.rowSpan >= 4 }
        }
        assertTrue("missing 显示 rowspan", displayRow >= 0)
        assertTrue(table.rows[displayRow + 1].cells.isEmpty())
        assertTrue(table.rows[displayRow + 2].cells.isEmpty())
        assertTrue(table.rows[displayRow + 3].cells.any { it.text().contains("6.3") })

        val (infos, colCount) = buildGridCells(table.rows)
        assertEquals(3, colCount)
        val display = infos.single { it.cell.text().contains("显示") }
        assertEquals(0, display.col)
        assertEquals(4, display.rowSpan)
        val sixThree = infos.single { it.cell.text().contains("6.3") }
        val sixNine = infos.single { it.cell.text().contains("6.9") }
        assertEquals(display.row + 3, sixThree.row)
        assertEquals(1, sixThree.col)
        assertEquals(2, sixNine.col)
        assertTrue(infos.none { a ->
            infos.any { b ->
                a !== b &&
                    a.col < b.col + b.colSpan &&
                    b.col < a.col + a.colSpan &&
                    a.row < b.row + b.rowSpan &&
                    b.row < a.row + a.rowSpan
            }
        })
    }

    @Test
    fun split_body_keeps_display_span_inside_section() {
        val table = loadTable()
        val split = splitTableRowsForDisplay(table.rows)
        assertEquals(1, split.columnHeaderRows.size)
        assertTrue(split.bodyRows.isNotEmpty())
        val (bodyInfos, _) = buildGridCells(split.bodyRows)
        assertTrue(bodyInfos.all { it.row + it.rowSpan <= split.bodyRows.size })
        val display = bodyInfos.single { it.cell.text().contains("显示") }
        assertEquals(4, display.rowSpan)
        assertEquals(1, bodyInfos.single { it.cell.text().contains("6.3") }.col)
    }
}
