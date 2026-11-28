package com.xmankevin.lightspot.data.parser

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.data.model.TableCell
import com.xmankevin.lightspot.data.model.TableRow
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.util.Locale

/**
 * `<table>` / 孤儿 `<tr>` → [ArticleBlock.TableBlock] 的解析规则：行 / 单元格 / 表头判定
 * （`<th>`、`firstRow`、分区标题行、首个短文案行启发式）与单元格行内内容。
 */

internal val TABLE_SECTION_TAGS = setOf("table", "tbody", "thead", "tfoot", "tr")

internal fun Element.isInsideTableStructure(): Boolean {
    var parent = parent()
    while (parent != null && parent !is Document) {
        if (parent.tagName().lowercase(Locale.ROOT) in TABLE_SECTION_TAGS) return true
        parent = parent.parent()
    }
    return false
}

internal fun ArticleContentParser.parseTableElement(table: Element): ArticleBlock.TableBlock? {
    val captionEl = table.children().firstOrNull { it.tagName().lowercase(Locale.ROOT) == "caption" }
    val caption = captionEl?.let { parseInlineContent(it, preserveWhitespace = false, linkifyBareUrls = true) }?.takeIf { it.isNotEmpty() }
    val tableHasThead = table.selectFirst("thead") != null
    val rows = parseTableRowElements(table.select("tr"), tableHasThead = tableHasThead)
    if (rows.none { it.cells.isNotEmpty() }) return null
    return ArticleBlock.TableBlock(rows = rows, caption = caption)
}

internal fun ArticleContentParser.parseOrphanTableBlockFromRow(firstRow: Element): ArticleBlock.TableBlock? {
    val rowElements = mutableListOf<Element>()
    var rowEl: Element? = firstRow
    while (rowEl != null && rowEl.tagName().lowercase(Locale.ROOT) == "tr") {
        rowElements.add(rowEl)
        rowEl = rowEl.nextElementSibling()
    }
    val rows = parseTableRowElements(rowElements, tableHasThead = false)
    if (rows.none { it.cells.isNotEmpty() }) return null
    return ArticleBlock.TableBlock(rows = rows)
}

/**
 * 列标题启发式仅作用于首个「全短文案、无 colspan、非数据特征」行；
 * 另有 `<th>` / `firstRow` / 分区标题行（单格 colspan>1）独立判定。
 *
 * 空 `<tr></tr>` 必须保留：UEditor / IT 之家用它占 rowspan 行位，丢掉后后续格会叠到合并格上。
 */
internal fun ArticleContentParser.parseTableRowElements(rowElements: List<Element>, tableHasThead: Boolean): List<TableRow> {
    if (rowElements.isEmpty()) return emptyList()
    val cellsPerRow = rowElements.map { row -> row.select("td, th").map { parseTableCell(it) } }
    val firstShortHeaderIndex = resolveFirstColumnHeaderHeuristicIndex(cellsPerRow, tableHasThead)
    return rowElements.mapIndexed { index, row ->
        parseTableRow(
            row = row,
            cells = cellsPerRow[index],
            applyColumnHeaderHeuristic = index == firstShortHeaderIndex,
        )
    }
}

internal fun ArticleContentParser.resolveFirstColumnHeaderHeuristicIndex(
    cellsPerRow: List<List<TableCell>>,
    tableHasThead: Boolean,
): Int {
    if (tableHasThead) return -1
    return cellsPerRow.indexOfFirst { isTableColumnHeaderRow(it) }
}

internal fun ArticleContentParser.parseTableRow(
    row: Element,
    cells: List<TableCell>,
    applyColumnHeaderHeuristic: Boolean = false,
): TableRow {
    val isHeader = row.select("th").isNotEmpty() ||
        row.classNames().any { it.equals("firstRow", ignoreCase = true) } ||
        isTableSectionTitleRow(row) ||
        (applyColumnHeaderHeuristic && isTableColumnHeaderRow(cells))
    return TableRow(cells = cells, isHeader = isHeader)
}

/** 整行单格且 colspan>1 的分区标题行（如「拍品介绍」「标的物调查表」）。 */
internal fun ArticleContentParser.isTableSectionTitleRow(row: Element): Boolean {
    val cells = row.select("td, th")
    if (cells.size != 1) return false
    val cell = cells.first() ?: return false
    val colSpan = cell.attr("colspan").toIntOrNull() ?: 1
    return colSpan > 1
}

internal fun ArticleContentParser.isTableColumnHeaderRow(cells: List<TableCell>): Boolean {
    if (cells.size < 2) return false
    if (cells.any { it.colSpan > 1 }) return false
    if (cells.any { cellLooksLikeData(tableCellPlainText(it)) }) return false
    return cells.all { tableCellPlainText(it).length in 1..32 }
}

/** 含销量单位、纯数字等特征时视为数据格，整行不可作列标题启发式。 */
internal fun ArticleContentParser.cellLooksLikeData(text: String): Boolean {
    if (text.isEmpty()) return false
    if (text.any { it in "辆台%" } && text.any { it.isDigit() }) return true
    val digits = text.count { it.isDigit() }
    return digits >= 3 && digits.toFloat() / text.length >= 0.4f
}

internal fun ArticleContentParser.tableCellPlainText(cell: TableCell): String =
    cell.spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text }.trim()

internal fun ArticleContentParser.parseTableCell(cell: Element): TableCell {
    val cellAlign = parseInlineStyle(cell.attr("style")).textAlign ?: cell.attr("align").takeIf { it.isNotBlank() }
    return TableCell(
        spans = parseTableCellSpans(cell),
        colSpan = cell.attr("colspan").toIntOrNull()?.coerceAtLeast(1) ?: 1,
        rowSpan = cell.attr("rowspan").toIntOrNull()?.coerceAtLeast(1) ?: 1,
        textAlign = parseTextAlignToInt(cellAlign),
    )
}

internal fun ArticleContentParser.parseTableCellSpans(cell: Element): List<SpanSegment> {
    val directParagraphs = cell.children().filter { it.tagName().lowercase(Locale.ROOT) == "p" }
    if (directParagraphs.isNotEmpty()) {
        val spans = directParagraphs.flatMap { p ->
            parseInlineContent(p, preserveWhitespace = false, linkifyBareUrls = true)
        }
        if (spans.isNotEmpty()) return spans
    }
    return parseInlineContent(cell, preserveWhitespace = false, linkifyBareUrls = true)
}
