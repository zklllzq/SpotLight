package com.xmankevin.lightspot.data.parser

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.SpanSegment
import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode
import java.net.URLEncoder
import java.util.Locale

internal fun ArticleContentParser.parseElement(
        el: Element,
        out: MutableList<ArticleBlock>,
        isIfanrDomain: Boolean = false,
        tableContextDepth: Int = 0,
    ) {
        if (isProbablyNonContentContainer(el, isIfanrDomain)) return
        val style = el.attr("style")
        if (style.isNotBlank()) {
            val attrs = parseInlineStyle(style)
            if (attrs.display == "none") return
            if (attrs.opacity != null && attrs.opacity < 0.1f) return
        }
        if (el.hasAttr("hidden")) return
        when (el.tagName().lowercase()) {
            "h1", "h2", "h3", "h4", "h5", "h6" -> {
                val level = el.tagName().last().digitToIntOrNull() ?: 1
                val styleAttrsH = parseInlineStyle(el.attr("style"))
                val textAlign = parseTextAlignToInt(styleAttrsH.textAlign ?: el.attr("align"))
                val direction = styleAttrsH.direction ?: el.attr("dir").takeIf { it.isNotBlank() }
                val embedded = el.children().filter { it.isHeadingEmbeddedBlock() }
                if (embedded.isEmpty()) {
                    val preserveWs = styleAttrsH.whiteSpace in listOf("pre", "pre-wrap", "pre-line")
                    val spans = parseInlineContent(el, preserveWhitespace = preserveWs, linkifyBareUrls = true)
                    if (spans.isNotEmpty()) {
                        out.add(ArticleBlock.HeadingBlock(level = level, spans = spans, textAlign = textAlign, direction = direction))
                    }
                } else {
                    val spans = parseInlineContent(
                        el,
                        linkifyBareUrls = true,
                        skipHeadingEmbeddedBlocks = true,
                    )
                    if (spans.isNotEmpty()) {
                        out.add(ArticleBlock.HeadingBlock(level = level, spans = spans, textAlign = textAlign, direction = direction))
                    }
                    for (child in embedded) {
                        parseElement(child, out, isIfanrDomain)
                    }
                }
            }

            "p", "li", "address", "caption", "legend", "label", "figcaption" -> {
                if (!tryPromoteToHeadingBlock(el, out)) {
                    addPhrasingFlowBlocks(el, out)
                }
            }

            "img", "amp-img" -> parseStandaloneVisual(el, container = el.parent())?.let(out::add)

            "picture" -> {
                parsePictureElement(el)?.let(out::add)
            }

            // 只取懒加载图的兜底；纯文字是「请开启 JavaScript」一类横幅，开着脚本的读者看不到。
            "noscript" -> {
                val image = el.select("img, amp-img").firstOrNull()
                if (image != null) {
                    paragraphFromEmojiRasterIfAny(image)?.let(out::add)
                        ?: parseImageElement(image)?.let(out::add)
                }
            }

            "figure" -> {
                val image = el.select("img, amp-img").firstOrNull()
                val captionEl = el.select("figcaption").firstOrNull()
                val caption = captionEl?.text()?.trim()?.takeIf { it.isNotBlank() }
                val captionSpans = captionEl?.let { linkedCaptionSpans(it) }.orEmpty()
                if (image != null) {
                    parseStandaloneVisual(
                        image,
                        container = el,
                        captionOverride = caption,
                        captionSpans = captionSpans,
                    )?.let(out::add)
                        ?: el.select("picture").firstOrNull()?.let { parsePictureElement(it) }?.let(out::add)
                }
                if (image == null || (out.isEmpty() || out.last() !is ArticleBlock.ImageBlock)) {
                    if (image == null) {
                        val caption = el.select("figcaption").firstOrNull()?.text()?.trim().takeIf { !it.isNullOrBlank() }
                        val svgBlock = el.select("svg").firstOrNull()?.let { svgEl ->
                            parseSvgElement(svgEl, captionOverride = caption)
                        }
                        when {
                            svgBlock != null -> out.add(svgBlock)
                            else -> parseVideoElement(el)?.let(out::add)
                                ?: parseIframeAsVideo(el.select("iframe").firstOrNull() ?: el)?.let(out::add)
                                ?: run {
                                    val text = normalizeText(el.text())
                                    if (text.isNotEmpty()) {
                                        out.add(ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan(text))))
                                    }
                                }
                        }
                    }
                }
            }

            "blockquote" -> {
                val textAlign = parseTextAlignToInt(parseInlineStyle(el.attr("style")).textAlign ?: el.attr("align"))
                val quoteBlocks = mutableListOf<ArticleBlock>()
                parseNodes(el.childNodes(), quoteBlocks)
                if (quoteBlocks.isNotEmpty()) {
                    out.add(ArticleBlock.QuoteBlock(spans = emptyList(), textAlign = textAlign, children = quoteBlocks))
                } else {
                    val preserveWs = parseInlineStyle(el.attr("style")).whiteSpace in listOf("pre", "pre-wrap", "pre-line")
                    val spans = parseInlineContent(el, preserveWhitespace = preserveWs, linkifyBareUrls = true)
                    if (spans.isNotEmpty()) out.add(ArticleBlock.QuoteBlock(spans = spans, textAlign = textAlign))
                }
            }

            "ul", "ol", "menu" -> {
                parseListBlock(el)?.let(out::add)
            }

            "dl" -> {
                val items = parseDefinitionList(el)
                if (items.isNotEmpty()) out.add(ArticleBlock.DefinitionListBlock(items = items))
            }

            "pre" -> {
                val code = el.select("code").firstOrNull()?.text() ?: el.text()
                val normalized = code.trimEnd()
                if (normalized.isNotEmpty()) out.add(ArticleBlock.CodeBlock(language = null, code = normalized))
            }

            "code" -> {
                if (el.parent()?.tagName()?.lowercase() != "pre") {
                    val text = normalizeText(el.text())
                    if (text.isNotEmpty()) {
                        out.add(
                            ArticleBlock.ParagraphBlock(
                                spans = listOf(SpanSegment.TextSpan(text = text, code = true))
                            )
                        )
                    }
                }
            }

            "hr" -> out.add(ArticleBlock.DividerBlock)

            "table" -> parseTableElement(el)?.let(out::add)

            "video", "amp-video" -> parseVideoElement(el)?.let(out::add)

            "audio" -> {
                val src = resolveMediaUrl(el)
                    .ifBlank { resolveMediaUrl(el.select("source").firstOrNull()) }
                if (src.isNotBlank()) {
                    val title = el.attr("title").takeIf { it.isNotBlank() }
                    out.add(ArticleBlock.AudioBlock(url = src, title = title))
                }
            }

            "details" -> {
                val summaryEl = el.children().firstOrNull { it.tagName().lowercase(Locale.ROOT) == "summary" }
                val summaryText = normalizeText(summaryEl?.text() ?: "")
                val childBlocks = mutableListOf<ArticleBlock>()
                el.childNodes().forEach { node ->
                    if (node is Element && node.tagName().lowercase() != "summary") {
                        parseElement(node, childBlocks, isIfanrDomain)
                    } else if (node is TextNode) {
                        val text = normalizeText(node.text())
                        if (text.isNotEmpty()) childBlocks.add(
                            ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan(text = text)))
                        )
                    }
                }
                if (summaryText.isNotBlank() || childBlocks.isNotEmpty()) {
                    out.add(
                        ArticleBlock.CollapsibleBlock(
                            summary = summaryText.ifBlank { "详情" },
                            children = childBlocks
                        )
                    )
                }
            }

            "summary" -> Unit

            "iframe", "amp-iframe", "embed", "object" -> {
                val iframeBlocks = resolveIframeBlocks(el)
                if (iframeBlocks.isNotEmpty()) {
                    out.addAll(iframeBlocks)
                } else {
                        val src = resolveUrl(el, "src").ifBlank { resolveUrl(el, "data") }
                        if (src.isNotBlank()) {
                            out.add(
                                ArticleBlock.ParagraphBlock(
                                    spans = listOf(SpanSegment.TextSpan(text = src, link = src))
                                )
                            )
                        } else {
                            parseNodes(el.childNodes(), out, isIfanrDomain)
                        }
                }
            }

            "br" -> Unit

            "script", "style", "template", "path", "noscript-script", "map", "area" -> Unit

            "math" -> {
                val simplifiedText = simplifyMathEl(el)
                out.add(ArticleBlock.MathBlock(latex = simplifiedText, display = el.hasAttr("display")))
            }
            "svg" -> parseSvgElement(el)?.let(out::add)

            "center" -> {
                if (!hasStructuralBlockDescendant(el)) {
                    addPhrasingFlowBlocks(el, out, forcedTextAlign = 2)
                } else {
                    val temp = mutableListOf<ArticleBlock>()
                    parseNodes(el.childNodes(), temp)
                    temp.forEach { block ->
                        when (block) {
                            is ArticleBlock.ParagraphBlock -> out.add(block.copy(textAlign = 2))
                            is ArticleBlock.HeadingBlock -> out.add(block.copy(textAlign = 2))
                            is ArticleBlock.QuoteBlock -> out.add(block.copy(textAlign = 2))
                            else -> out.add(block)
                        }
                    }
                }
            }
            "div", "span", "font", "small", "mark", "time", "td", "th", "data" -> {
                if (tableContextDepth > 0) return
                if (!hasStructuralBlockDescendant(el)) {
                    if (!tryPromoteToHeadingBlock(el, out)) {
                        addPhrasingFlowBlocks(el, out)
                    }
                } else {
                    parseNodes(el.childNodes(), out, isIfanrDomain)
                }
            }
            "section", "article", "main", "header", "footer", "aside", "body", "content", "nav", "form", "fieldset", "tbody", "thead", "tfoot", "tr", "colgroup", "col", "hgroup", "search", "dialog" -> {
                val nextDepth = if (el.tagName().lowercase(Locale.ROOT) in TABLE_SECTION_TAGS) tableContextDepth + 1 else tableContextDepth
                parseNodes(el.childNodes(), out, isIfanrDomain, nextDepth)
            }

            "button", "select", "option", "textarea", "input", "canvas", "meter", "progress", "output" -> {
                val text = normalizeText(el.text())
                if (text.isNotEmpty()) out.add(ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan(text = text))))
            }

            "a" -> {
                val text = normalizeText(el.text())
                val href = resolveUrl(el, "href")
                if (isWeixinMiniProgramUrl(href)) {
                    out.add(ArticleBlock.MiniProgramBlock(url = href, title = text.takeIf { it.isNotBlank() }))
                } else if (text.isNotEmpty()) {
                    out.add(
                        ArticleBlock.ParagraphBlock(
                            spans = listOf(SpanSegment.TextSpan(text = text, link = href.takeIf { it.isNotBlank() }))
                        )
                    )
                }
            }

            "wx-open-launch-weapp" -> {
                val url = resolveUrl(el, "data-url").takeIf { it.isNotBlank() }
                    ?: el.select("a[href]").firstOrNull()?.let { resolveUrl(it, "href") }?.takeIf { isWeixinMiniProgramUrl(it) }
                    ?: run {
                        val username = el.attr("username").trim().takeIf { it.isNotBlank() }
                        val path = el.attr("path").trim().takeIf { it.isNotBlank() }
                        when {
                            username != null && path != null -> "weixin://dl/business/?username=$username&path=${URLEncoder.encode(path, "UTF-8")}"
                            username != null -> "weixin://dl/business/?username=$username"
                            else -> null
                        }
                    }
                if (url != null) {
                    val title = normalizeText(el.text()).takeIf { it.isNotBlank() } ?: "打开小程序"
                    out.add(ArticleBlock.MiniProgramBlock(url = url, title = title))
                } else {
                    parseNodes(el.childNodes(), out, isIfanrDomain)
                }
            }

            else -> {
                parseNodes(el.childNodes(), out, isIfanrDomain, tableContextDepth)
            }
        }
    }

    /**
     * 许多 CMS 将 `alt`/`title` 填成「图片」「image」等占位，原样当作 [ArticleBlock.ImageBlock.caption]
     * 会在图下多一行灰字，无信息增量。此处仅过滤已知占位，不误伤含这些词的长说明（整段等于占位串才剔除）。
     */
