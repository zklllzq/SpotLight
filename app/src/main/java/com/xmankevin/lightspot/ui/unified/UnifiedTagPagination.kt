package com.xmankevin.lightspot.ui.unified
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 将标签列表按 FlowRow 模拟布局分页，严格保证：
 * - 非末页恰好 [maxRows] 行；末页 1~[maxRows] 行。
 *
 * 实现分两步：①模拟 FlowRow 换行，记录每行起始 tag 下标；②按行界每 [maxRows] 行切分。
 */
fun paginateTagsByMaxRows(
    tags: List<String>,
    containerWidthPx: Float,
    density: androidx.compose.ui.unit.Density,
    maxRows: Int = 5,
    size: UnifiedTagSize = UnifiedTagSize.Large,
    horizontalSpacingDp: Dp = 8.dp,
    hasLeadingIcon: (String) -> Boolean = { false },
    trailingTextProvider: (String) -> String? = { null },
    measureMainTextPx: ((String) -> Float)? = null,
    measureTrailingTextPx: ((String) -> Float)? = null
): List<List<String>> {
    if (tags.isEmpty()) return emptyList()
    if (containerWidthPx < 1f) return listOf(tags)
    val spacingPx = with(density) { horizontalSpacingDp.toPx() }
    val paddingHPx = with(density) { size.paddingH.toPx() }
    val iconSizePx = with(density) { 16.dp.toPx() }
    val iconSpacingPx = with(density) { UnifiedTagSpacing.toPx() }

    val paint = android.text.TextPaint().apply {
        textSize = with(density) { if (size == UnifiedTagSize.Large) 14.sp.toPx() else 11.sp.toPx() }
    }
    val trailingPaint = android.text.TextPaint().apply {
        textSize = with(density) { if (size == UnifiedTagSize.Large) 12.sp.toPx() else 11.sp.toPx() }
    }

    fun estimateTagWidth(tag: String): Float {
        val mainTextWidth = measureMainTextPx?.invoke(tag) ?: paint.measureText(tag)
        var w = paddingHPx * 2 + mainTextWidth
        var childCount = 1
        if (hasLeadingIcon(tag)) { w += iconSizePx; childCount++ }
        trailingTextProvider(tag)?.takeIf { it.isNotBlank() }?.let { trailing ->
            val tw = measureTrailingTextPx?.invoke(trailing) ?: trailingPaint.measureText(trailing)
            w += tw + iconSpacingPx
            childCount++
        }
        if (childCount > 1) w += (childCount - 1) * iconSpacingPx
        return w
    }

    // Step 1: 模拟 FlowRow 布局，记录每一行的起始 tag 下标
    val rowStartIndices = mutableListOf(0)
    var currentRowWidth = 0f
    for ((i, tag) in tags.withIndex()) {
        val tagWidth = estimateTagWidth(tag)
        val needed = if (currentRowWidth > 0f) currentRowWidth + spacingPx + tagWidth else tagWidth
        if (needed > containerWidthPx && currentRowWidth > 0f) {
            rowStartIndices.add(i)
            currentRowWidth = tagWidth
        } else {
            currentRowWidth = needed
        }
    }

    val totalRows = rowStartIndices.size
    if (totalRows <= maxRows) return listOf(tags)

    // Step 2: 按行界每 maxRows 行精确切分
    val pages = mutableListOf<List<String>>()
    var pageStartRowIdx = 0
    while (pageStartRowIdx < totalRows) {
        val nextPageStartRowIdx = pageStartRowIdx + maxRows
        val tagStart = rowStartIndices[pageStartRowIdx]
        val tagEnd = if (nextPageStartRowIdx < totalRows) rowStartIndices[nextPageStartRowIdx] else tags.size
        pages.add(tags.subList(tagStart, tagEnd))
        pageStartRowIdx = nextPageStartRowIdx
    }
    return pages
}
