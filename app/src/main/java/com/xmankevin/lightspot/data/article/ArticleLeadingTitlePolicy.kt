package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment

/** 页面大标题与正文开头相同的标题块只留一份。 */
object ArticleLeadingTitlePolicy {

    fun normalize(text: String): String = text
        .replace(Regex("&#8217;|&#x2019;|&rsquo;|&#39;|&apos;", RegexOption.IGNORE_CASE), "'")
        .replace('’', '\'')
        .replace('‘', '\'')
        .replace('ʼ', '\'')
        .replace('“', '"')
        .replace('”', '"')
        .replace('—', '-')
        .replace('–', '-')
        .replace('−', '-')
        .replace(Regex("[\\u200B-\\u200D\\uFEFF]"), "")
        .replace(Regex("\\s+"), " ")
        .trim()

    fun sameTitle(displayTitle: String, blockText: String): Boolean {
        val title = normalize(displayTitle)
        val block = normalize(blockText)
        if (title.isEmpty() || block.isEmpty()) return false
        if (title.equals(block, ignoreCase = true)) return true
        if (block.length >= 8 && title.startsWith(block, ignoreCase = true)) return true
        if (title.length >= 8 && block.startsWith(title, ignoreCase = true) && block.length <= title.length + 48) {
            return true
        }
        val titleMain = mainPart(title)
        val blockMain = mainPart(block)
        return titleMain.equals(block, ignoreCase = true) ||
            blockMain.equals(title, ignoreCase = true) ||
            (titleMain.length >= 8 && titleMain.equals(blockMain, ignoreCase = true))
    }

    private fun mainPart(text: String): String {
        var value = text
        for (separator in listOf(" · ", " • ", " | ", " - ", " — ", " – ", "：", ": ")) {
            value = value.substringBefore(separator)
        }
        return value.trim()
    }

    fun dropDuplicateLeadingHeadings(
        displayTitle: String?,
        blocks: List<ArticleBlock>,
    ): List<ArticleBlock> {
        val title = normalize(displayTitle.orEmpty())
        if (title.isEmpty() || blocks.isEmpty()) return blocks
        val kept = blocks.toMutableList()
        var index = 0
        var seenBody = false
        while (index < kept.size && !seenBody) {
            val text = plain(kept[index])
            if (text.isEmpty()) {
                index++
                continue
            }
            if (sameTitle(title, text)) {
                kept.removeAt(index)
                continue
            }
            if (text.length > title.length + 40) seenBody = true
            else index++
        }
        return kept
    }

    private fun plain(block: ArticleBlock): String = when (block) {
        is ArticleBlock.HeadingBlock -> spansText(block.spans)
        is ArticleBlock.ParagraphBlock -> spansText(block.spans)
        else -> ""
    }

    private fun spansText(spans: List<SpanSegment>): String =
        spans.joinToString(separator = "") { span ->
            when (span) {
                is SpanSegment.TextSpan -> span.text
                else -> ""
            }
        }
}
