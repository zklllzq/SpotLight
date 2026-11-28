package com.xmankevin.lightspot.util.display
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.model.ListItem
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.util.display.DisplayCopyGateway

/**
 * 文章块展示层格式化：仅改 TextSpan 展示文本，结构/链接/code 不变。
 */
object DisplayArticleBlocksFormatter {

    fun formatBlocksForDisplay(blocks: List<ArticleBlock>): List<ArticleBlock> =
        blocks.map { formatBlock(it) }

    fun formatBlocksJsonForDisplay(blockJson: String): String? {
        if (blockJson.isBlank()) return null
        val blocks = ArticleBlockJson.fromJson(blockJson)
        if (blocks.isEmpty()) return blockJson
        return ArticleBlockJson.toJson(formatBlocksForDisplay(blocks))
    }

    private fun formatBlock(block: ArticleBlock): ArticleBlock = when (block) {
        is ArticleBlock.HeadingBlock -> block.copy(spans = formatSpans(block.spans, DisplayTextKind.Title))
        is ArticleBlock.ParagraphBlock -> block.copy(spans = formatSpans(block.spans, DisplayTextKind.Paragraph))
        is ArticleBlock.QuoteBlock -> block.copy(
            spans = formatSpans(block.spans, DisplayTextKind.Body),
            children = formatBlocksForDisplay(block.children),
        )
        is ArticleBlock.ListBlock -> block.copy(items = formatListItems(block.items))
        is ArticleBlock.DefinitionListBlock -> block.copy(
            items = block.items.map { def ->
                def.copy(
                    term = formatSpans(def.term, DisplayTextKind.Description),
                    definitions = def.definitions.map { formatSpans(it, DisplayTextKind.Body) },
                )
            },
        )
        is ArticleBlock.CodeBlock -> block
        is ArticleBlock.MathBlock -> block
        is ArticleBlock.SvgBlock -> block
        is ArticleBlock.DividerBlock -> block
        is ArticleBlock.ImageBlock -> block.copy(
            caption = block.caption?.let {
                DisplayCopyGateway.formatForDisplayUncached(it, DisplayTextKind.Description)
            },
            captionSpans = block.captionSpans?.let { formatSpans(it, DisplayTextKind.Description) },
        )
        is ArticleBlock.VideoBlock -> block
        is ArticleBlock.AudioBlock -> block.copy(
            title = block.title?.let { DisplayCopyGateway.formatForDisplayUncached(it, DisplayTextKind.Title) },
        )
        is ArticleBlock.TableBlock -> block.copy(
            caption = block.caption?.let { formatSpans(it, DisplayTextKind.Description) },
            rows = block.rows.map { row ->
                row.copy(cells = row.cells.map { cell ->
                    cell.copy(spans = formatSpans(cell.spans, DisplayTextKind.Body))
                })
            },
        )
        is ArticleBlock.CollapsibleBlock -> block.copy(
            summary = DisplayCopyGateway.formatForDisplayUncached(block.summary, DisplayTextKind.Description),
            children = formatBlocksForDisplay(block.children),
        )
        is ArticleBlock.MiniProgramBlock -> block.copy(
            title = block.title?.let { DisplayCopyGateway.formatForDisplayUncached(it, DisplayTextKind.Title) },
        )
        is ArticleBlock.EmbedWebBlock -> block.copy(
            title = block.title?.let { DisplayCopyGateway.formatForDisplayUncached(it, DisplayTextKind.Title) },
        )
        is ArticleBlock.EventCardBlock -> block.copy(
            iframeTitle = block.iframeTitle?.let {
                DisplayCopyGateway.formatForDisplayUncached(it, DisplayTextKind.Title)
            },
        )
        is ArticleBlock.AuthorCardBlock -> block.copy(
            name = DisplayCopyGateway.formatForDisplayUncached(block.name, DisplayTextKind.Title),
            bio = block.bio?.let { DisplayCopyGateway.formatForDisplayUncached(it, DisplayTextKind.Description) },
        )
        is ArticleBlock.UnsupportedBlock -> block
    }

    private fun formatListItems(items: List<ListItem>): List<ListItem> =
        items.map { item ->
            item.copy(
                spans = formatSpans(item.spans, DisplayTextKind.Body),
                children = item.children?.let { formatListItems(it) },
            )
        }

    private fun formatSpans(spans: List<SpanSegment>, kind: DisplayTextKind): List<SpanSegment> =
        DisplayCopyGateway.formatSpansForDisplay(spans, kind)
}
