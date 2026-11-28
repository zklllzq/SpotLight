package com.xmankevin.lightspot.ui.business

import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.data.model.TableCell
import com.xmankevin.lightspot.data.model.TableRow

/*
 * 文章表格列布局测算：按列标题分级最大宽（序号窄 / 备注宽）、inline 图列下限、
 * 跨列单元格分摊、单行宽度测量与单元格文字对齐解析。纯测算，不含 Compose 布局节点；
 * 由 [ArticleTableBlock.kt] 的 TableGridLayout 与 ArticleBlockList 共享列宽路径消费。
 */

internal enum class TableColumnWidthTier(val maxDp: Dp) {
    Narrow(TableColumnMaxWidthNarrow),
    Default(TableColumnMaxWidthDefault),
    Wide(TableColumnMaxWidthWide),
}

private fun tableCellPlainText(cell: TableCell): String =
    cell.spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text }.trim()

private fun tableCellHasInlineImage(cell: TableCell): Boolean =
    cell.spans.any { it is SpanSegment.InlineImageSpan }

/** inline 图单元格内容宽（图展示宽 + 左右 padding），无图返回 0。 */
private fun tableCellInlineImageContentWidthPx(
    cell: TableCell,
    density: Density,
    horizontalPaddingPx: Int,
): Int {
    if (!tableCellHasInlineImage(cell)) return 0
    val imagePx = with(density) { TableInlineImageDisplayWidth.roundToPx() }
    return imagePx + horizontalPaddingPx
}

private fun tableInlineImageColumnMinWidthDp(): Dp =
    TableInlineImageDisplayWidth + TableCellHorizontalPadding * 2

private fun capColumnWidthsPerColumn(
    colWidths: IntArray,
    minCellPx: Int,
    maxCellPxPerCol: IntArray,
): IntArray = IntArray(colWidths.size) { index ->
    val maxPx = maxCellPxPerCol.getOrElse(index) { maxCellPxPerCol.lastOrNull() ?: minCellPx }
    colWidths[index].coerceIn(minCellPx, maxPx)
}

private fun spanMaxWidthPx(col: Int, colSpan: Int, colCount: Int, maxCellPxPerCol: IntArray): Int =
    (col until minOf(col + colSpan, colCount)).sumOf { maxCellPxPerCol[it] }

private fun resolveColumnHeaderRowForSizing(rows: List<TableRow>): TableRow? {
    val split = splitTableRowsForDisplay(rows)
    split.columnHeaderRows.firstOrNull()?.let { return it }
    return rows.firstOrNull(::isTableColumnHeaderRow)
}

private fun headerLabelsByLogicalColumn(headerRow: TableRow, colCount: Int): Array<String?> {
    val labels = arrayOfNulls<String>(colCount)
    var col = 0
    for (cell in headerRow.cells) {
        val colSpan = cell.colSpan.coerceAtLeast(1)
        val text = tableCellPlainText(cell)
        for (c in col until minOf(col + colSpan, colCount)) {
            labels[c] = text
        }
        col += colSpan
    }
    return labels
}

private fun classifyColumnWidthTier(label: String?, colIndex: Int, colCount: Int): TableColumnWidthTier {
    val normalized = label?.trim()?.lowercase().orEmpty()
    if (normalized.isNotEmpty()) {
        if (isNarrowColumnHeader(normalized)) return TableColumnWidthTier.Narrow
        if (isWideColumnHeader(normalized)) return TableColumnWidthTier.Wide
    }
    return TableColumnWidthTier.Default
}

private fun isNarrowColumnHeader(normalized: String): Boolean {
    if (normalized in NARROW_COLUMN_HEADER_EXACT) return true
    return NARROW_COLUMN_HEADER_KEYWORDS.any { normalized.contains(it) }
}

private fun isWideColumnHeader(normalized: String): Boolean {
    if (normalized in WIDE_COLUMN_HEADER_EXACT) return true
    return WIDE_COLUMN_HEADER_KEYWORDS.any { normalized.contains(it) }
}

private val NARROW_COLUMN_HEADER_EXACT = setOf(
    "序号", "编号", "项次", "#", "no", "no.",
)

private val NARROW_COLUMN_HEADER_KEYWORDS = listOf(
    "序号",
    "编号",
)

private val WIDE_COLUMN_HEADER_EXACT = setOf(
    "备注",
    "说明",
    "附注",
    "内容",
    "描述",
    "remark",
    "remarks",
    "notes",
    "note",
    "content",
    "description",
)

private val WIDE_COLUMN_HEADER_KEYWORDS = listOf(
    "备注",
    "说明",
    "附注",
    "内容",
    "描述",
)

/** 按列标题文案推断各逻辑列的最大宽度（序号列更窄、备注列更宽）；含 inline 图的列不低于图展示宽。 */
internal fun resolveTableColumnMaxWidthsDp(rows: List<TableRow>, colCount: Int): Array<Dp> {
    if (colCount <= 0) return emptyArray()
    val headerRow = resolveColumnHeaderRowForSizing(rows)
    val labels = headerRow?.let { headerLabelsByLogicalColumn(it, colCount) } ?: arrayOfNulls(colCount)
    val maxWidths = Array(colCount) { col ->
        classifyColumnWidthTier(labels[col], col, colCount).maxDp
    }
    val inlineImageMinDp = tableInlineImageColumnMinWidthDp()
    val (cellInfos, _) = buildGridCells(rows)
    cellInfos.forEach { info ->
        if (!tableCellHasInlineImage(info.cell)) return@forEach
        if (info.colSpan == 1 && info.col < colCount) {
            if (maxWidths[info.col] < inlineImageMinDp) {
                maxWidths[info.col] = inlineImageMinDp
            }
        }
    }
    return maxWidths
}

private fun resolveTableColumnMaxWidthsPx(
    rows: List<TableRow>,
    colCount: Int,
    density: Density,
): IntArray = resolveTableColumnMaxWidthsDp(rows, colCount).map { with(density) { it.roundToPx() } }.toIntArray()

private fun tableCellSingleLineWidthPx(
    cell: TableCell,
    emphasized: Boolean,
    baseStyle: TextStyle,
    textMeasurer: TextMeasurer,
): Int {
    val text = tableCellPlainText(cell)
    if (text.isEmpty()) return 0
    val style = if (emphasized) baseStyle.copy(fontWeight = FontWeight.SemiBold) else baseStyle
    return textMeasurer.measure(
        text = text,
        style = style,
        maxLines = 1,
        softWrap = false,
    ).size.width
}

private fun tableCellTextNeedsWrap(
    cell: TableCell,
    emphasized: Boolean,
    baseStyle: TextStyle,
    textMeasurer: TextMeasurer,
    innerWidthPx: Int,
): Boolean {
    if (innerWidthPx <= 0) return false
    return tableCellSingleLineWidthPx(cell, emphasized, baseStyle, textMeasurer) > innerWidthPx
}

internal fun resolveTableCellTextAlign(
    cell: TableCell,
    visual: TableCellVisual,
    isColumnHeaderCell: Boolean,
    emphasized: Boolean,
    innerWidthPx: Int,
    baseStyle: TextStyle,
    textMeasurer: TextMeasurer,
): TextAlign? {
    if (tableCellHasInlineImage(cell)) {
        intToTextAlign(cell.textAlign)?.let { return it }
        return TextAlign.Start
    }
    val needsWrap = tableCellTextNeedsWrap(cell, emphasized, baseStyle, textMeasurer, innerWidthPx)
    if (needsWrap) return TextAlign.Start
    intToTextAlign(cell.textAlign)?.let { return it }
    if (visual.sectionTitle || visual.labelCell || isColumnHeaderCell) return TextAlign.Center
    return null
}

/** 基于整表全部单元格内容统一测算列宽，供 intro / 列标题 / 表体共用。 */
internal fun measureTableColumnWidths(
    rows: List<TableRow>,
    textMeasurer: TextMeasurer,
    baseStyle: TextStyle,
    density: Density,
    minCellDp: Dp = TableColumnMinWidth,
    horizontalPaddingDp: Dp = TableCellHorizontalPadding,
    maxCellDp: Dp = TableColumnMaxWidthDefault,
): IntArray {
    val (cellInfos, colCount) = buildGridCells(rows)
    if (colCount == 0) return intArrayOf()
    val minCellPx = with(density) { minCellDp.roundToPx() }
    val maxCellPxPerCol = resolveTableColumnMaxWidthsPx(rows, colCount, density)
    val defaultMaxCellPx = with(density) { maxCellDp.roundToPx() }
    val horizontalPaddingPx = with(density) { (horizontalPaddingDp * 2).roundToPx() }

    fun cellContentWidth(cell: TableCell, emphasized: Boolean, col: Int, colSpan: Int): Int {
        val imageContentPx = tableCellInlineImageContentWidthPx(cell, density, horizontalPaddingPx)
        val singleLinePx = tableCellSingleLineWidthPx(cell, emphasized, baseStyle, textMeasurer)
        val textContentPx = if (singleLinePx > 0) singleLinePx + horizontalPaddingPx else 0
        val rawContentPx = when {
            imageContentPx > 0 && textContentPx > 0 -> maxOf(imageContentPx, textContentPx)
            imageContentPx > 0 -> imageContentPx
            textContentPx > 0 -> textContentPx
            else -> minCellPx
        }
        val widthCap = spanMaxWidthPx(col, colSpan, colCount, maxCellPxPerCol)
            .takeIf { it > 0 } ?: (defaultMaxCellPx * colSpan)
        return rawContentPx.coerceIn(minCellPx, widthCap)
    }

    val colWidths = IntArray(colCount) { minCellPx }
    cellInfos.forEach { info ->
        val emphasized = rows[info.row].isHeader || info.isHeader
        val contentWidth = cellContentWidth(info.cell, emphasized, info.col, info.colSpan)
        if (info.colSpan == 1 && info.col < colCount) {
            colWidths[info.col] = maxOf(colWidths[info.col], contentWidth)
        }
    }
    cellInfos.forEach { info ->
        if (info.colSpan > 1) {
            val emphasized = rows[info.row].isHeader || info.isHeader
            val contentWidth = cellContentWidth(info.cell, emphasized, info.col, info.colSpan)
            val spanWidth = colWidths.drop(info.col).take(info.colSpan).sum()
            val spanMaxWidth = spanMaxWidthPx(info.col, info.colSpan, colCount, maxCellPxPerCol)
            val targetWidth = contentWidth.coerceAtMost(spanMaxWidth)
            if (spanWidth < targetWidth) {
                val extra = targetWidth - spanWidth
                val perCol = extra / info.colSpan
                var remainder = extra % info.colSpan
                for (c in info.col until minOf(info.col + info.colSpan, colCount)) {
                    val add = perCol + if (remainder > 0) {
                        remainder--
                        1
                    } else {
                        0
                    }
                    colWidths[c] = (colWidths[c] + add).coerceAtMost(maxCellPxPerCol[c])
                }
            }
        }
    }
    return capColumnWidthsPerColumn(colWidths, minCellPx, maxCellPxPerCol)
}

internal fun resolveFixedColumnWidths(fixedColWidths: IntArray?, colCount: Int): IntArray? {
    if (fixedColWidths == null || fixedColWidths.isEmpty()) return null
    if (fixedColWidths.size != colCount) return null
    return fixedColWidths
}

private fun intToTextAlign(value: Int?): TextAlign? = when (value) {
    1 -> TextAlign.Start
    2 -> TextAlign.Center
    3 -> TextAlign.End
    4 -> TextAlign.Justify
    else -> null
}
