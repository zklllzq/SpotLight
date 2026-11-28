package com.xmankevin.lightspot.data.model

/** 正文媒体画廊项：远程图片或内联 SVG 块。 */
sealed class ArticleMediaGalleryItem {
    data class RemoteImage(val url: String) : ArticleMediaGalleryItem()
    data class InlineSvg(val link: String, val blockIndex: Int) : ArticleMediaGalleryItem()
}

/** 按正文顺序收集可全屏浏览的媒体项。独立大图、行内图、表格图都算，点哪张就从哪张进全屏。 */
fun List<ArticleBlock>.orderedMediaGalleryItems(articleLink: String): List<ArticleMediaGalleryItem> {
    val out = ArrayList<ArticleMediaGalleryItem>()
    forEachIndexed { index, block ->
        collectGalleryMedia(block, articleLink, svgIndex = index, out)
    }
    return out
}

private fun collectGalleryMedia(
    block: ArticleBlock,
    articleLink: String,
    svgIndex: Int?,
    out: MutableList<ArticleMediaGalleryItem>,
) {
    when (block) {
        is ArticleBlock.ImageBlock -> {
            val u = block.url.trim()
            if (u.isNotEmpty()) out.add(ArticleMediaGalleryItem.RemoteImage(u))
        }
        is ArticleBlock.SvgBlock -> if (svgIndex != null) {
            out.add(ArticleMediaGalleryItem.InlineSvg(articleLink, svgIndex))
        }
        is ArticleBlock.ParagraphBlock -> collectGallerySpans(block.spans, out)
        is ArticleBlock.HeadingBlock -> collectGallerySpans(block.spans, out)
        is ArticleBlock.QuoteBlock -> {
            collectGallerySpans(block.spans, out)
            block.children.forEach { child ->
                collectGalleryMedia(child, articleLink, svgIndex = null, out)
            }
        }
        is ArticleBlock.ListBlock -> collectGalleryListItems(block.items, out)
        is ArticleBlock.DefinitionListBlock -> block.items.forEach { item ->
            collectGallerySpans(item.term, out)
            item.definitions.forEach { collectGallerySpans(it, out) }
        }
        is ArticleBlock.TableBlock -> walkTableImages(block, out)
        is ArticleBlock.CollapsibleBlock -> block.children.forEach { child ->
            collectGalleryMedia(child, articleLink, svgIndex = null, out)
        }
        else -> Unit
    }
}

private fun collectGalleryListItems(
    items: List<ListItem>,
    out: MutableList<ArticleMediaGalleryItem>,
) {
    items.forEach { item ->
        collectGallerySpans(item.spans, out)
        item.children?.let { collectGalleryListItems(it, out) }
    }
}

private fun collectGallerySpans(
    spans: List<SpanSegment>,
    out: MutableList<ArticleMediaGalleryItem>,
) {
    spans.forEach { span ->
        if (span is SpanSegment.InlineImageSpan) {
            val u = span.url.trim()
            if (u.isNotEmpty()) out.add(ArticleMediaGalleryItem.RemoteImage(u))
        }
    }
}

private fun walkTableImages(
    table: ArticleBlock.TableBlock,
    out: MutableList<ArticleMediaGalleryItem>,
) {
    fun walkSpans(spans: List<SpanSegment>) {
        spans.forEach { span ->
            if (span is SpanSegment.InlineImageSpan) {
                val u = span.url.trim()
                if (u.isNotEmpty()) out.add(ArticleMediaGalleryItem.RemoteImage(u))
            }
        }
    }
    table.rows.forEach { row ->
        row.cells.forEach { cell -> walkSpans(cell.spans) }
    }
    table.caption?.let(::walkSpans)
}
