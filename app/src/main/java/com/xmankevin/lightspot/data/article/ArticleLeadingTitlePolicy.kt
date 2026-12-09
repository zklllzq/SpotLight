package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment

/**
 * 页面大标题与正文开头相同的标题块只留一份。
 * 大标题是原文，正文块已过展示格式化；比较不看格式化会改动的空白、全角半角、省略号写法与句末句号。
 */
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
        val titleKey = matchKey(title)
        val blockKey = matchKey(block)
        if (titleKey.isEmpty() || blockKey.isEmpty()) return false
        if (titleKey.equals(blockKey, ignoreCase = true)) return true
        if (blockKey.length >= 8 && titleKey.startsWith(blockKey, ignoreCase = true)) return true
        if (titleKey.length >= 8 && blockKey.startsWith(titleKey, ignoreCase = true) && blockKey.length <= titleKey.length + 48) {
            return true
        }
        val titleMain = matchKey(mainPart(title))
        val blockMain = matchKey(mainPart(block))
        return titleMain.equals(blockKey, ignoreCase = true) ||
            blockMain.equals(titleKey, ignoreCase = true) ||
            (titleMain.length >= 8 && titleMain.equals(blockMain, ignoreCase = true))
    }

    private fun matchKey(normalized: String): String {
        val out = StringBuilder(normalized.length)
        for (ch in normalized) {
            when (ch) {
                ' ' -> Unit
                '，' -> out.append(',')
                '。' -> out.append('.')
                '；' -> out.append(';')
                '：' -> out.append(':')
                '！' -> out.append('!')
                '？' -> out.append('?')
                '（' -> out.append('(')
                '）' -> out.append(')')
                '％' -> out.append('%')
                '…', '⋯' -> out.append("...")
                else -> out.append(ch)
            }
        }
        return out.trimEnd('.').toString()
    }

    private fun mainPart(text: String): String {
        var value = text
        for (separator in listOf(" · ", " • ", " | ", " - ", " — ", " – ", "：", ": ")) {
            value = value.substringBefore(separator)
        }
        return value.trim()
    }

    /**
     * 展示译文时传 [sourceTitle] / [sourceBlocks]（原文标题与原文块）：标题和正文分开翻译，译文字面未必一致，
     * 改按原文里标题块的位置去掉译文同位置的块。译文块与原文块逐位对齐（[ArticleTranslatedBlocksMerge]），
     * 对不齐或该位置的译文比标题长出一截时不按位置删，只按字面比。
     */
    fun dropDuplicateLeadingHeadings(
        displayTitle: String?,
        blocks: List<ArticleBlock>,
        sourceTitle: String? = null,
        sourceBlocks: List<ArticleBlock>? = null,
    ): List<ArticleBlock> {
        if (blocks.isEmpty()) return blocks
        val drop = leadingTitleIndices(displayTitle, blocks)
        if (sourceTitle != null && sourceBlocks != null) {
            drop += alignTranslatedTitles(displayTitle, blocks, sourceTitle, sourceBlocks).indices
        }
        if (drop.isEmpty()) return blocks
        return blocks.filterIndexed { index, _ -> index !in drop }
    }

    /**
     * 译文按位置去标题没有执行的原因。原文里没有可对上的标题、或者位置对齐并且已经去掉时返回 null。
     * 调试包据此各记一次，正式包不调用。
     */
    fun translatedTitleAlignmentSkipReason(
        displayTitle: String?,
        blocks: List<ArticleBlock>,
        sourceTitle: String,
        sourceBlocks: List<ArticleBlock>,
    ): String? = alignTranslatedTitles(displayTitle, blocks, sourceTitle, sourceBlocks).skipReason

    /** 同一篇文章、同一原因只记一次。返回 true 表示这次该写日志。 */
    fun claimTranslatedTitleAlignmentLog(link: String, reason: String): Boolean =
        loggedAlignmentSkips.add("$link\n$reason")

    private fun leadingTitleIndices(displayTitle: String?, blocks: List<ArticleBlock>): MutableSet<Int> {
        val out = LinkedHashSet<Int>()
        val title = normalize(displayTitle.orEmpty())
        if (title.isEmpty()) return out
        for ((index, block) in blocks.withIndex()) {
            val text = plain(block)
            if (text.isEmpty()) continue
            if (sameTitle(title, text)) {
                out += index
                continue
            }
            if (text.length > title.length + 40) break
        }
        return out
    }

    private data class TranslatedTitleAlignment(val indices: Set<Int>, val skipReason: String?)

    private val loggedAlignmentSkips = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    private fun alignTranslatedTitles(
        displayTitle: String?,
        blocks: List<ArticleBlock>,
        sourceTitle: String,
        sourceBlocks: List<ArticleBlock>,
    ): TranslatedTitleAlignment {
        val sourceIndices = leadingTitleIndices(sourceTitle, sourceBlocks)
        if (sourceIndices.isEmpty()) return TranslatedTitleAlignment(emptySet(), null)
        if (blocks.size < sourceBlocks.size) {
            return TranslatedTitleAlignment(emptySet(), "blockCount shown=${blocks.size} source=${sourceBlocks.size}")
        }
        for (index in 0..sourceIndices.max()) {
            if (!sameShape(sourceBlocks[index], blocks[index])) {
                val sourceName = sourceBlocks[index].javaClass.simpleName
                val shownName = blocks[index].javaClass.simpleName
                return TranslatedTitleAlignment(emptySet(), "shapeMismatch index=$index source=$sourceName shown=$shownName")
            }
        }
        val titleLength = matchKey(normalize(displayTitle.orEmpty())).length
            .takeIf { it > 0 } ?: matchKey(normalize(sourceTitle)).length
        val indices = LinkedHashSet<Int>()
        var skipReason: String? = null
        for (index in sourceIndices) {
            val key = matchKey(normalize(plain(blocks[index])))
            if (key.isNotEmpty() && key.length <= titleLength + 48) {
                indices += index
            } else if (skipReason == null) {
                skipReason = if (key.isEmpty()) {
                    "translatedTitleBlank index=$index"
                } else {
                    "translatedLongerThanTitle index=$index shownChars=${key.length} titleChars=$titleLength"
                }
            }
        }
        return TranslatedTitleAlignment(indices, if (indices.isEmpty()) skipReason else null)
    }

    private fun sameShape(source: ArticleBlock, shown: ArticleBlock): Boolean {
        val sourceText = source is ArticleBlock.HeadingBlock || source is ArticleBlock.ParagraphBlock
        val shownText = shown is ArticleBlock.HeadingBlock || shown is ArticleBlock.ParagraphBlock
        return if (sourceText || shownText) sourceText == shownText else source::class == shown::class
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
