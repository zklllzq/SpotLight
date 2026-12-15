package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ListItem
import com.xmankevin.lightspot.data.model.SpanSegment

/** 正文整项内的一段：[layered] 为一组连续文字块，共用一个绘制层；否则是单个不套层的块。 */
internal data class ArticleBodyLayerSegment(val start: Int, val endExclusive: Int, val layered: Boolean)

/**
 * 正文整项只有一个图层时，补块、图片定尺寸、位图到达都会让整篇已加载文字重画。
 * 连续文字块按约一屏字数合成一组、各占一层，变化只重画所在那一组；层数随正文高度增长，不随块数增长。
 *
 * 图片、HDR、实况、视频、嵌入、公式、SVG、可折叠块与含行内图的文字块一律不入组、不套层，保持原结构。
 * 分组只由该块及其之前的块决定：补块只会续上最后一组或新开一组，已挂上的块不会换组（换组即卸载重挂）。
 */
internal object ArticleBodyTextLayerPolicy {
    /** 约一屏正文的字数；按 CJK 估，拉丁文同字数更矮，组只会更小。 */
    const val GROUP_CHAR_BUDGET = 1200
    const val GROUP_MAX_BLOCKS = 16

    fun segments(blocks: List<ArticleBlock>): List<ArticleBodyLayerSegment> {
        val out = ArrayList<ArticleBodyLayerSegment>()
        var groupStart = -1
        var groupChars = 0
        fun closeGroup(end: Int) {
            if (groupStart >= 0) out += ArticleBodyLayerSegment(groupStart, end, layered = true)
            groupStart = -1
            groupChars = 0
        }
        for (index in blocks.indices) {
            val weight = textWeight(blocks[index])
            if (weight == null) {
                closeGroup(index)
                out += ArticleBodyLayerSegment(index, index + 1, layered = false)
                continue
            }
            if (groupStart >= 0 &&
                (groupChars + weight > GROUP_CHAR_BUDGET || index - groupStart >= GROUP_MAX_BLOCKS)
            ) {
                closeGroup(index)
            }
            if (groupStart < 0) groupStart = index
            groupChars += weight
        }
        closeGroup(blocks.size)
        return out
    }

    /** 可入组的纯文字块返回字数；媒体或含媒体的块返回 null。 */
    fun textWeight(block: ArticleBlock): Int? = when (block) {
        is ArticleBlock.ParagraphBlock -> spansWeight(block.spans)
        is ArticleBlock.HeadingBlock -> spansWeight(block.spans)
        is ArticleBlock.QuoteBlock -> if (block.children.isEmpty()) {
            spansWeight(block.spans)
        } else {
            block.children.sumOfOrNull { textWeight(it) }
        }
        is ArticleBlock.ListBlock -> block.items.sumOfOrNull { listItemWeight(it) }
        is ArticleBlock.CodeBlock -> block.code.length
        is ArticleBlock.DividerBlock -> 0
        is ArticleBlock.DefinitionListBlock -> block.items.sumOfOrNull { item ->
            val term = spansWeight(item.term) ?: return@sumOfOrNull null
            item.definitions.sumOfOrNull { spansWeight(it) }?.let { term + it }
        }
        is ArticleBlock.TableBlock -> {
            val caption = block.caption?.let { spansWeight(it) ?: return null } ?: 0
            block.rows.sumOfOrNull { row -> row.cells.sumOfOrNull { spansWeight(it.spans) } }?.let { caption + it }
        }
        else -> null
    }

    private fun listItemWeight(item: ListItem): Int? {
        val own = spansWeight(item.spans) ?: return null
        val children = item.children ?: return own
        return children.sumOfOrNull { listItemWeight(it) }?.let { own + it }
    }

    private fun spansWeight(spans: List<SpanSegment>): Int? {
        var chars = 0
        for (span in spans) {
            chars += when (span) {
                is SpanSegment.TextSpan -> span.text.length
                is SpanSegment.LinkDecorationSpan -> span.symbol.length
                is SpanSegment.InlineImageSpan -> return null
            }
        }
        return chars
    }

    private inline fun <T> List<T>.sumOfOrNull(weight: (T) -> Int?): Int? {
        var sum = 0
        for (item in this) sum += weight(item) ?: return null
        return sum
    }
}
