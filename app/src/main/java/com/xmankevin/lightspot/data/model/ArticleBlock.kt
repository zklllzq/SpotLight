package com.xmankevin.lightspot.data.model

import kotlinx.serialization.Serializable

/**
 * 段落内行内片段（用于 ParagraphBlock）。
 */
@Serializable(with = SpanSegmentJsonEngine::class)
sealed class SpanSegment {
    data class TextSpan(
        val text: String,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val strikethrough: Boolean = false,
        val code: Boolean = false,
        val superscript: Boolean = false,
        val subscript: Boolean = false,
        val highlight: Boolean = false,
        val small: Boolean = false,
        val color: Long? = null,
        val backgroundColor: Long? = null,
        val link: String? = null,
        val fontSize: Float? = null,
        val preserveWhitespace: Boolean = false,
        val textTransform: String? = null,
        val letterSpacing: Float? = null,
        val tooltip: String? = null
    ) : SpanSegment()
    /** 链接内的装饰性符号/提示（如 🔗、▲、↗），与正文链接文字区分，便于渲染层按语义处理。 */
    data class LinkDecorationSpan(val symbol: String, val link: String? = null) : SpanSegment()
    data class InlineImageSpan(val url: String) : SpanSegment()
}

/** 列表项：可为叶子（仅 spans）或含子列表（children）。 */
data class ListItem(
    val spans: List<SpanSegment>,
    val children: List<ListItem>? = null
)

/** 定义列表项：术语 + 若干定义。 */
data class DefinitionItem(
    val term: List<SpanSegment>,
    val definitions: List<List<SpanSegment>>
)

/** 表格行，含单元格及是否表头。 */
data class TableRow(
    val cells: List<TableCell>,
    val isHeader: Boolean = false
)

/** 表格单元格，支持行内样式与跨列/跨行。 */
data class TableCell(
    val spans: List<SpanSegment>,
    val colSpan: Int = 1,
    val rowSpan: Int = 1,
    val textAlign: Int? = null
)

/**
 * 资讯正文块协议 V1，用于原生渲染。JSON 编解码见 [ArticleBlockJsonEngine]。
 */
@Serializable(with = ArticleBlockJsonEngine::class)
sealed class ArticleBlock {
    data class HeadingBlock(val level: Int, val spans: List<SpanSegment>, val textAlign: Int? = null, val direction: String? = null) : ArticleBlock() {
        val text: String get() = spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text }
    }
    data class ParagraphBlock(val spans: List<SpanSegment>, val textAlign: Int? = null, val textIndent: Float? = null, val direction: String? = null, val writingMode: String? = null) : ArticleBlock()
    data class ImageBlock(
        val url: String,
        val caption: String? = null,
        val width: Int? = null,
        val height: Int? = null,
        /** 说明里的超链接。空列表表示已解析且没有链接；null 表示旧缓存尚未解析。 */
        val captionSpans: List<SpanSegment>? = null,
    ) : ArticleBlock()
    data class QuoteBlock(
        val spans: List<SpanSegment>,
        val textAlign: Int? = null,
        /** 递归解析的块级子节点（如 blockquote 内的 p、img、table）；非空时优先渲染 children，保留 spans 向后兼容。 */
        val children: List<ArticleBlock> = emptyList()
    ) : ArticleBlock() {
        val content: String get() = spans.filterIsInstance<SpanSegment.TextSpan>().joinToString("") { it.text }
    }
    data class ListBlock(
        val ordered: Boolean,
        val items: List<ListItem>,
        val startIndex: Int = 1,
        val listStyleType: String? = null,
        val reversed: Boolean = false
    ) : ArticleBlock()
    data class CodeBlock(val language: String? = null, val code: String) : ArticleBlock()
    data class MathBlock(val latex: String, val display: Boolean = true) : ArticleBlock()
    data class SvgBlock(
        val svgContent: String,
        val width: Int? = null,
        val height: Int? = null,
        val svgSidecarKey: String? = null,
    ) : ArticleBlock()
    data object DividerBlock : ArticleBlock()
    data class DefinitionListBlock(val items: List<DefinitionItem>) : ArticleBlock()
    data class TableBlock(val rows: List<TableRow>, val caption: List<SpanSegment>? = null) : ArticleBlock()
    data class VideoBlock(
        val url: String,
        val poster: String? = null,
        val provider: String? = null
    ) : ArticleBlock()
    data class AudioBlock(val url: String, val title: String? = null) : ArticleBlock()
    data class CollapsibleBlock(val summary: String, val children: List<ArticleBlock>) : ArticleBlock()
    /** 微信小程序链接块，点击使用 Intent.ACTION_VIEW 跳转微信。 */
    data class MiniProgramBlock(val url: String, val title: String? = null) : ArticleBlock()
    /** 交互式嵌入块（如 ithome 事件卡片），用 WebView 原生渲染，替代裸 URL 显示。 */
    data class EmbedWebBlock(
        val url: String,
        val title: String? = null,
        val estimatedHeight: Int? = null
    ) : ArticleBlock()
    /** IT 之家日程卡片：仅存 eventId，运行时拉取 napi.ithome.com 详情。 */
    data class EventCardBlock(
        val eventId: Int,
        val iframeTitle: String? = null,
    ) : ArticleBlock()
    /** 作者卡片块：头像、名称、简介，在正文末尾用统一卡片样式展示（参考资讯卡片）。 */
    data class AuthorCardBlock(
        val avatarUrl: String? = null,
        val name: String,
        val bio: String? = null
    ) : ArticleBlock()
    data class UnsupportedBlock(val raw: String, val reason: String) : ArticleBlock()
}
