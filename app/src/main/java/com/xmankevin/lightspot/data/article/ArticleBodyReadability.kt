package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ListItem
import com.xmankevin.lightspot.data.model.SpanSegment

/** 只识别纯占位，不用全文质量分截掉短讯、图片或可读的 RSS 摘要。 */
internal object ArticleBodyReadabilityPolicy {
    private val url = Regex("""(?:https?://|www\.)[^\s<>，。；]+""", RegexOption.IGNORE_CASE)
    private val bareHost = Regex("""\b(?:[a-z0-9-]+\.)+[a-z]{2,}\b[^\s<>，。；]*""", RegexOption.IGNORE_CASE)
    private val linkLabel = Regex(
        """\b(?:article|comments?|source|original)[\s\p{P}\p{Z}\p{Cf}]*(?:url|link)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val counter = Regex("""\b(?:points?|comments?|score)\b""", RegexOption.IGNORE_CASE)
    private val labelPart = Regex("""(?:article|source|original|url|link)""", RegexOption.IGNORE_CASE)
    private val layout = Regex("""[\p{Z}\p{Cf}\s\uFE0F]+""")
    private val ornament = Regex("""[\p{P}\p{S}\s]+""")
    private val fieldLine = Regex(
        """^[\p{P}\p{S}\s]*(?:article|comments?|source|original)[\s\p{P}]*(?:url|link)\s*[:：]""",
        RegexOption.IGNORE_CASE,
    )

    /** 纯文本预览已经丢掉 href，字段后的「查看原文」等锚文本不能独自成为正文。 */
    fun isFeedLinkField(line: String): Boolean = fieldLine.containsMatchIn(layout.replace(line, " "))

    fun hasContent(blocks: List<ArticleBlock>?, title: String): Boolean {
        if (blocks.isNullOrEmpty()) return false
        val probe = Probe(title.trim())
        return blocks.any(probe::visit) || probe.hasStandaloneText
    }

    /** 同一字段可以跨 span、段落、表格单元甚至列表层级；容器本身不算正文。命中首段真内容即停。 */
    private class Probe(val title: String) {
        private var awaitingLink = false
        private var sawField = false
        private var sawUrl = false
        private var sawNumberOrLabel = false
        val hasStandaloneText get() = sawNumberOrLabel && !sawField && !sawUrl

        fun visit(block: ArticleBlock): Boolean = when (block) {
            is ArticleBlock.ParagraphBlock -> spans(block.spans)
            is ArticleBlock.HeadingBlock -> spans(block.spans, heading = true)
            is ArticleBlock.QuoteBlock -> if (block.children.isEmpty()) spans(block.spans) else block.children.any(::visit)
            is ArticleBlock.ListBlock -> block.items.any(::visitItem)
            is ArticleBlock.DefinitionListBlock -> block.items.any { item ->
                spans(item.term) || item.definitions.any { spans(it) }
            }
            is ArticleBlock.TableBlock -> spans(block.caption.orEmpty()) ||
                block.rows.any { row -> row.cells.any { spans(it.spans) } }
            is ArticleBlock.CollapsibleBlock -> text(block.summary) || block.children.any(::visit)
            is ArticleBlock.CodeBlock -> text(block.code)
            is ArticleBlock.MathBlock -> block.latex.isNotBlank()
            is ArticleBlock.ImageBlock -> block.url.isNotBlank()
            is ArticleBlock.SvgBlock -> block.svgContent.isNotBlank() || !block.svgSidecarKey.isNullOrBlank()
            is ArticleBlock.VideoBlock -> block.url.isNotBlank()
            is ArticleBlock.AudioBlock -> block.url.isNotBlank()
            is ArticleBlock.EmbedWebBlock -> block.url.isNotBlank()
            is ArticleBlock.MiniProgramBlock -> block.url.isNotBlank()
            is ArticleBlock.EventCardBlock -> block.eventId > 0
            is ArticleBlock.AuthorCardBlock, is ArticleBlock.UnsupportedBlock, ArticleBlock.DividerBlock -> false
        }

        private fun visitItem(item: ListItem): Boolean = spans(item.spans) || item.children.orEmpty().any(::visitItem)

        private fun spans(spans: List<SpanSegment>, heading: Boolean = false): Boolean {
            val value = StringBuilder()
            var linkedValue = false
            for (span in spans) when (span) {
                is SpanSegment.InlineImageSpan -> if (span.url.isNotBlank()) return true
                is SpanSegment.LinkDecorationSpan -> Unit
                is SpanSegment.TextSpan -> {
                    // 「Article URL: <a>站点名称</a>」的锚文本是字段值；独立的带链接短讯仍然是正文。
                    if (!span.link.isNullOrBlank() &&
                        (awaitingLink || linkedValue || linkLabel.containsMatchIn(value) || bareHost.matches(span.text.trim()))
                    ) {
                        value.append(' ')
                        sawUrl = true
                        linkedValue = true
                    } else {
                        value.append(span.text)
                    }
                }
            }
            val readable = text(value.toString(), heading)
            if (linkedValue) awaitingLink = false
            return readable
        }

        private fun text(raw: String, heading: Boolean = false): Boolean {
            val text = layout.replace(raw, " ").trim()
            if (text.isEmpty() || text == title) return false
            if (heading && ArticleLeadingTitlePolicy.sameTitle(title, text)) return false
            if (text.length < 400 && JavaScriptShellBodyPolicy.isPlaceholderText(text)) return false
            if (ArticleWafUnlockPolicy.isOriginErrorDocument(text)) return false
            val withoutUrls = url.replace(text, " ")
            val labelsRemoved = linkLabel.replace(withoutUrls, " ")
            val linkField = labelsRemoved != withoutUrls
            val withoutHosts = if (linkField || awaitingLink) bareHost.replace(labelsRemoved, " ") else labelsRemoved
            val remainder = counter.replace(withoutHosts, " ")
            val hasUrl = withoutUrls != text || withoutHosts != labelsRemoved
            if (hasUrl) sawUrl = true
            if (linkField || remainder != withoutHosts) sawField = true
            awaitingLink = linkField && !hasUrl
            val content = ornament.replace(remainder, "")
            if (content.isEmpty()) return false
            if (content.all { it.isDigit() } || labelPart.matches(content)) {
                sawNumberOrLabel = true
                if (content.equals("url", ignoreCase = true) || content.equals("link", ignoreCase = true)) awaitingLink = true
                return false
            }
            return true
        }
    }
}
