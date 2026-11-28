package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.DefinitionItem
import com.xmankevin.lightspot.data.model.ListItem
import com.xmankevin.lightspot.data.model.SpanSegment

/**
 * 收集正文块中出现的 http(s) 链接，用于只把当前正文涉及的条目编入 [cachedArticles]，
 * 避免资讯列表很大时对整表 `associateBy { link }` 造成解锁瞬间的大量分配与主线程压力。
 */
internal fun collectInlineArticleLinks(blocks: List<ArticleBlock>): Set<String> {
    val out = LinkedHashSet<String>()
    fun addUrl(u: String?) {
        val s = u?.trim().orEmpty()
        if (s.isNotEmpty() && (s.startsWith("http://", ignoreCase = true) || s.startsWith("https://", ignoreCase = true))) {
            out += s
        }
    }
    fun walkSpans(spans: List<SpanSegment>) {
        for (span in spans) {
            when (span) {
                is SpanSegment.TextSpan -> addUrl(span.link)
                is SpanSegment.LinkDecorationSpan -> addUrl(span.link)
                else -> Unit
            }
        }
    }
    fun walkListItems(items: List<ListItem>) {
        for (item in items) {
            walkSpans(item.spans)
            item.children?.let(::walkListItems)
        }
    }
    fun walkBlocks(blockList: List<ArticleBlock>) {
        for (block in blockList) {
            when (block) {
                is ArticleBlock.HeadingBlock -> walkSpans(block.spans)
                is ArticleBlock.ParagraphBlock -> walkSpans(block.spans)
                is ArticleBlock.QuoteBlock -> {
                    walkSpans(block.spans)
                    walkBlocks(block.children)
                }
                is ArticleBlock.ListBlock -> walkListItems(block.items)
                is ArticleBlock.DefinitionListBlock -> {
                    for (item in block.items) {
                        walkSpans(item.term)
                        for (defLine in item.definitions) walkSpans(defLine)
                    }
                }
                is ArticleBlock.TableBlock -> {
                    block.caption?.let(::walkSpans)
                    for (row in block.rows) {
                        for (cell in row.cells) walkSpans(cell.spans)
                    }
                }
                is ArticleBlock.CollapsibleBlock -> walkBlocks(block.children)
                is ArticleBlock.ImageBlock -> addUrl(block.url)
                is ArticleBlock.VideoBlock -> addUrl(block.url)
                is ArticleBlock.AudioBlock -> addUrl(block.url)
                is ArticleBlock.EmbedWebBlock -> addUrl(block.url)
                is ArticleBlock.EventCardBlock -> addUrl(
                    "https://img.ithome.com/app/calendar/event_detail.html?id=${block.eventId}"
                )
                is ArticleBlock.MiniProgramBlock -> addUrl(block.url)
                else -> Unit
            }
        }
    }
    walkBlocks(blocks)
    return out
}
