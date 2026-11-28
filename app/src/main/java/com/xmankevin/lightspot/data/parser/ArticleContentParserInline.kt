package com.xmankevin.lightspot.data.parser

import com.xmankevin.lightspot.data.model.SpanSegment
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

internal fun ArticleContentParser.parseInlineContent(
        container: Element,
        preserveWhitespace: Boolean = false,
        quoteDepth: Int = 0,
        linkifyBareUrls: Boolean = false,
        skipHeadingEmbeddedBlocks: Boolean = false,
    ): List<SpanSegment> {
        val spans = mutableListOf<SpanSegment>()
        for (node in container.childNodes()) {
            when (node) {
                is TextNode -> {
                    val text = if (preserveWhitespace) node.text() else normalizeInlineText(node.text())
                    if (text.isNotEmpty()) spans.add(SpanSegment.TextSpan(text = text, preserveWhitespace = preserveWhitespace))
                }

                is Element -> {
                    val nodeStyle = node.attr("style")
                    val nodeAttrs = if (nodeStyle.isNotBlank()) parseInlineStyle(nodeStyle) else null
                    when {
                        nodeAttrs?.display == "none" -> Unit
                        node.hasAttr("hidden") -> Unit
                        skipHeadingEmbeddedBlocks && node.isHeadingEmbeddedBlock() -> Unit
                        nodeAttrs?.visibility == "hidden" -> spans.add(SpanSegment.TextSpan(text = "\u00A0"))
                        else -> when (node.tagName().lowercase()) {
                        "br" -> {
                            // 正常 white-space 下浏览器将段落内 <br> 视为换行，但资讯站常用 <br> 做窄屏版式，
                            // 阅读器里会变成生硬的三行（如 IT 之家「线索投递」行）。非 pre 类段落改为空格，与行内源码换行折叠一致。
                            if (spans.isNotEmpty()) {
                                if (preserveWhitespace) {
                                    spans.add(
                                        SpanSegment.TextSpan(text = "\n", preserveWhitespace = true)
                                    )
                                } else {
                                    val last = spans.last()
                                    val needSpace = last !is SpanSegment.TextSpan || !last.text.endsWith(' ')
                                    if (needSpace) spans.add(SpanSegment.TextSpan(text = " "))
                                }
                            }
                        }
                        "strong", "b" -> {
                            val text = normalizeText(node.text())
                            if (text.isNotEmpty()) spans.add(SpanSegment.TextSpan(text = text, bold = true))
                        }
                        "em", "i" -> {
                            val text = normalizeText(node.text())
                            if (text.isNotEmpty()) spans.add(SpanSegment.TextSpan(text = text, italic = true))
                        }
                        "q" -> {
                            val open = if (quoteDepth == 0) "\u201C" else "\u2018"
                            val close = if (quoteDepth == 0) "\u201D" else "\u2019"
                            spans.add(SpanSegment.TextSpan(text = open))
                            parseInlineContent(node, preserveWhitespace, quoteDepth + 1).forEach { s ->
                                if (s is SpanSegment.TextSpan) spans.add(s.copy(italic = true))
                                else spans.add(s)
                            }
                            spans.add(SpanSegment.TextSpan(text = close))
                        }
                        "abbr" -> {
                            val title = node.attr("title").takeIf { it.isNotBlank() }
                            parseInlineContent(node, preserveWhitespace).forEach { s ->
                                if (s is SpanSegment.TextSpan) spans.add(s.copy(underline = true, tooltip = title))
                                else spans.add(s)
                            }
                        }
                        "a" -> {
                            val href = resolveUrl(node, "href").takeIf { it.isNotBlank() }
                            val inner = parseInlineContent(node, preserveWhitespace)
                            if (inner.isNotEmpty()) {
                                val processed = mutableListOf<SpanSegment>()
                                for (seg in inner) {
                                    when (seg) {
                                        is SpanSegment.TextSpan -> {
                                            val t = seg.text
                                            when {
                                                isOnlyLinkDecoration(t) ->
                                                    processed.add(SpanSegment.LinkDecorationSpan(symbol = t.trim(), link = href))
                                                else -> {
                                                    val split = splitLeadingLinkDecoration(t)
                                                    if (split != null) {
                                                        val (dec, rest) = split
                                                        if (dec.isNotEmpty()) processed.add(SpanSegment.LinkDecorationSpan(symbol = dec, link = href))
                                                        if (rest.isNotEmpty()) processed.add(seg.copy(text = rest, link = href ?: seg.link))
                                                    } else {
                                                        processed.add(seg.copy(link = href ?: seg.link))
                                                    }
                                                }
                                            }
                                        }
                                        else -> processed.add(seg)
                                    }
                                }
                                spans.addAll(processed)
                            }
                        }
                        "img", "amp-img" -> {
                            val src = resolveMediaUrl(node)
                            if (src.isNotBlank()) {
                                if (isEmojiRasterImageElement(node)) {
                                    emojiRasterReplacementText(node, src)?.trim()?.takeIf { it.isNotEmpty() }?.let { rep ->
                                        spans.add(SpanSegment.TextSpan(text = rep))
                                    }
                                } else {
                                    spans.add(SpanSegment.InlineImageSpan(url = src))
                                }
                            }
                        }
                        "u", "ins" -> {
                            val text = normalizeText(node.text())
                            if (text.isNotEmpty()) spans.add(SpanSegment.TextSpan(text = text, underline = true))
                        }
                        "s", "strike", "del" -> {
                            val text = normalizeText(node.text())
                            if (text.isNotEmpty()) spans.add(SpanSegment.TextSpan(text = text, strikethrough = true))
                        }
                        "sub" -> {
                            val text = normalizeText(node.text())
                            if (text.isNotEmpty()) spans.add(SpanSegment.TextSpan(text = text, subscript = true))
                        }
                        "sup" -> {
                            val text = normalizeText(node.text())
                            if (text.isNotEmpty()) spans.add(SpanSegment.TextSpan(text = text, superscript = true))
                        }
                        "code", "kbd", "samp" -> {
                            val text = normalizeText(node.text())
                            if (text.isNotEmpty()) spans.add(SpanSegment.TextSpan(text = text, code = true))
                        }
                        "mark" -> {
                            val text = normalizeText(node.text())
                            if (text.isNotEmpty()) spans.add(SpanSegment.TextSpan(text = text, highlight = true))
                        }
                        "var", "dfn", "cite" -> {
                            val text = normalizeText(node.text())
                            if (text.isNotEmpty()) spans.add(SpanSegment.TextSpan(text = text, italic = true))
                        }
                        "small" -> {
                            val text = normalizeText(node.text())
                            if (text.isNotEmpty()) spans.add(SpanSegment.TextSpan(text = text, small = true))
                        }
                        "ruby" -> {
                            val baseText = node.childNodes()
                                .filterIsInstance<TextNode>()
                                .joinToString("") { normalizeText(it.text()) }
                            val rtText = node.select("rt").firstOrNull()?.text()?.trim() ?: ""
                            val display = if (rtText.isNotEmpty()) "$baseText($rtText)" else baseText
                            if (display.isNotEmpty()) spans.add(SpanSegment.TextSpan(text = display))
                        }
                        "rt", "rp" -> Unit
                        "wbr" -> spans.add(SpanSegment.TextSpan(text = "\u200B"))
                        "bdi", "bdo" -> spans.addAll(parseInlineContent(node, preserveWhitespace))
                        "span", "font" -> {
                            val style = node.attr("style")
                            val fontSizeAttr = node.attr("size").toIntOrNull()?.let { n ->
                                when (n.coerceIn(1, 7)) {
                                    1 -> 0.6f; 2 -> 0.75f; 3 -> 0.85f; 4 -> 1.0f
                                    5 -> 1.2f; 6 -> 1.5f; 7 -> 2.0f
                                    else -> 1.0f
                                }
                            }
                            val childPreserveWs = preserveWhitespace || (style.isNotBlank() && parseInlineStyle(style).whiteSpace in listOf("pre", "pre-wrap", "pre-line"))
                            if (style.isNotBlank() || fontSizeAttr != null) {
                                val parsedSpans = parseInlineContent(node, childPreserveWs)
                                val styleAttrs = if (style.isNotBlank()) parseInlineStyle(style) else null
                                parsedSpans.map { seg ->
                                    if (seg is SpanSegment.TextSpan) {
                                        seg.copy(
                                            bold = seg.bold || (styleAttrs?.bold ?: false),
                                            italic = seg.italic || (styleAttrs?.italic ?: false),
                                            underline = seg.underline || (styleAttrs?.underline ?: false),
                                            strikethrough = seg.strikethrough || (styleAttrs?.strikethrough ?: false),
                                            color = seg.color ?: styleAttrs?.color,
                                            backgroundColor = seg.backgroundColor ?: styleAttrs?.backgroundColor,
                                            fontSize = seg.fontSize ?: styleAttrs?.fontSize ?: fontSizeAttr,
                                            preserveWhitespace = seg.preserveWhitespace || childPreserveWs,
                                            textTransform = seg.textTransform ?: styleAttrs?.textTransform,
                                            letterSpacing = seg.letterSpacing ?: styleAttrs?.letterSpacing
                                        )
                                    } else seg
                                }.let(spans::addAll)
                            } else {
                                spans.addAll(parseInlineContent(node, childPreserveWs))
                            }
                        }
                        else -> spans.addAll(parseInlineContent(node, preserveWhitespace))
                    }
                    }
                }

                else -> Unit
            }
        }
        return if (linkifyBareUrls) linkifyBareUrlSpans(mergeTextSpans(spans)) else mergeTextSpans(spans)
    }
