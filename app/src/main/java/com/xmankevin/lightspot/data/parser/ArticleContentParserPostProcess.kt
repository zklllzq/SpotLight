package com.xmankevin.lightspot.data.parser

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import org.jsoup.nodes.Element
import java.util.Locale



internal fun ArticleContentParser.postProcessBlocks(blocks: List<ArticleBlock>, isIfanrDomain: Boolean): List<ArticleBlock> {
        if (blocks.isEmpty()) return blocks
        return if (isIfanrDomain) {
            mergeEmojiHeadlinePairs(mergeIconHeadlinePairs(blocks))
        } else {
            blocks
        }
    }

    /** ifanr 早报：float:left emoji 段落 + 标题段落 → 同行 InlineImageSpan + 标题。 */
internal fun ArticleContentParser.mergeEmojiHeadlinePairs(blocks: List<ArticleBlock>): List<ArticleBlock> {
        val out = mutableListOf<ArticleBlock>()
        var i = 0
        while (i < blocks.size) {
            val cur = blocks[i]
            if (cur is ArticleBlock.ParagraphBlock && isEmojiOnlyParagraph(cur) && i + 1 < blocks.size) {
                val next = blocks[i + 1]
                if (next is ArticleBlock.ParagraphBlock && isShortHeadlineParagraph(next)) {
                    val emojiText = cur.spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text }.trim()
                    val headline = next.spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text }.trim()
                    if (emojiText.isNotBlank() && headline.isNotBlank()) {
                        out.add(
                            ArticleBlock.ParagraphBlock(
                                spans = listOf(
                                    SpanSegment.TextSpan(text = emojiText),
                                    SpanSegment.TextSpan(text = headline),
                                ),
                            ),
                        )
                        i += 2
                        continue
                    }
                }
            }
            out.add(cur)
            i++
        }
        return out
    }

internal fun ArticleContentParser.isEmojiOnlyParagraph(block: ArticleBlock.ParagraphBlock): Boolean {
        val text = block.spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text }.trim()
        if (text.isBlank() || text.length > 6) return false
        if (block.spans.any { it is SpanSegment.InlineImageSpan }) return false
        return !text.any { it.isLetterOrDigit() }
    }

internal fun ArticleContentParser.mergeIconHeadlinePairs(blocks: List<ArticleBlock>): List<ArticleBlock> {
        val out = mutableListOf<ArticleBlock>()
        var i = 0
        while (i < blocks.size) {
            val cur = blocks[i]
            if (cur is ArticleBlock.ImageBlock && isSmallSummaryIconImage(cur) && i + 1 < blocks.size) {
                val next = blocks[i + 1]
                if (next is ArticleBlock.ParagraphBlock && isShortHeadlineParagraph(next)) {
                    val headline = next.spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text }.trim()
                    if (headline.isNotBlank()) {
                        out.add(
                            ArticleBlock.ParagraphBlock(
                                spans = listOf(
                                    SpanSegment.InlineImageSpan(url = cur.url),
                                    SpanSegment.TextSpan(text = " $headline"),
                                ),
                            ),
                        )
                        i += 2
                        continue
                    }
                }
            }
            out.add(cur)
            i++
        }
        return out
    }

internal fun ArticleContentParser.isSmallSummaryIconImage(block: ArticleBlock.ImageBlock): Boolean {
        if (!block.caption.isNullOrBlank()) return false
        val w = block.width
        val h = block.height
        if (w != null && h != null && w <= 96 && h <= 96) return true
        if (w != null && w <= 96) return true
        if (h != null && h <= 96) return true
        return block.url.contains("icon", ignoreCase = true) ||
            block.url.contains("emoji", ignoreCase = true)
    }

internal fun ArticleContentParser.isShortHeadlineParagraph(block: ArticleBlock.ParagraphBlock): Boolean {
        val text = block.spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text }.trim()
        return text.isNotBlank() && text.length <= 80 && block.spans.none { it is SpanSegment.InlineImageSpan }
    }

internal fun ArticleContentParser.tryPromoteToHeadingBlock(el: Element, out: MutableList<ArticleBlock>): Boolean {
        val tag = el.tagName().lowercase(Locale.ROOT)
        if (tag !in setOf("p", "div", "span")) return false
        el.parent()?.tagName()?.lowercase(Locale.ROOT)?.let { parentTag ->
            if (parentTag in setOf("blockquote", "li", "td", "th", "figcaption")) return false
        }
        if (hasStructuralBlockDescendant(el)) return false
        val text = normalizeText(el.text())
        if (text.isBlank() || text.length > 40) return false
        if (out.lastOrNull() is ArticleBlock.HeadingBlock) return false

        val attrs = (el.className() + " " + el.id()).lowercase(Locale.ROOT)
        val headingClass = listOf("title", "heading", "section-title", "subtitle")
            .any { it in attrs && "site-title" !in attrs && "nav" !in attrs }
        val hashHeading = text.startsWith("#") && text.length <= 30

        val strongEls = el.select("strong, b")
        val strongOnly = strongEls.size == 1 &&
            normalizeText(strongEls.first()!!.text()).length >= (text.length * 0.9).toInt()

        val level = when {
            hashHeading -> 3
            headingClass -> if ("subtitle" in attrs) 3 else 2
            strongOnly -> 3
            else -> return false
        }
        val bodyText = if (hashHeading) text.removePrefix("#").trim() else text
        val preserveWs = parseInlineStyle(el.attr("style")).whiteSpace in listOf("pre", "pre-wrap", "pre-line")
        val spans = parseInlineContent(el, preserveWhitespace = preserveWs, linkifyBareUrls = true)
            .map { seg ->
                if (seg is SpanSegment.TextSpan && hashHeading) seg.copy(text = bodyText) else seg
            }
        if (spans.isEmpty()) return false
        val styleAttrs = parseInlineStyle(el.attr("style"))
        out.add(
            ArticleBlock.HeadingBlock(
                level = level,
                spans = spans,
                textAlign = parseTextAlignToInt(styleAttrs.textAlign ?: el.attr("align")),
                direction = styleAttrs.direction ?: el.attr("dir").takeIf { it.isNotBlank() },
            ),
        )
        return true
    }

internal fun ArticleContentParser.tryPromoteHeroImageBlock(
        el: Element,
        spans: List<SpanSegment>,
        imgEl: Element,
        out: MutableList<ArticleBlock>,
    ): Boolean {
        if (isEmojiRasterImageElement(imgEl)) return false
        val captionText = spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text }.trim()
        val cls = (el.className() + " " + imgEl.className()).lowercase(Locale.ROOT)
        val heroClass = listOf("hero", "lead", "featured", "cover", "banner", "head")
            .any { it in cls }
        val heroCaption = captionText.contains("图片来自") || captionText.contains("图源")
        val w = imgEl.attr("width").toIntOrNull()
        val h = imgEl.attr("height").toIntOrNull()
        val largeEnough = (w ?: 0) >= 200 || (h ?: 0) >= 150
        val inlineImage = spans.any { it is SpanSegment.InlineImageSpan }
        if (!inlineImage && !heroClass && !heroCaption && !largeEnough) return false
        if (captionText.length > 120 && !heroCaption) return false
        val cap = captionText.takeIf { it.isNotBlank() && !it.equals("图片", ignoreCase = true) }
        parseImageElement(imgEl, captionOverride = cap, container = el)?.let {
            out.add(it)
            return true
        }
        return false
    }
