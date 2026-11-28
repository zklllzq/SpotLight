package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.data.llm.translate.ArticleBlocksTranslationSource

/**
 * 译文展示时：用译文文本块替换原文文本块，但**保留**原文媒体/结构块（图、视频等）。
 *
 * 翻译输入 [ArticleBlocksTranslationSource] 故意不携带 `<img>` URL；若仅用译文 HTML 重解析，
 * ImageBlock 会整表丢失。本合并在展示层系统性补回，不依赖某一篇文章。
 */
object ArticleTranslatedBlocksMerge {

    fun merge(original: List<ArticleBlock>, translated: List<ArticleBlock>): List<ArticleBlock> {
        if (original.isEmpty()) return translated
        if (translated.isEmpty()) return original
        val queue = ArrayDeque(translated)
        val merged = mergeInto(original, queue)
        if (queue.isEmpty()) return merged
        return merged + queue
    }

    private fun mergeInto(
        original: List<ArticleBlock>,
        queue: ArrayDeque<ArticleBlock>,
    ): List<ArticleBlock> {
        val out = ArrayList<ArticleBlock>(original.size + 4)
        for (block in original) {
            when (block) {
                is ArticleBlock.ImageBlock -> {
                    if (block.caption.isNullOrBlank()) {
                        out.add(block)
                    } else {
                        val translated = queue.removeFirstOrNull()
                        val text = translated?.let { plainText(it).trim() }?.takeIf { it.isNotEmpty() }
                        if (text == null) {
                            out.add(block)
                        } else {
                            val spans = (translated as? ArticleBlock.ParagraphBlock)?.spans.orEmpty()
                            val linked = spans.any { span ->
                                (span is SpanSegment.TextSpan && !span.link.isNullOrBlank()) ||
                                    span is SpanSegment.LinkDecorationSpan
                            }
                            out.add(
                                block.copy(
                                    caption = text,
                                    captionSpans = when {
                                        block.captionSpans == null -> null
                                        linked -> spans
                                        else -> emptyList()
                                    },
                                ),
                            )
                        }
                    }
                }
                is ArticleBlock.SvgBlock,
                is ArticleBlock.DividerBlock,
                is ArticleBlock.UnsupportedBlock,
                -> out.add(block)
                is ArticleBlock.VideoBlock,
                is ArticleBlock.AudioBlock,
                is ArticleBlock.MiniProgramBlock,
                is ArticleBlock.EmbedWebBlock,
                is ArticleBlock.EventCardBlock,
                -> {
                    // toHtml 会导出占位链接句，译文队列里对应一条，丢弃占位译句、保留原生媒体块
                    queue.removeFirstOrNull()
                    out.add(block)
                }
                is ArticleBlock.AuthorCardBlock -> {
                    // 姓名/简介可能被译成段；尽量丢弃等量文本，卡片仍用原文结构（头像 URL）
                    if (block.bio != null) {
                        queue.removeFirstOrNull()
                        queue.removeFirstOrNull()
                    } else {
                        queue.removeFirstOrNull()
                    }
                    out.add(block)
                }
                is ArticleBlock.QuoteBlock -> {
                    if (block.children.isNotEmpty()) {
                        out.add(block.copy(children = mergeInto(block.children, queue)))
                    } else {
                        // 译文队列用尽时保留原文块：失败段显示原文，禁止整段消失
                        out.add(takeOrSkip(queue) ?: block)
                    }
                }
                is ArticleBlock.CollapsibleBlock -> {
                    queue.removeFirstOrNull() // 摘要行
                    out.add(block.copy(children = mergeInto(block.children, queue)))
                }
                else -> {
                    // 空白原文块（排版空段）不消耗译文队列：译文侧对应空段重解析时会被丢弃，
                    // 若不跳过，其后所有块错位、尾部块轮空回退成原文
                    val blankOriginal = when (block) {
                        is ArticleBlock.ParagraphBlock -> spansText(block.spans).isBlank()
                        is ArticleBlock.HeadingBlock -> spansText(block.spans).isBlank()
                        else -> false
                    }
                    // 译文队列用尽时保留原文块：部分成功/结构错位时后文段落显示原文，禁止从界面消失
                    if (blankOriginal) out.add(block) else out.add(takeOrSkip(queue) ?: block)
                }
            }
        }
        return out
    }

    private fun takeOrSkip(queue: ArrayDeque<ArticleBlock>): ArticleBlock? =
        queue.removeFirstOrNull()

    private fun plainText(block: ArticleBlock): String = when (block) {
        is ArticleBlock.ParagraphBlock -> spansText(block.spans)
        is ArticleBlock.HeadingBlock -> spansText(block.spans)
        is ArticleBlock.QuoteBlock -> spansText(block.spans).ifBlank {
            block.children.joinToString("") { plainText(it) }
        }
        else -> ""
    }

    private fun spansText(spans: List<SpanSegment>): String =
        spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text }
}
