package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment

/** 「需要 JavaScript」一类空壳，不当可复用正文。 */
object JavaScriptShellBodyPolicy {

    fun isPlaceholderText(text: String): Boolean {
        val folded = text.lowercase().replace(Regex("\\s+"), " ")
        if (folded.isBlank()) return false
        val markers = listOf(
            "needs javascript",
            "need javascript",
            "enable javascript",
            "javascript is required",
            "javascript is disabled",
            "请启用 javascript",
            "需要 javascript",
            "需要启用 javascript",
        )
        if (markers.none { folded.contains(it) } || folded.length >= 400) return false
        val withoutMarker = markers.fold(folded) { acc, marker -> acc.replace(marker, "") }
        return withoutMarker.replace(Regex("[^\\p{L}\\p{N}]+"), "").length < 40
    }

    fun blocksAreOnlyShell(blocks: List<ArticleBlock>): Boolean {
        val text = blocks.joinToString(separator = "\n") { block ->
            when (block) {
                is ArticleBlock.ParagraphBlock -> block.spans.joinToString("") { spanText(it) }
                is ArticleBlock.HeadingBlock -> block.spans.joinToString("") { spanText(it) }
                else -> ""
            }
        }
        val meaningful = blocks.any { it !is ArticleBlock.ParagraphBlock && it !is ArticleBlock.HeadingBlock }
        if (meaningful) return false
        return isPlaceholderText(text)
    }

    /** 5xx 且没有可读正文时，用户打开直接渲染原网页。 */
    fun opensOriginalPageImmediately(httpStatus: Int, hasReadableHtml: Boolean): Boolean =
        httpStatus in 500..599 && !hasReadableHtml

    private fun spanText(span: SpanSegment): String = when (span) {
        is SpanSegment.TextSpan -> span.text
        else -> ""
    }
}
