package com.xmankevin.lightspot.data.article.autocache

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ListItem
import com.xmankevin.lightspot.data.model.SpanSegment

/** 遍历正文块树，收集可离线预取的 http(s) 图片 URL（块图、行内图、作者头像；跳过视频）。 */
internal object ArticleBlockPrefetchImageUrls {

    fun appendHttpUrl(out: LinkedHashSet<String>, url: String) {
        val u = url.trim()
        if (u.startsWith("http", ignoreCase = true)) out.add(u)
    }

    private fun collectUrlsFromSpans(spans: List<SpanSegment>, out: LinkedHashSet<String>) {
        for (s in spans) {
            if (s is SpanSegment.InlineImageSpan) appendHttpUrl(out, s.url)
        }
    }

    private fun walkListItems(items: List<ListItem>, out: LinkedHashSet<String>) {
        for (item in items) {
            collectUrlsFromSpans(item.spans, out)
            item.children?.let { walkListItems(it, out) }
        }
    }

    fun collectPrefetchableImageUrls(blocks: List<ArticleBlock>, out: LinkedHashSet<String>) {
        fun walk(list: List<ArticleBlock>) {
            for (block in list) {
                when (block) {
                    is ArticleBlock.ImageBlock -> appendHttpUrl(out, block.url)
                    is ArticleBlock.HeadingBlock -> collectUrlsFromSpans(block.spans, out)
                    is ArticleBlock.ParagraphBlock -> collectUrlsFromSpans(block.spans, out)
                    is ArticleBlock.QuoteBlock -> {
                        collectUrlsFromSpans(block.spans, out)
                        if (block.children.isNotEmpty()) walk(block.children)
                    }
                    is ArticleBlock.ListBlock -> {
                        for (item in block.items) {
                            collectUrlsFromSpans(item.spans, out)
                            item.children?.let { walkListItems(it, out) }
                        }
                    }
                    is ArticleBlock.DefinitionListBlock -> {
                        for (item in block.items) {
                            collectUrlsFromSpans(item.term, out)
                            for (def in item.definitions) collectUrlsFromSpans(def, out)
                        }
                    }
                    is ArticleBlock.TableBlock -> {
                        block.caption?.let { collectUrlsFromSpans(it, out) }
                        for (row in block.rows) {
                            for (cell in row.cells) collectUrlsFromSpans(cell.spans, out)
                        }
                    }
                    is ArticleBlock.CollapsibleBlock -> walk(block.children)
                    is ArticleBlock.VideoBlock -> Unit
                    is ArticleBlock.AuthorCardBlock -> block.avatarUrl?.let { appendHttpUrl(out, it) }
                    else -> Unit
                }
            }
        }
        walk(blocks)
    }
}
