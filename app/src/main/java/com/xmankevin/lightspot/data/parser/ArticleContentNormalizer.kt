package com.xmankevin.lightspot.data.parser

import com.xmankevin.lightspot.data.media.ArticleLinkedVideoPromotion
import com.xmankevin.lightspot.data.media.ArticleMediaUrlPolicy
import com.xmankevin.lightspot.data.media.ArticleMediaUrlUsability
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.DefinitionItem
import com.xmankevin.lightspot.data.model.ListItem
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.data.model.TableCell
import com.xmankevin.lightspot.data.model.TableRow
import org.jsoup.Jsoup
import java.net.URI

/** 归一化状态 */
enum class NormalizeStatus {
    SUCCESS,
    PARTIAL,
    FAILED
}

/** 归一化失败原因码 */
object NormalizeErrorCode {
    const val UNSUPPORTED_TAG = "UNSUPPORTED_TAG"
    const val INVALID_HTML = "INVALID_HTML"
    const val MEDIA_ERROR = "MEDIA_ERROR"
    const val EMPTY_CONTENT = "EMPTY_CONTENT"
}

data class NormalizeResult(
    val blocks: List<ArticleBlock>,
    val status: NormalizeStatus,
    val errorCode: String? = null
)

/**
 * 资讯正文归一化总入口：将原始 HTML 或旧结构转为 [ArticleBlock] 列表。
 * 承担兼容与降级判定。
 */
object ArticleContentNormalizer {

    /**
     * 从原始 HTML 归一化为块列表。
     * @param html 正文 HTML，可为空
     * @param baseUri 可选的文章 URL，用于解析相对图片/媒体地址（如 36kr 等站点）
     * @return 归一化结果；若 html 为空则返回 EMPTY_CONTENT
     */
    fun normalizeFromHtml(html: String?, baseUri: String? = null): NormalizeResult {
        if (html.isNullOrBlank()) {
            return NormalizeResult(blocks = emptyList(), status = NormalizeStatus.FAILED, errorCode = NormalizeErrorCode.EMPTY_CONTENT)
        }
        return runCatching {
            val parsedBlocks = ArticleContentParser.parse(html, baseUri)
            val blocks = if (parsedBlocks.isNotEmpty()) parsedBlocks else fallbackBlocksFromHtml(html)
            val hasUnsupported = blocks.any { it is ArticleBlock.UnsupportedBlock }
            val status = when {
                parsedBlocks.isNotEmpty() && !hasUnsupported -> NormalizeStatus.SUCCESS
                blocks.isNotEmpty() -> NormalizeStatus.PARTIAL
                else -> NormalizeStatus.FAILED
            }
            val errorCode = when {
                blocks.isEmpty() -> NormalizeErrorCode.INVALID_HTML
                parsedBlocks.isEmpty() -> NormalizeErrorCode.UNSUPPORTED_TAG
                hasUnsupported -> NormalizeErrorCode.UNSUPPORTED_TAG
                else -> null
            }
            NormalizeResult(blocks = blocks, status = status, errorCode = errorCode)
        }.getOrElse {
            val fallback = fallbackBlocksFromHtml(html)
            if (fallback.isNotEmpty()) {
                NormalizeResult(blocks = fallback, status = NormalizeStatus.PARTIAL, errorCode = NormalizeErrorCode.INVALID_HTML)
            } else {
                NormalizeResult(blocks = emptyList(), status = NormalizeStatus.FAILED, errorCode = NormalizeErrorCode.INVALID_HTML)
            }
        }
    }

    private fun fallbackBlocksFromHtml(html: String): List<ArticleBlock> {
        if (html.contains("<table", ignoreCase = true)) {
            val parsed = ArticleContentParser.parse(html)
            if (parsed.any { it is ArticleBlock.TableBlock }) return parsed
            return listOf(
                ArticleBlock.UnsupportedBlock(
                    raw = html.take(500),
                    reason = NormalizeErrorCode.UNSUPPORTED_TAG,
                ),
            )
        }
        val doc = Jsoup.parse(html)
        stripTinyMceEditorArtifacts(doc)
        val body = doc.body()
        val pBlocks = body.select("p").mapNotNull { p ->
            val text = p.text().trim()
            if (text.isNotBlank()) ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan(text = text))) else null
        }
        if (pBlocks.isNotEmpty()) return pBlocks
        val text = body.text().trim()
        if (text.isBlank()) return emptyList()
        return listOf(ArticleBlock.ParagraphBlock(spans = listOf(SpanSegment.TextSpan(text = text))))
    }

    /**
     * 将 blocks 中所有相对路径的图片/媒体 URL 解析为绝对 URL，并经 [ArticleMediaUrlPolicy] 洗净 CDN 降质参数。
     */
    fun resolveBlockMediaUrls(blocks: List<ArticleBlock>, baseUrl: String?): List<ArticleBlock> {
        if (baseUrl.isNullOrBlank()) return blocks
        val base = runCatching { URI(baseUrl) }.getOrNull() ?: return blocks
        return blocks.mapNotNull { resolveBlockMediaUrls(it, base) }
    }

    private fun resolveBlockMediaUrls(block: ArticleBlock, base: URI): ArticleBlock? {
        val host = base.host
        return when (block) {
            is ArticleBlock.ImageBlock -> rewriteMediaUrl(block.url, base, host)?.let { url ->
                block.copy(url = url, captionSpans = block.captionSpans?.let { resolveSpans(it, base, host) })
            }
            is ArticleBlock.VideoBlock -> rewriteMediaUrl(block.url, base, host, videoLink = true)?.let { url ->
                block.copy(url = url, poster = block.poster?.let { rewriteMediaUrl(it, base, host) })
            }
            is ArticleBlock.AudioBlock -> rewriteMediaUrl(block.url, base, host)?.let { block.copy(url = it) }
            is ArticleBlock.AuthorCardBlock -> block.copy(
                avatarUrl = block.avatarUrl?.let { rewriteMediaUrl(it, base, host) },
            )
            is ArticleBlock.HeadingBlock -> block.copy(spans = resolveSpans(block.spans, base, host))
            is ArticleBlock.ParagraphBlock -> block.copy(spans = resolveSpans(block.spans, base, host))
            is ArticleBlock.QuoteBlock -> block.copy(
                spans = resolveSpans(block.spans, base, host),
                children = block.children.mapNotNull { resolveBlockMediaUrls(it, base) },
            )
            is ArticleBlock.ListBlock -> block.copy(items = resolveListItems(block.items, base, host))
            is ArticleBlock.DefinitionListBlock -> block.copy(
                items = block.items.map { item -> resolveDefinitionItem(item, base, host) },
            )
            is ArticleBlock.TableBlock -> block.copy(
                rows = block.rows.map { row -> resolveTableRow(row, base, host) },
                caption = block.caption?.let { resolveSpans(it, base, host) },
            )
            is ArticleBlock.CollapsibleBlock -> block.copy(
                children = block.children.mapNotNull { resolveBlockMediaUrls(it, base) },
            )
            else -> block
        }
    }

    private fun resolveListItems(items: List<ListItem>, base: URI, host: String?): List<ListItem> =
        items.map { item ->
            item.copy(
                spans = resolveSpans(item.spans, base, host),
                children = item.children?.let { resolveListItems(it, base, host) },
            )
        }

    private fun resolveDefinitionItem(item: DefinitionItem, base: URI, host: String?): DefinitionItem =
        item.copy(
            term = resolveSpans(item.term, base, host),
            definitions = item.definitions.map { resolveSpans(it, base, host) },
        )

    private fun resolveTableRow(row: TableRow, base: URI, host: String?): TableRow =
        row.copy(cells = row.cells.map { cell -> resolveTableCell(cell, base, host) })

    private fun resolveTableCell(cell: TableCell, base: URI, host: String?): TableCell =
        cell.copy(spans = resolveSpans(cell.spans, base, host))

    private fun resolveSpans(spans: List<SpanSegment>, base: URI, host: String?): List<SpanSegment> =
        spans.mapNotNull { span ->
            when (span) {
                is SpanSegment.InlineImageSpan -> rewriteMediaUrl(span.url, base, host)?.let { span.copy(url = it) }
                else -> span
            }
        }

    /** 旧正文块和详情快照也走这里；仅剔除无效媒体，不丢弃整篇离线正文。 */
    private fun rewriteMediaUrl(url: String, base: URI, host: String?, videoLink: Boolean = false): String? {
        if (!ArticleMediaUrlUsability.isUsableMediaCandidate(url)) return null
        val absolute = resolveUrl(url.trim(), base)
        // 链接提升成的视频块可以有意指向原播放页，但图片和海报不能请求页面本身。
        if (ArticleMediaUrlUsability.isDocumentReference(absolute, base.toString()) &&
            !(videoLink && ArticleLinkedVideoPromotion.isKnownVideoPage(absolute))
        ) return null
        return ArticleMediaUrlPolicy.rewrite(absolute, host)
    }

    private fun resolveUrl(url: String, base: URI): String {
        if (url.isBlank()) return url
        if (url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)) return url
        return runCatching { base.resolve(url).toString() }.getOrElse { url }
    }
}
