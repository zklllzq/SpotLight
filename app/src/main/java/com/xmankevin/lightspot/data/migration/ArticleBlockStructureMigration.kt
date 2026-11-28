package com.xmankevin.lightspot.data.migration

import com.xmankevin.lightspot.data.article.svg.SvgEmbeddedImageUrls
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment

/**
 * 旧解析留在磁盘里的结构错误，读盘时本地修好，不再联网重拉：
 * - 图库箭头等装饰 SVG 去掉；
 * - 标题里收进来的插图拆成独立正文图，图后文字作图说，原链接保留。
 */
object ArticleBlockStructureMigration {

    data class UpgradeResult(
        val blocks: List<ArticleBlock>,
        val changed: Boolean,
    )

    fun upgradeBlocks(blocks: List<ArticleBlock>): UpgradeResult {
        var changed = false
        val out = ArrayList<ArticleBlock>(blocks.size)
        for (block in blocks) {
            when (block) {
                is ArticleBlock.SvgBlock -> {
                    if (SvgEmbeddedImageUrls.isDecorativeMarkup(block.svgContent)) {
                        changed = true
                    } else {
                        out.add(block)
                    }
                }
                is ArticleBlock.HeadingBlock -> {
                    val split = splitHeadingImages(block)
                    if (split == null) {
                        out.add(block)
                    } else {
                        changed = true
                        out.addAll(split)
                    }
                }
                is ArticleBlock.QuoteBlock -> {
                    val nested = upgradeBlocks(block.children)
                    if (nested.changed) changed = true
                    out.add(if (nested.changed) block.copy(children = nested.blocks) else block)
                }
                is ArticleBlock.CollapsibleBlock -> {
                    val nested = upgradeBlocks(block.children)
                    if (nested.changed) changed = true
                    out.add(if (nested.changed) block.copy(children = nested.blocks) else block)
                }
                else -> out.add(block)
            }
        }
        return UpgradeResult(blocks = if (changed) out else blocks, changed = changed)
    }

    private fun splitHeadingImages(block: ArticleBlock.HeadingBlock): List<ArticleBlock>? {
        val firstImage = block.spans.indexOfFirst { it is SpanSegment.InlineImageSpan }
        if (firstImage < 0) return null
        val out = ArrayList<ArticleBlock>()
        val titleSpans = block.spans.subList(0, firstImage)
        if (plainText(titleSpans).isNotBlank()) {
            out.add(block.copy(spans = titleSpans))
        }
        var index = firstImage
        while (index < block.spans.size) {
            val image = block.spans[index] as? SpanSegment.InlineImageSpan
            if (image == null) {
                index++
                continue
            }
            var end = index + 1
            while (end < block.spans.size && block.spans[end] !is SpanSegment.InlineImageSpan) end++
            val trailing = block.spans.subList(index + 1, end)
            val caption = plainText(trailing).replace(Regex("\\s+"), " ").trim().takeIf { it.isNotEmpty() }
            val hasLink = trailing.any { span ->
                (span is SpanSegment.TextSpan && !span.link.isNullOrBlank()) || span is SpanSegment.LinkDecorationSpan
            }
            out.add(
                ArticleBlock.ImageBlock(
                    url = image.url,
                    caption = caption,
                    captionSpans = if (caption != null && hasLink) trailing.toList() else emptyList(),
                ),
            )
            index = end
        }
        return out
    }

    private fun plainText(spans: List<SpanSegment>): String =
        spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text }
}
