package com.xmankevin.lightspot.ui.business

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.model.TableCell
import com.xmankevin.lightspot.data.model.TableRow
import androidx.compose.foundation.lazy.LazyItemScope
import com.xmankevin.lightspot.ui.article.ArticleTableCellText
import com.xmankevin.lightspot.ui.unified.ListItemMotionSpecs

/** 表格单列最小 / 默认 / 分级最大宽度；超出上限时文字换行。 */
internal val TableColumnMinWidth = 48.dp
internal val TableColumnMaxWidth = 200.dp
internal val TableColumnMaxWidthDefault = TableColumnMaxWidth
internal val TableColumnMaxWidthNarrow = 80.dp
internal val TableColumnMaxWidthWide = 320.dp
/** 表内块状图展示宽度（列宽测算用）；高度按解码宽高比自适应，不再锁死正方形。 */
internal val TableInlineImageDisplayWidth = 180.dp
/** 修长图高度上限（相对展示宽约 2×），避免单行撑爆视口。 */
internal val TableInlineImageMaxHeight = 360.dp
/** 极扁图高度下限。 */
internal val TableInlineImageMinHeight = 72.dp
internal val TableCellBlockStackSpacing = 6.dp
internal val TableCellHorizontalPadding = 10.dp
private val TableCellVerticalPadding = 8.dp

/** Compose [Modifier.aspectRatio] 约定：width / height。 */
internal fun resolveTableInlineImageAspectRatio(
    widthPx: Int,
    heightPx: Int,
    fallback: Float = 1f,
): Float {
    if (widthPx <= 0 || heightPx <= 0) return fallback
    return widthPx.toFloat() / heightPx.toFloat()
}

/**
 * 将宽高比钳到 [TableInlineImageMinHeight]…[TableInlineImageMaxHeight]
 *（在展示宽 [TableInlineImageDisplayWidth] 下）。
 */
internal fun clampTableInlineImageAspectRatio(aspect: Float): Float {
    val w = TableInlineImageDisplayWidth.value
    val minAspect = w / TableInlineImageMaxHeight.value
    val maxAspect = w / TableInlineImageMinHeight.value
    if (!aspect.isFinite() || aspect <= 0f) return 1f
    return aspect.coerceIn(minAspect, maxAspect)
}

internal data class GridCellInfo(
    val row: Int,
    val col: Int,
    val cellIndexInRow: Int,
    val rowSpan: Int,
    val colSpan: Int,
    val cell: TableCell,
    val isHeader: Boolean,
)

private enum class TableGridSection {
    Intro,
    ColumnHeader,
    Body,
}

internal data class TableCellVisual(
    val emphasized: Boolean = false,
    val sectionTitle: Boolean = false,
    val labelCell: Boolean = false,
)

private class TableGridSpanBorderState {
    var rects: List<IntRect> = emptyList()
}

private fun DrawScope.drawTableGridBorders(
    borderColor: Color,
    strokePx: Float,
    drawTop: Boolean,
    spanRects: List<IntRect>,
) {
    val half = strokePx / 2f
    drawLine(
        color = borderColor,
        start = Offset(half, 0f),
        end = Offset(half, size.height),
        strokeWidth = strokePx,
    )
    if (drawTop) {
        drawLine(
            color = borderColor,
            start = Offset(0f, half),
            end = Offset(size.width, half),
            strokeWidth = strokePx,
        )
    }
    for (rect in spanRects) {
        if (rect.width <= 0 || rect.height <= 0) continue
        val left = rect.left.toFloat()
        val top = rect.top.toFloat()
        val right = rect.right.toFloat()
        val bottom = rect.bottom.toFloat()
        drawLine(
            color = borderColor,
            start = Offset(right - half, top),
            end = Offset(right - half, bottom),
            strokeWidth = strokePx,
        )
        drawLine(
            color = borderColor,
            start = Offset(left, bottom - half),
            end = Offset(right, bottom - half),
            strokeWidth = strokePx,
        )
    }
}

private fun isSectionTitleRow(row: TableRow): Boolean =
    row.cells.size == 1 && row.cells[0].colSpan > 1

private fun isIntroLabelValueRow(row: TableRow): Boolean {
    if (row.cells.size != 2) return false
    return row.cells[0].colSpan <= 2 && row.cells[1].colSpan > 1
}

private fun resolveTableCellVisual(
    row: TableRow,
    cellIndexInRow: Int,
    section: TableGridSection,
): TableCellVisual = when (section) {
    TableGridSection.Intro -> when {
        isSectionTitleRow(row) ->
            TableCellVisual(emphasized = true, sectionTitle = true)
        isIntroLabelValueRow(row) && cellIndexInRow == 0 ->
            TableCellVisual(emphasized = true, labelCell = true)
        isIntroLabelValueRow(row) && cellIndexInRow == 1 ->
            TableCellVisual()
        row.isHeader ->
            TableCellVisual(emphasized = true)
        else -> TableCellVisual()
    }
    TableGridSection.ColumnHeader ->
        TableCellVisual(emphasized = true)
    TableGridSection.Body -> TableCellVisual()
}

internal fun isTableColumnHeaderRow(row: TableRow): Boolean =
    row.isHeader && row.cells.size >= 2 && row.cells.all { it.colSpan == 1 }

internal data class TableSectionSplit(
    val introRows: List<TableRow>,
    val columnHeaderRows: List<TableRow>,
    val bodyRows: List<TableRow>,
)

/** 按列标题行拆分 intro / 列标题 / 表体；无多列标题行时回退 firstBodyIndex 逻辑。 */
internal fun splitTableRowsForDisplay(rows: List<TableRow>): TableSectionSplit {
    val columnHeaderIndex = rows.indexOfFirst(::isTableColumnHeaderRow)
    if (columnHeaderIndex >= 0) {
        return TableSectionSplit(
            introRows = rows.take(columnHeaderIndex),
            columnHeaderRows = listOf(rows[columnHeaderIndex]),
            bodyRows = rows.drop(columnHeaderIndex + 1),
        )
    }
    val firstBodyIndex = rows.indexOfFirst { !it.isHeader }
    val preBodyRows = if (firstBodyIndex == -1) rows else rows.take(firstBodyIndex)
    val bodyRows = if (firstBodyIndex == -1) emptyList() else rows.drop(firstBodyIndex)
    val columnHeaderRows = preBodyRows.lastOrNull()?.takeIf { bodyRows.isNotEmpty() }?.let { listOf(it) }.orEmpty()
    val introRows = if (columnHeaderRows.isNotEmpty()) preBodyRows.dropLast(1) else preBodyRows
    return TableSectionSplit(introRows, columnHeaderRows, bodyRows)
}

/** HTML rowspan 常跨过拆段后的 intro/表体末行；测高数组只有当前段行数，必须裁到段内。 */
internal fun clippedTableRowSpan(rowIndex: Int, requestedSpan: Int, rowCount: Int): Int {
    if (rowCount <= 0) return 1
    val start = rowIndex.coerceIn(0, rowCount - 1)
    return requestedSpan.coerceAtLeast(1).coerceAtMost(rowCount - start)
}

/** HTML 栅格：每个单元格放置前跳过已被 rowspan 占用的列（含行中空洞）。 */
internal fun nextFreeTableColumn(occupied: List<List<Boolean>>, rowIndex: Int, startCol: Int): Int {
    var col = startCol.coerceAtLeast(0)
    val rowOcc = occupied.getOrNull(rowIndex) ?: return col
    while (col < rowOcc.size && rowOcc[col]) col++
    return col
}

/** 空 spacer 行不占最小行高；内容行仍用 [minRowPx]。 */
internal fun tableGridRowBaseHeightPx(row: TableRow, minRowPx: Int): Int =
    if (row.cells.isEmpty()) 0 else minRowPx.coerceAtLeast(0)

/** rowspan 多出的高度摊到有单元格的行，避免空 spacer 行被撑出空白带。 */
internal fun tableGridRowspanExpandableIndices(
    rows: List<TableRow>,
    start: Int,
    endExclusive: Int,
): List<Int> {
    val range = start until endExclusive
    val withCells = range.filter { it in rows.indices && rows[it].cells.isNotEmpty() }
    return withCells.ifEmpty { range.filter { it in rows.indices } }
}

/** 边框按合并格矩形画，不跟 wrap 测高走，避免竖线在 rowspan 中段丢失。 */
internal fun tableGridCellSpanRects(
    colWidths: IntArray,
    rowHeights: IntArray,
    cells: List<GridCellInfo>,
): List<IntRect> {
    if (colWidths.isEmpty() || rowHeights.isEmpty()) return emptyList()
    val colX = IntArray(colWidths.size + 1)
    for (i in colWidths.indices) colX[i + 1] = colX[i] + colWidths[i]
    val rowY = IntArray(rowHeights.size + 1)
    for (i in rowHeights.indices) rowY[i + 1] = rowY[i] + rowHeights[i]
    return cells.map { info ->
        val colStart = info.col.coerceIn(0, colWidths.size)
        val rowStart = info.row.coerceIn(0, rowHeights.size)
        val colEnd = (info.col + info.colSpan).coerceIn(colStart, colWidths.size)
        val rowEnd = (info.row + info.rowSpan).coerceIn(rowStart, rowHeights.size)
        IntRect(
            left = colX[colStart],
            top = rowY[rowStart],
            right = colX[colEnd],
            bottom = rowY[rowEnd],
        )
    }
}

internal fun buildGridCells(rows: List<TableRow>): Pair<List<GridCellInfo>, Int> {
    if (rows.isEmpty()) return emptyList<GridCellInfo>() to 0
    val occupied = mutableListOf<MutableList<Boolean>>()
    val cellInfos = mutableListOf<GridCellInfo>()
    var maxCol = 0
    val rowCount = rows.size
    rows.forEachIndexed { rowIndex, row ->
        var col = 0
        row.cells.forEachIndexed { cellIndexInRow, cell ->
            col = nextFreeTableColumn(occupied, rowIndex, col)
            val rowSpan = clippedTableRowSpan(rowIndex, cell.rowSpan, rowCount)
            val colSpan = cell.colSpan.coerceAtLeast(1)
            for (r in rowIndex until (rowIndex + rowSpan)) {
                while (occupied.size <= r) occupied.add(mutableListOf())
                while (occupied[r].size <= col + colSpan - 1) occupied[r].add(false)
                for (c in col until col + colSpan) occupied[r][c] = true
            }
            cellInfos.add(
                GridCellInfo(
                    row = rowIndex,
                    col = col,
                    cellIndexInRow = cellIndexInRow,
                    rowSpan = rowSpan,
                    colSpan = colSpan,
                    cell = cell,
                    isHeader = row.isHeader,
                ),
            )
            col += colSpan
            maxCol = maxOf(maxCol, col)
        }
    }
    return cellInfos to maxCol
}

internal fun tableLogicalColumnCount(rows: List<TableRow>): Int = buildGridCells(rows).second

/** 单块表格（嵌套于 Quote/Collapsible 等）；正文跨段落文档请用 [ArticleTableBlockView]。 */
@Composable
fun ArticleTableBlockView(
    block: ArticleBlock.TableBlock,
    modifier: Modifier = Modifier,
    onLinkClick: ((String) -> Unit)? = null,
    cachedArticles: Map<String, FeedItem>? = null,
    articleLink: String? = null,
    horizontalScrollState: ScrollState? = null,
    onImageClick: ((String, IntRect) -> Unit)? = null,
) {
    val borderColor = MaterialTheme.colorScheme.outline
    val borderWidth = 0.5.dp
    val scrollState = horizontalScrollState ?: remember { ScrollState(0) }
    Column(modifier = modifier.padding(vertical = 8.dp)) {
        block.caption?.let { captionSpans ->
            ArticleTableCellText(
                spans = captionSpans,
                baseStyle = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                onLinkClick = onLinkClick,
                cachedArticles = cachedArticles,
                articleLink = articleLink,
                onImageClick = onImageClick,
            )
        }
        Box(modifier = Modifier.horizontalScroll(scrollState)) {
            TableGridLayout(
                rows = block.rows,
                section = TableGridSection.Body,
                borderColor = borderColor,
                borderWidth = borderWidth,
                drawSectionTopBorder = true,
                onLinkClick = onLinkClick,
                cachedArticles = cachedArticles,
                articleLink = articleLink,
                onImageClick = onImageClick,
            )
        }
    }
}

/** 正文 LazyColumn 内表格；横滑 intro / 列标题 / 表体共用 [horizontalScrollState]。 */
fun LazyListScope.articleTableBlockItems(
    blockKey: String,
    block: ArticleBlock.TableBlock,
    modifier: Modifier,
    horizontalScrollState: ScrollState,
    onLinkClick: ((String) -> Unit)?,
    cachedArticles: Map<String, FeedItem>?,
    articleLink: String? = null,
    listMotion: ListItemMotionSpecs,
    suppressBodyListMotion: Boolean = false,
    sharedColWidths: IntArray? = null,
    onImageClick: ((String, IntRect) -> Unit)? = null,
) {
    fun LazyItemScope.motionModifier(base: Modifier): Modifier =
        if (suppressBodyListMotion) {
            base.animateItem(
                placementSpec = null,
                fadeInSpec = null,
                fadeOutSpec = null,
            )
        } else {
            base.animateItem(
                placementSpec = listMotion.placementSpec,
                fadeInSpec = listMotion.fadeInSpec,
                fadeOutSpec = listMotion.fadeOutSpec,
            )
        }

    val split = splitTableRowsForDisplay(block.rows)
    val introRows = split.introRows
    val columnHeaderRows = split.columnHeaderRows
    val bodyRows = split.bodyRows

    if (block.caption != null) {
        item(key = "${blockKey}_caption", contentType = "table_caption") {
            Box(modifier = motionModifier(modifier)) {
                ArticleTableCellText(
                    spans = block.caption,
                    baseStyle = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    onLinkClick = onLinkClick,
                    cachedArticles = cachedArticles,
                    articleLink = articleLink,
                    onImageClick = onImageClick,
                )
            }
        }
    }

    if (introRows.isNotEmpty()) {
        item(key = "${blockKey}_intro", contentType = "table_intro") {
            val borderColor = MaterialTheme.colorScheme.outline
            val borderWidth = 0.5.dp
            Box(
                modifier = motionModifier(modifier)
                    .padding(top = if (block.caption == null) 8.dp else 0.dp)
                    .horizontalScroll(horizontalScrollState),
            ) {
                TableGridLayout(
                    rows = introRows,
                    section = TableGridSection.Intro,
                    borderColor = borderColor,
                    borderWidth = borderWidth,
                    drawSectionTopBorder = true,
                    fixedColWidths = sharedColWidths,
                    onLinkClick = onLinkClick,
                    cachedArticles = cachedArticles,
                    articleLink = articleLink,
                    onImageClick = onImageClick,
                )
            }
        }
    }

    if (columnHeaderRows.isNotEmpty()) {
        item(key = "${blockKey}_header", contentType = "table_header") {
            val borderColor = MaterialTheme.colorScheme.outline
            val borderWidth = 0.5.dp
            Box(
                modifier = motionModifier(modifier)
                    .padding(top = if (introRows.isEmpty() && block.caption == null) 8.dp else 0.dp)
                    .horizontalScroll(horizontalScrollState),
            ) {
                TableGridLayout(
                    rows = columnHeaderRows,
                    section = TableGridSection.ColumnHeader,
                    borderColor = borderColor,
                    borderWidth = borderWidth,
                    drawSectionTopBorder = introRows.isEmpty() && block.caption == null,
                    fixedColWidths = sharedColWidths,
                    onLinkClick = onLinkClick,
                    cachedArticles = cachedArticles,
                    articleLink = articleLink,
                    onImageClick = onImageClick,
                )
            }
        }
    }

    if (bodyRows.isNotEmpty()) {
        item(key = "${blockKey}_body", contentType = "table_body") {
            val borderColor = MaterialTheme.colorScheme.outline
            val borderWidth = 0.5.dp
            Box(
                modifier = motionModifier(modifier)
                    .padding(bottom = 8.dp)
                    .horizontalScroll(horizontalScrollState),
            ) {
                TableGridLayout(
                    rows = bodyRows,
                    section = TableGridSection.Body,
                    borderColor = borderColor,
                    borderWidth = borderWidth,
                    drawSectionTopBorder = introRows.isEmpty() && columnHeaderRows.isEmpty() && block.caption == null,
                    fixedColWidths = sharedColWidths,
                    onLinkClick = onLinkClick,
                    cachedArticles = cachedArticles,
                    articleLink = articleLink,
                    onImageClick = onImageClick,
                )
            }
        }
    }
}

@Composable
private fun TableGridLayout(
    rows: List<TableRow>,
    section: TableGridSection,
    borderColor: Color,
    borderWidth: Dp,
    drawSectionTopBorder: Boolean,
    fixedColWidths: IntArray? = null,
    onLinkClick: ((String) -> Unit)?,
    cachedArticles: Map<String, FeedItem>?,
    articleLink: String? = null,
    onImageClick: ((String, IntRect) -> Unit)? = null,
) {
    val (cellInfos, colCount) = remember(rows) { buildGridCells(rows) }
    if (cellInfos.isEmpty()) return
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val baseStyle = MaterialTheme.typography.bodySmall
    val minCellDp = TableColumnMinWidth
    val maxCellDp = TableColumnMaxWidthDefault
    val horizontalPaddingPx = with(density) { (TableCellHorizontalPadding * 2).roundToPx() }
    val headerFillColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val colWidths = remember(rows, fixedColWidths, textMeasurer, density, baseStyle) {
        resolveFixedColumnWidths(fixedColWidths, colCount)
            ?: measureTableColumnWidths(
                rows = rows,
                textMeasurer = textMeasurer,
                baseStyle = baseStyle,
                density = density,
                minCellDp = minCellDp,
                maxCellDp = maxCellDp,
            )
    }
    TableGridLayoutContent(
            rows = rows,
            section = section,
            cellInfos = cellInfos,
            colWidths = colWidths,
            borderColor = borderColor,
            borderWidth = borderWidth,
            drawSectionTopBorder = drawSectionTopBorder,
            horizontalPaddingPx = horizontalPaddingPx,
            headerFillColor = headerFillColor,
            baseStyle = baseStyle,
            textMeasurer = textMeasurer,
            density = density,
            onLinkClick = onLinkClick,
            cachedArticles = cachedArticles,
            articleLink = articleLink,
            onImageClick = onImageClick,
    )
}

@Composable
private fun TableGridLayoutContent(
    rows: List<TableRow>,
    section: TableGridSection,
    cellInfos: List<GridCellInfo>,
    colWidths: IntArray,
    borderColor: Color,
    borderWidth: Dp,
    drawSectionTopBorder: Boolean,
    horizontalPaddingPx: Int,
    headerFillColor: Color,
    baseStyle: TextStyle,
    textMeasurer: TextMeasurer,
    density: Density,
    onLinkClick: ((String) -> Unit)?,
    cachedArticles: Map<String, FeedItem>?,
    articleLink: String? = null,
    onImageClick: ((String, IntRect) -> Unit)? = null,
) {
    val spanBorderState = remember { TableGridSpanBorderState() }
    Layout(
        content = {
            cellInfos.forEach { info ->
                key("${info.row}-${info.col}") {
                    val row = rows[info.row]
                    val visual = resolveTableCellVisual(row, info.cellIndexInRow, section)
                    val isColumnHeaderCell = section == TableGridSection.ColumnHeader ||
                        (info.isHeader && section != TableGridSection.Intro)
                    val emphasized = visual.emphasized || isColumnHeaderCell
                    val cellStyle = when {
                        visual.sectionTitle ->
                            MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                        visual.labelCell ->
                            MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium)
                        emphasized ->
                            MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                        else -> MaterialTheme.typography.bodySmall
                    }
                    val cellWidthPx = colWidths.drop(info.col).take(info.colSpan).sum()
                    val innerWidthPx = (cellWidthPx - horizontalPaddingPx).coerceAtLeast(0)
                    val textAlign = resolveTableCellTextAlign(
                        cell = info.cell,
                        visual = visual,
                        isColumnHeaderCell = isColumnHeaderCell,
                        emphasized = emphasized,
                        innerWidthPx = innerWidthPx,
                        baseStyle = baseStyle,
                        textMeasurer = textMeasurer,
                    )
                    val contentAlignment = if (textAlign == TextAlign.Start) {
                        Alignment.CenterStart
                    } else {
                        Alignment.Center
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight()
                            .then(
                                if (section == TableGridSection.ColumnHeader) {
                                    Modifier.background(headerFillColor)
                                } else {
                                    Modifier
                                },
                            )
                            .padding(
                                horizontal = TableCellHorizontalPadding,
                                vertical = TableCellVerticalPadding,
                            ),
                        contentAlignment = contentAlignment,
                    ) {
                        ArticleTableCellText(
                            spans = info.cell.spans,
                            modifier = Modifier.fillMaxWidth(),
                            baseStyle = cellStyle,
                            textAlign = textAlign,
                            onLinkClick = onLinkClick,
                            cachedArticles = cachedArticles,
                            articleLink = articleLink,
                    onImageClick = onImageClick,
                        )
                    }
                }
            }
        },
        modifier = Modifier.drawWithContent {
            drawContent()
            drawTableGridBorders(
                borderColor = borderColor,
                strokePx = borderWidth.toPx(),
                drawTop = drawSectionTopBorder,
                spanRects = spanBorderState.rects,
            )
        },
    ) { measurables, _ ->
        val minRowPx = with(density) { 24.dp.roundToPx() }
        // 禁止对子项做 Compose intrinsic 测高：表内 AndroidView/HDR/富文本会触发无界测高，滚动卡顿/掉帧。
        // 固定列宽 + 无界高度 **只 measure 一次**；行高取 max wrap。
        // **禁止**二次 measure 同一 Measurable（Lookahead 下会 IllegalStateException 闪退）。
        // 行高高于内容时顶部对齐留白即可，勿 Constraints.fixed 重测。
        val wrapHeights = IntArray(measurables.size)
        val placeables = Array(measurables.size) { i ->
            val info = cellInfos[i]
            val cellWidth = colWidths.drop(info.col).take(info.colSpan).sum()
            val placeable = measurables[i].measure(
                Constraints(
                    minWidth = cellWidth,
                    maxWidth = cellWidth,
                    minHeight = 0,
                    maxHeight = Constraints.Infinity,
                ),
            )
            wrapHeights[i] = placeable.height.coerceAtLeast(minRowPx)
            placeable
        }

        val rowHeights = IntArray(rows.size) { index ->
            tableGridRowBaseHeightPx(rows[index], minRowPx)
        }
        cellInfos.forEachIndexed { i, info ->
            if (info.row !in rowHeights.indices) return@forEachIndexed
            if (info.rowSpan == 1) {
                rowHeights[info.row] = maxOf(rowHeights[info.row], wrapHeights[i])
            }
        }
        cellInfos.forEachIndexed { i, info ->
            if (info.row !in rowHeights.indices) return@forEachIndexed
            if (info.rowSpan > 1) {
                val contentHeight = wrapHeights[i]
                val rowEnd = (info.row + info.rowSpan).coerceAtMost(rowHeights.size)
                if (rowEnd <= info.row) return@forEachIndexed
                val spanSum = (info.row until rowEnd).sumOf { rowHeights[it] }
                if (spanSum < contentHeight) {
                    val extra = contentHeight - spanSum
                    val expandable = tableGridRowspanExpandableIndices(rows, info.row, rowEnd)
                    if (expandable.isEmpty()) return@forEachIndexed
                    val spanRows = expandable.size
                    val perRow = extra / spanRows
                    var remainder = extra % spanRows
                    for (r in expandable) {
                        rowHeights[r] += perRow + if (remainder > 0) {
                            remainder--
                            1
                        } else {
                            0
                        }
                    }
                }
            }
        }

        spanBorderState.rects = tableGridCellSpanRects(colWidths, rowHeights, cellInfos)
        val totalWidth = colWidths.sum()
        val totalHeight = rowHeights.sum()
        layout(totalWidth, totalHeight) {
            placeables.forEachIndexed { i, placeable ->
                val info = cellInfos[i]
                val x = colWidths.take(info.col).sum()
                val y = rowHeights.take(info.row).sum()
                placeable.place(x, y)
            }
        }
    }
}
