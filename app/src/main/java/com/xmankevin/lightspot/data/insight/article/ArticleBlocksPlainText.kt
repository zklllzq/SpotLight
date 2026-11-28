package com.xmankevin.lightspot.data.insight.article
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ListItem
import com.xmankevin.lightspot.data.model.SpanSegment

/** 正文块达到该字符数时，视为可用「全文」参与 AI 速览（区别于仅 RSS 摘要）。 */
const val MIN_PLAIN_TEXT_CHARS_FOR_FULL_BODY_INSIGHT: Int = 400

private fun textFromSpans(spans: List<SpanSegment>): String =
    spans.joinToString("") { seg ->
        when (seg) {
            is SpanSegment.TextSpan -> seg.text
            is SpanSegment.LinkDecorationSpan -> seg.symbol
            is SpanSegment.InlineImageSpan -> ""
        }
    }

private fun walkListItems(items: List<ListItem>): String =
    items.joinToString("\n") { item ->
        buildString {
            append(textFromSpans(item.spans))
            item.children?.let { append("\n").append(walkListItems(it)) }
        }
    }

/**
 * 将正文块展平为纯文本，供 LLM 生成速览；省略作者卡片等干扰块，长度上限避免撑爆 prompt。
 */
/** 估算正文块字符量（不拼接整段字符串，供打开文章后判断是否可升级全文速览）。 */
fun articleBlocksPlainTextCharCount(blocks: List<ArticleBlock>): Int {
    fun textFromSpans(spans: List<SpanSegment>): Int =
        spans.filterIsInstance<SpanSegment.TextSpan>().sumOf { it.text.length }
    fun walkListItems(items: List<ListItem>): Int =
        items.sumOf { textFromSpans(it.spans) + (it.children?.let { walkListItems(it) } ?: 0) }
    fun walk(blocks: List<ArticleBlock>): Int = blocks.sumOf { block ->
        when (block) {
            is ArticleBlock.HeadingBlock -> textFromSpans(block.spans)
            is ArticleBlock.ParagraphBlock -> textFromSpans(block.spans)
            is ArticleBlock.QuoteBlock -> textFromSpans(block.spans) + walk(block.children)
            is ArticleBlock.ListBlock -> walkListItems(block.items)
            is ArticleBlock.DefinitionListBlock -> block.items.sumOf { item ->
                textFromSpans(item.term) + item.definitions.sumOf { textFromSpans(it) }
            }
            is ArticleBlock.CodeBlock -> block.code.length
            is ArticleBlock.MathBlock -> block.latex.length
            is ArticleBlock.ImageBlock -> block.caption?.length ?: 0
            is ArticleBlock.TableBlock -> (block.caption?.let { textFromSpans(it) } ?: 0) +
                block.rows.sumOf { row -> row.cells.sumOf { textFromSpans(it.spans) } }
            is ArticleBlock.CollapsibleBlock -> block.summary.length + walk(block.children)
            is ArticleBlock.MiniProgramBlock -> block.title?.length ?: 0
            is ArticleBlock.EmbedWebBlock -> 0
            is ArticleBlock.EventCardBlock -> 0
            is ArticleBlock.AuthorCardBlock -> 0
            is ArticleBlock.DividerBlock -> 0
            is ArticleBlock.VideoBlock -> 0
            is ArticleBlock.AudioBlock -> 0
            is ArticleBlock.SvgBlock -> 0
            is ArticleBlock.UnsupportedBlock -> block.raw.length
        }
    }
    return walk(blocks)
}

fun articleBlocksPlainTextForLlm(blocks: List<ArticleBlock>, maxChars: Int = 12_000): String {
    val parts = mutableListOf<String>()
    fun walk(blocks: List<ArticleBlock>) {
        for (block in blocks) {
            when (block) {
                is ArticleBlock.HeadingBlock -> parts.add(textFromSpans(block.spans))
                is ArticleBlock.ParagraphBlock -> parts.add(textFromSpans(block.spans))
                is ArticleBlock.QuoteBlock -> {
                    if (block.spans.isNotEmpty()) parts.add(textFromSpans(block.spans))
                    if (block.children.isNotEmpty()) walk(block.children)
                }
                is ArticleBlock.ListBlock -> parts.add(walkListItems(block.items))
                is ArticleBlock.DefinitionListBlock -> {
                    for (di in block.items) {
                        parts.add(textFromSpans(di.term))
                        for (def in di.definitions) parts.add(textFromSpans(def))
                    }
                }
                is ArticleBlock.CodeBlock -> parts.add(block.code)
                is ArticleBlock.MathBlock -> parts.add(block.latex)
                is ArticleBlock.ImageBlock -> block.caption?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
                is ArticleBlock.TableBlock -> {
                    block.caption?.let { parts.add(textFromSpans(it)) }
                    for (row in block.rows) {
                        for (cell in row.cells) parts.add(textFromSpans(cell.spans))
                    }
                }
                is ArticleBlock.CollapsibleBlock -> {
                    parts.add(block.summary)
                    walk(block.children)
                }
                is ArticleBlock.MiniProgramBlock -> block.title?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
                is ArticleBlock.EmbedWebBlock -> Unit
                is ArticleBlock.EventCardBlock -> Unit
                is ArticleBlock.AuthorCardBlock -> Unit
                is ArticleBlock.DividerBlock -> Unit
                is ArticleBlock.VideoBlock -> Unit
                is ArticleBlock.AudioBlock -> Unit
                is ArticleBlock.SvgBlock -> Unit
                is ArticleBlock.UnsupportedBlock -> parts.add(block.raw)
            }
        }
    }
    walk(blocks)
    return parts
        .map { it.replace("\u00A0", " ").trim() }
        .filter { it.isNotBlank() }
        .joinToString("\n")
        .take(maxChars)
}
