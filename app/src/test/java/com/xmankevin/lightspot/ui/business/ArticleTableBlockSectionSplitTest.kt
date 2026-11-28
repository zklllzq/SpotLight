package com.xmankevin.lightspot.ui.business

import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.data.model.TableCell
import com.xmankevin.lightspot.data.model.TableRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleTableBlockSectionSplitTest {

    private fun cell(text: String, colSpan: Int = 1, rowSpan: Int = 1) = TableCell(
        spans = listOf(SpanSegment.TextSpan(text = text)),
        colSpan = colSpan,
        rowSpan = rowSpan,
    )

    private fun headerRow(vararg texts: String) = TableRow(
        cells = texts.map { cell(it) },
        isHeader = true,
    )

    private fun bodyRow(vararg texts: String) = TableRow(
        cells = texts.map { cell(it) },
        isHeader = false,
    )

    private fun GridCellInfo.plain(): String =
        cell.spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text }

    @Test
    fun ithome971376_like_split_puts_label_rows_in_intro() {
        val html = javaClass.getResource("/ithome_971376_table.html")!!.readText()
        val blocks = com.xmankevin.lightspot.data.parser.ArticleContentParser.parse(
            html,
            "https://www.ithome.com/0/971/376.htm",
        )
        val table = blocks.filterIsInstance<com.xmankevin.lightspot.data.model.ArticleBlock.TableBlock>().single()
        val split = splitTableRowsForDisplay(table.rows)
        assertTrue(split.introRows.size >= 5)
        assertEquals(1, split.columnHeaderRows.size)
        assertTrue(split.columnHeaderRows[0].cells.any {
            it.spans.filterIsInstance<SpanSegment.TextSpan>().any { s -> s.text.contains("序号") }
        })
        assertTrue(split.bodyRows.isNotEmpty())
        assertTrue(
            split.introRows.any { row ->
                row.cells.size == 2 &&
                    row.cells[0].spans.filterIsInstance<SpanSegment.TextSpan>()
                        .any { it.text.contains("拍品名称") }
            },
        )
    }

    @Test
    fun simple_th_header_table_splits_column_header_only() {
        val rows = listOf(
            headerRow("名称", "数值"),
            bodyRow("营收", "100 亿"),
        )
        val split = splitTableRowsForDisplay(rows)
        assertEquals(emptyList<TableRow>(), split.introRows)
        assertEquals(1, split.columnHeaderRows.size)
        assertEquals(1, split.bodyRows.size)
    }

    @Test
    fun no_column_header_falls_back_to_first_body_index() {
        val rows = listOf(
            TableRow(cells = listOf(cell("标题", colSpan = 2)), isHeader = true),
            bodyRow("A", "B"),
        )
        val split = splitTableRowsForDisplay(rows)
        assertEquals(0, split.introRows.size)
        assertEquals(1, split.columnHeaderRows.size)
        assertTrue(
            split.columnHeaderRows[0].cells[0].spans
                .filterIsInstance<SpanSegment.TextSpan>()
                .any { it.text.contains("标题") },
        )
        assertEquals(1, split.bodyRows.size)
    }

    @Test
    fun mid_row_occupancy_hole_places_following_cell_after_rowspan() {
        val rows = listOf(
            TableRow(
                cells = listOf(cell("A"), cell("B", rowSpan = 2), cell("C")),
                isHeader = false,
            ),
            TableRow(
                cells = listOf(cell("D"), cell("E")),
                isHeader = false,
            ),
        )
        val (infos, colCount) = buildGridCells(rows)
        assertEquals(3, colCount)
        assertEquals(0, infos.single { it.plain() == "D" }.col)
        assertEquals(2, infos.single { it.plain() == "E" }.col)
        assertEquals(1, infos.single { it.plain() == "B" }.col)
    }

    @Test
    fun empty_spacer_row_has_zero_base_height_and_span_rect_covers_rowspan() {
        val rows = listOf(
            TableRow(cells = listOf(cell("左", rowSpan = 3), cell("上")), isHeader = false),
            TableRow(cells = emptyList(), isHeader = false),
            TableRow(cells = listOf(cell("下")), isHeader = false),
        )
        val (infos, colCount) = buildGridCells(rows)
        assertEquals(2, colCount)
        assertEquals(0, tableGridRowBaseHeightPx(rows[1], minRowPx = 24))
        assertEquals(24, tableGridRowBaseHeightPx(rows[0], minRowPx = 24))
        assertEquals(listOf(0, 2), tableGridRowspanExpandableIndices(rows, 0, 3))
        val left = infos.single { it.plain() == "左" }
        val down = infos.single { it.plain() == "下" }
        assertEquals(0, left.col)
        assertEquals(1, down.col)
        val rects = tableGridCellSpanRects(
            colWidths = intArrayOf(10, 20),
            rowHeights = intArrayOf(8, 0, 12),
            cells = infos,
        )
        val leftRect = rects[infos.indexOf(left)]
        assertEquals(0, leftRect.left)
        assertEquals(10, leftRect.right)
        assertEquals(0, leftRect.top)
        assertEquals(20, leftRect.bottom)
        val downRect = rects[infos.indexOf(down)]
        assertEquals(10, downRect.left)
        assertEquals(30, downRect.right)
        assertEquals(8, downRect.top)
        assertEquals(20, downRect.bottom)
    }

    @Test
    fun rowspan_past_section_end_is_clipped() {
        val rows = listOf(
            bodyRow("a", "b"),
            TableRow(
                cells = listOf(
                    cell("跨段", rowSpan = 8),
                    cell("x"),
                ),
                isHeader = false,
            ),
        )
        val (infos, _) = buildGridCells(rows)
        assertTrue(infos.all { it.row + it.rowSpan <= rows.size })
        assertEquals(1, clippedTableRowSpan(1, 8, 2))
        assertEquals(2, clippedTableRowSpan(0, 8, 2))
    }

    @Test
    fun split_sections_share_same_logical_column_count_as_full_table() {
        val html = javaClass.getResource("/ithome_971376_table.html")!!.readText()
        val table = com.xmankevin.lightspot.data.parser.ArticleContentParser.parse(
            html,
            "https://www.ithome.com/0/971/376.htm",
        ).filterIsInstance<com.xmankevin.lightspot.data.model.ArticleBlock.TableBlock>().single()
        val split = splitTableRowsForDisplay(table.rows)
        val fullCols = tableLogicalColumnCount(table.rows)
        assertEquals(6, fullCols)
        assertEquals(fullCols, tableLogicalColumnCount(split.introRows))
        assertEquals(fullCols, tableLogicalColumnCount(split.columnHeaderRows))
        assertEquals(fullCols, tableLogicalColumnCount(split.bodyRows))
    }
}
