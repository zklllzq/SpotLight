package com.xmankevin.lightspot.data.llm.translate

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ListItem
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.data.model.TableRow
import org.jsoup.Jsoup
import com.xmankevin.lightspot.data.model.FeedItem

/**
 * 将当前内页已解析的 [ArticleBlock] 转为供翻译模型使用的简化 HTML（段落、标题、列表、链接、加粗等）。
 * 与 RSS `descriptionHtml` 相比，全文抓取后的 blocks 才覆盖完整报道。
 */
object ArticleBlocksTranslationSource {

    private fun escapeText(s: String): String =
        s.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")

    private fun escapeAttr(s: String): String =
        escapeText(s).replace("\"", "&quot;")

    private fun renderSpans(spans: List<SpanSegment>): String = spans.joinToString("") { seg ->
        when (seg) {
            is SpanSegment.TextSpan -> {
                var html = escapeText(seg.text)
                if (seg.code) html = "<code>$html</code>"
                if (seg.strikethrough) html = "<s>$html</s>"
                if (seg.underline) html = "<u>$html</u>"
                if (seg.bold) html = "<strong>$html</strong>"
                if (seg.italic) html = "<em>$html</em>"
                val href = seg.link?.takeIf { it.isNotBlank() }
                if (href != null) {
                    html = """<a href="${escapeAttr(href)}">$html</a>"""
                }
                html
            }
            is SpanSegment.LinkDecorationSpan -> {
                val inner = escapeText(seg.symbol)
                val href = seg.link?.takeIf { it.isNotBlank() }
                if (href != null) """<a href="${escapeAttr(href)}">$inner</a>""" else inner
            }
            is SpanSegment.InlineImageSpan -> ""
        }
    }

    private fun renderListItems(items: List<ListItem>, ordered: Boolean): String {
        val tag = if (ordered) "ol" else "ul"
        val body = items.joinToString("") { item ->
            val liInner = renderSpans(item.spans) + (item.children?.let { renderListItems(it, ordered) } ?: "")
            "<li>$liInner</li>"
        }
        return "<$tag>$body</$tag>"
    }

    private fun renderTableRow(row: TableRow): String {
        val cellTag = if (row.isHeader) "th" else "td"
        val cells = row.cells.joinToString("") { c ->
            val inner = renderSpans(c.spans)
            "<$cellTag>$inner</$cellTag>"
        }
        return "<tr>$cells</tr>"
    }

    private fun renderBlocks(blocks: List<ArticleBlock>): String = blocks.joinToString("") { block ->
        when (block) {
            is ArticleBlock.HeadingBlock -> {
                val h = block.level.coerceIn(1, 6)
                "<h$h>${renderSpans(block.spans)}</h$h>"
            }
            is ArticleBlock.ParagraphBlock ->
                "<p>${renderSpans(block.spans)}</p>"
            is ArticleBlock.QuoteBlock -> {
                val inner = if (block.children.isNotEmpty()) {
                    renderBlocks(block.children)
                } else {
                    "<p>${renderSpans(block.spans)}</p>"
                }
                "<blockquote>$inner</blockquote>"
            }
            is ArticleBlock.ListBlock ->
                renderListItems(block.items, block.ordered)
            is ArticleBlock.CodeBlock ->
                "<pre><code>${escapeText(block.code)}</code></pre>"
            is ArticleBlock.MathBlock ->
                "<p><code>${escapeText(block.latex)}</code></p>"
            is ArticleBlock.SvgBlock -> ""
            is ArticleBlock.DividerBlock -> "<hr/>"
            is ArticleBlock.DefinitionListBlock -> {
                block.items.joinToString("") { item ->
                    val term = renderSpans(item.term)
                    val defs = item.definitions.joinToString("") { d ->
                        "<dd>${renderSpans(d)}</dd>"
                    }
                    "<dl><dt>$term</dt>$defs</dl>"
                }
            }
            is ArticleBlock.TableBlock -> {
                val cap = block.caption?.let { "<caption>${renderSpans(it)}</caption>" } ?: ""
                val rows = block.rows.joinToString("") { renderTableRow(it) }
                "<table>$cap$rows</table>"
            }
            is ArticleBlock.ImageBlock -> {
                val linked = block.captionSpans?.takeIf { it.isNotEmpty() }
                val cap = when {
                    linked != null -> "<p><em>${renderSpans(linked)}</em></p>"
                    else -> block.caption?.takeIf { it.isNotBlank() }?.let { "<p><em>${escapeText(it)}</em></p>" } ?: ""
                }
                cap
            }
            is ArticleBlock.VideoBlock ->
                """<p><a href="${escapeAttr(block.url)}">视频</a></p>"""
            is ArticleBlock.AudioBlock -> {
                val t = block.title?.takeIf { it.isNotBlank() } ?: "音频"
                """<p><a href="${escapeAttr(block.url)}">${escapeText(t)}</a></p>"""
            }
            is ArticleBlock.CollapsibleBlock -> {
                val sum = escapeText(block.summary)
                "<p><strong>$sum</strong></p>${renderBlocks(block.children)}"
            }
            is ArticleBlock.MiniProgramBlock -> {
                val t = block.title?.takeIf { it.isNotBlank() } ?: "小程序"
                """<p><a href="${escapeAttr(block.url)}">${escapeText(t)}</a></p>"""
            }
            is ArticleBlock.EmbedWebBlock -> {
                val t = block.title?.takeIf { it.isNotBlank() } ?: "嵌入内容"
                """<p><a href="${escapeAttr(block.url)}">${escapeText(t)}</a></p>"""
            }
            is ArticleBlock.EventCardBlock -> {
                val t = block.iframeTitle?.takeIf { it.isNotBlank() } ?: "日程"
                val href = "https://img.ithome.com/app/calendar/event_detail.html?id=${block.eventId}"
                """<p><a href="${escapeAttr(href)}">${escapeText(t)}</a></p>"""
            }
            is ArticleBlock.AuthorCardBlock -> {
                val bio = block.bio?.takeIf { it.isNotBlank() }?.let { "<p>${escapeText(it)}</p>" } ?: ""
                "<p><strong>${escapeText(block.name)}</strong></p>$bio"
            }
            is ArticleBlock.UnsupportedBlock -> ""
        }
    }

    fun toHtml(blocks: List<ArticleBlock>): String = renderBlocks(blocks).trim()

    fun toPlainText(blocks: List<ArticleBlock>): String {
        val html = toHtml(blocks)
        if (html.isBlank()) return ""
        return Jsoup.parseBodyFragment(html).body().text().replace('\u00A0', ' ').trim()
    }

    /**
     * 当内页 blocks 的纯文本明显长于订阅摘要时，应用全文翻译（避免只译了 description）。
     */
    fun shouldPreferBlocksForTranslation(article: FeedItem, blocks: List<ArticleBlock>?, blocksCharCount: Int): Boolean {
        if (blocks.isNullOrEmpty()) return false
        val descPlain = article.description.ifBlank {
            article.descriptionHtml?.let { Jsoup.parse(it).text() } ?: ""
        }.trim()
        val descLen = descPlain.length
        return blocksCharCount > descLen + 80 ||
            (descLen < 200 && blocksCharCount > descLen)
    }
}
