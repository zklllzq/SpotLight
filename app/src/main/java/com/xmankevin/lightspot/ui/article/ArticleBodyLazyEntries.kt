package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ListItem
import com.xmankevin.lightspot.data.model.SpanSegment

/**
 * 正文懒列表的一行。段落和列表里有行内图时按行拆开，滚出屏幕的图不再参与排版和解码。
 * 标题、引用、定义列表、表格、折叠块和竖排段落有自己的外框或字样，拆开会丢样式，保持整块。
 */
internal sealed class ArticleBodyLazyEntry {
    abstract val lazyKey: String

    /** 文字类行（整块或文字片段），可并进同一份选区。 */
    sealed interface Textual {
        val lazyKey: String
    }

    data class Whole(
        val blockIndex: Int,
        override val lazyKey: String,
    ) : ArticleBodyLazyEntry(), Textual

    data class Text(
        val blockIndex: Int,
        val spans: List<SpanSegment>,
        val marker: String?,
        val listDepth: Int?,
        override val lazyKey: String,
        /** 来自段落时带上原段落，用于对齐、方向、首行缩进。 */
        val paragraph: ArticleBlock.ParagraphBlock? = null,
        val firstInBlock: Boolean = false,
        val lastInBlock: Boolean = false,
    ) : ArticleBodyLazyEntry(), Textual

    data class Image(
        val blockIndex: Int,
        val url: String,
        val marker: String?,
        val listDepth: Int?,
        override val lazyKey: String,
    ) : ArticleBodyLazyEntry()
}

/**
 * 正文懒列表的一项。两张行内图之间的连续文字行合成一项、共用一份选区，可以跨段落连选；
 * 选区不能跨懒列表项，所以在图片处断开。行内图各自一项，滚出屏幕的照样不排版不解码。
 */
internal sealed class ArticleBodyLazyRow {
    abstract val lazyKey: String

    data class TextRun(val entries: List<ArticleBodyLazyEntry.Textual>) : ArticleBodyLazyRow() {
        override val lazyKey: String get() = entries.first().lazyKey
    }

    data class Image(val entry: ArticleBodyLazyEntry.Image, val ordinal: Int) : ArticleBodyLazyRow() {
        override val lazyKey: String get() = entry.lazyKey
    }
}

internal fun groupArticleBodyRows(entries: List<ArticleBodyLazyEntry>): List<ArticleBodyLazyRow> {
    val rows = ArrayList<ArticleBodyLazyRow>()
    var run = ArrayList<ArticleBodyLazyEntry.Textual>()
    var ordinal = 0
    for (entry in entries) {
        when (entry) {
            is ArticleBodyLazyEntry.Textual -> run.add(entry)
            is ArticleBodyLazyEntry.Image -> {
                if (run.isNotEmpty()) rows.add(ArticleBodyLazyRow.TextRun(run)).also { run = ArrayList() }
                rows.add(ArticleBodyLazyRow.Image(entry, ordinal++))
            }
        }
    }
    if (run.isNotEmpty()) rows.add(ArticleBodyLazyRow.TextRun(run))
    return rows
}

internal fun articleBodyHasInlineImage(blocks: List<ArticleBlock>): Boolean =
    blocks.any { splitsIntoRows(it) }

internal fun expandArticleBodyEntries(
    blocks: List<ArticleBlock>,
    keys: List<String>,
): List<ArticleBodyLazyEntry> {
    val out = ArrayList<ArticleBodyLazyEntry>()
    blocks.forEachIndexed { index, block ->
        val key = keys.getOrElse(index) { "block_$index" }
        if (!splitsIntoRows(block)) {
            out.add(ArticleBodyLazyEntry.Whole(index, key))
        } else {
            appendSplitBlock(block, index, key, out)
        }
    }
    return out
}

private fun splitsIntoRows(block: ArticleBlock): Boolean = when (block) {
    is ArticleBlock.ParagraphBlock -> block.writingMode == null && spansHaveImage(block.spans)
    is ArticleBlock.ListBlock -> listHasImage(block.items)
    else -> false
}

private fun spansHaveImage(spans: List<SpanSegment>): Boolean =
    spans.any { it is SpanSegment.InlineImageSpan && it.url.isNotBlank() }

private fun listHasImage(items: List<ListItem>): Boolean =
    items.any { spansHaveImage(it.spans) || it.children?.let { children -> listHasImage(children) } == true }

private fun appendSplitBlock(
    block: ArticleBlock,
    blockIndex: Int,
    key: String,
    out: MutableList<ArticleBodyLazyEntry>,
) {
    when (block) {
        is ArticleBlock.ParagraphBlock -> {
            val start = out.size
            appendRuns(
                spans = block.spans,
                blockIndex = blockIndex,
                key = key,
                marker = null,
                listDepth = null,
                out = out,
                paragraph = block,
            )
            markParagraphEdges(out, start)
        }
        is ArticleBlock.ListBlock -> appendListItems(
            items = block.items,
            ordered = block.ordered,
            startIndex = block.startIndex,
            listStyleType = block.listStyleType,
            reversed = block.reversed,
            depth = 0,
            blockIndex = blockIndex,
            key = key,
            out = out,
        )
        else -> out.add(ArticleBodyLazyEntry.Whole(blockIndex, key))
    }
}

private fun markParagraphEdges(out: MutableList<ArticleBodyLazyEntry>, start: Int) {
    if (start >= out.size) return
    (out[start] as? ArticleBodyLazyEntry.Text)?.let { out[start] = it.copy(firstInBlock = true) }
    val last = out.lastIndex
    (out[last] as? ArticleBodyLazyEntry.Text)?.let { out[last] = it.copy(lastInBlock = true) }
}

private fun appendListItems(
    items: List<ListItem>,
    ordered: Boolean,
    startIndex: Int,
    listStyleType: String?,
    reversed: Boolean,
    depth: Int,
    blockIndex: Int,
    key: String,
    out: MutableList<ArticleBodyLazyEntry>,
) {
    val total = items.size
    val indexOffset = if (reversed) startIndex + total - 1 else startIndex
    items.forEachIndexed { index, item ->
        val number = if (reversed) indexOffset - index else indexOffset + index
        val marker = when {
            ordered -> formatListMarker(number, listStyleType, total) + " "
            depth == 0 -> "\u2022 "
            depth == 1 -> "\u25E6 "
            else -> "\u25AA "
        }
        appendRuns(
            spans = item.spans,
            blockIndex = blockIndex,
            key = "${key}_li$depth$index",
            marker = marker,
            listDepth = depth,
            out = out,
        )
        item.children?.let { children ->
            appendListItems(
                items = children,
                ordered = ordered,
                startIndex = startIndex,
                listStyleType = listStyleType,
                reversed = reversed,
                depth = depth + 1,
                blockIndex = blockIndex,
                key = "${key}_li$depth${index}c",
                out = out,
            )
        }
    }
}

private fun appendRuns(
    spans: List<SpanSegment>,
    blockIndex: Int,
    key: String,
    marker: String?,
    listDepth: Int?,
    out: MutableList<ArticleBodyLazyEntry>,
    paragraph: ArticleBlock.ParagraphBlock? = null,
) {
    if (spans.isEmpty()) return
    var ordinal = 0
    var markerPending = marker
    inlineRuns(spans).forEach { run ->
        when (run) {
            is ArticleInlineRun.Text -> {
                out.add(
                    ArticleBodyLazyEntry.Text(
                        blockIndex = blockIndex,
                        spans = run.spans,
                        marker = markerPending,
                        listDepth = listDepth,
                        lazyKey = "${key}_t$ordinal",
                        paragraph = paragraph,
                    ),
                )
                markerPending = null
                ordinal += 1
            }
            is ArticleInlineRun.Images -> run.urls.forEach { url ->
                out.add(
                    ArticleBodyLazyEntry.Image(
                        blockIndex = blockIndex,
                        url = url,
                        marker = markerPending,
                        listDepth = listDepth,
                        lazyKey = "${key}_i$ordinal",
                    ),
                )
                markerPending = null
                ordinal += 1
            }
        }
    }
}
