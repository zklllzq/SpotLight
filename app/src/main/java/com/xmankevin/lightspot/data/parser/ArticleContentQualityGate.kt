package com.xmankevin.lightspot.data.parser

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ListItem
import com.xmankevin.lightspot.data.model.SpanSegment

data class ArticleContentQualityReport(
    val score: Int,
    val textLength: Int,
    val paragraphCount: Int,
    val imageCount: Int,
    val rejectReason: String? = null,
)

object ArticleContentQualityGate {
    fun evaluate(blocks: List<ArticleBlock>, title: String?): ArticleContentQualityReport {
        val textLength = blocks.totalTextLength()
        val paragraphCount = blocks.count { it is ArticleBlock.ParagraphBlock }
        val imageCount = blocks.count { it is ArticleBlock.ImageBlock }
        val headingCount = blocks.count { it is ArticleBlock.HeadingBlock }
        val titleHit = title?.takeIf { it.isNotBlank() }?.let { t ->
            blocks.any { block ->
                block is ArticleBlock.HeadingBlock &&
                    block.spans.filterIsInstance<SpanSegment.TextSpan>().any { it.text.contains(t.take(8)) }
            }
        } == true
        var score = 0
        if (textLength >= 400) score += 40 else score += (textLength / 10).coerceAtMost(40)
        if (paragraphCount >= 5) score += 25 else score += (paragraphCount * 5).coerceAtMost(25)
        if (imageCount > 0) score += 10
        if (headingCount > 0) score += 5
        if (titleHit) score += 10
        if (blocks.size >= 8) score += 15
        val rejectReason = when {
            textLength < 80 -> "TEXT_TOO_SHORT"
            paragraphCount < 2 && imageCount <= 1 -> "TOO_FEW_PARAGRAPHS"
            else -> null
        }
        return ArticleContentQualityReport(score = score.coerceIn(0, 100), textLength = textLength, paragraphCount = paragraphCount, imageCount = imageCount, rejectReason = rejectReason)
    }
}

private fun List<ArticleBlock>.totalTextLength(): Int {
    fun spanLen(spans: List<SpanSegment>) = spans.filterIsInstance<SpanSegment.TextSpan>().sumOf { it.text.length }
    fun walkList(items: List<ListItem>): Int = items.sumOf { spanLen(it.spans) + (it.children?.let { c -> walkList(c) } ?: 0) }
    return this.sumOf { block ->
        when (block) {
            is ArticleBlock.HeadingBlock -> spanLen(block.spans)
            is ArticleBlock.ParagraphBlock -> spanLen(block.spans)
            is ArticleBlock.QuoteBlock -> spanLen(block.spans) + block.children.totalTextLength()
            is ArticleBlock.ListBlock -> walkList(block.items)
            is ArticleBlock.CodeBlock -> block.code.length
            is ArticleBlock.CollapsibleBlock -> block.children.totalTextLength()
            else -> 0
        }
    }
}

/**
 * 按容器解析正文时，导航壳常常先被选中。被质量门拒掉的只留最长一段作候选；
 * 后面的容器或正文主体更短时仍用它，更长时用后者。
 */
internal class ArticleShellCandidatePolicy {
    private var shell: List<ArticleBlock>? = null
    private var shellLength = 0

    /** 合格返回 true；只有一段但那段是成句正文也算合格（短讯），其余按正文长度留作候选。 */
    fun accept(blocks: List<ArticleBlock>): Boolean {
        val quality = ArticleContentQualityGate.evaluate(blocks, null)
        if (quality.rejectReason == null) return true
        if (com.xmankevin.lightspot.data.article.ArticleProsePolicy.isArticleBody(blocks)) return true
        if (quality.textLength > shellLength) {
            shell = blocks.toList()
            shellLength = quality.textLength
        }
        return false
    }

    fun longerOf(blocks: List<ArticleBlock>): List<ArticleBlock> {
        val kept = shell ?: return blocks
        return if (shellLength > ArticleContentQualityGate.evaluate(blocks, null).textLength) kept else blocks
    }
}
