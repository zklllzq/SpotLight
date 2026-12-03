package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment

/**
 * 浏览器抽出来的可见文字里，有没有一段能当文章读。
 * 按钮、导航、落地页标签拼在一起不算。
 */
object ArticleProsePolicy {
    const val MinParagraphChars = 160

    /** 一个中日韩字的信息量约等于三个拉丁字母；按字母数算会把中文短段整篇判成标签。 */
    private const val CjkCharWeight = 3

    fun isArticleBody(blocks: List<ArticleBlock>): Boolean =
        blocks.any { block -> weightedLength(plain(block)) >= MinParagraphChars }

    internal fun weightedLength(text: String): Int {
        var total = 0
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            total += if (isCjk(cp)) CjkCharWeight else 1
            i += Character.charCount(cp)
        }
        return total
    }

    private fun isCjk(cp: Int): Boolean = when (Character.UnicodeScript.of(cp)) {
        Character.UnicodeScript.HAN,
        Character.UnicodeScript.HIRAGANA,
        Character.UnicodeScript.KATAKANA,
        Character.UnicodeScript.HANGUL,
        -> true
        else -> false
    }

    private fun plain(block: ArticleBlock): String = when (block) {
        is ArticleBlock.ParagraphBlock -> spans(block.spans)
        is ArticleBlock.QuoteBlock -> spans(block.spans)
        is ArticleBlock.HeadingBlock -> spans(block.spans)
        else -> ""
    }

    private fun spans(spans: List<SpanSegment>): String =
        spans.joinToString(separator = "") { span ->
            when (span) {
                is SpanSegment.TextSpan -> span.text
                else -> ""
            }
        }.replace(Regex("\\s+"), " ").trim()
}
