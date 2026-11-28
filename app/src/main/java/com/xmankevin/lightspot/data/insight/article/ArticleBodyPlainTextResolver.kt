package com.xmankevin.lightspot.data.insight.article
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.parser.ArticleContentNormalizer
import com.xmankevin.lightspot.data.source.FeedRepository

/** 文章正文解析来源（播客 / AI 速览共用）。 */
enum class ArticleBodySourceKind {
    BLOCK_FULL,
    HTML,
    RSS,
}

data class ArticleBodyResolveResult(
    val bodyPlainText: String,
    val sourceKind: ArticleBodySourceKind,
)

/**
 * 按 Insight 优先级解析文章正文纯文本；[unlimited] 为 true 时不截断（播客 gather 用）。
 */
suspend fun resolveArticleBodyPlainText(
    item: FeedItem,
    feedRepository: FeedRepository,
    unlimited: Boolean = true,
): ArticleBodyResolveResult {
    val maxChars = if (unlimited) Int.MAX_VALUE else 12_000
    val blockEntry = feedRepository.getArticleBlockCache(item.link)
    val blocks = blockEntry?.blockJson?.let { ArticleBlockJson.fromJson(it) }.orEmpty()
    val blockCharCount = articleBlocksPlainTextCharCount(blocks)
    if (blockCharCount >= MIN_PLAIN_TEXT_CHARS_FOR_FULL_BODY_INSIGHT) {
        val plain = articleBlocksPlainTextForLlm(blocks, maxChars = maxChars)
        return ArticleBodyResolveResult(plain.trim(), ArticleBodySourceKind.BLOCK_FULL)
    }
    val html = blockEntry?.rawContentBackup?.takeIf { it.isNotBlank() }
        ?: feedRepository.descriptionHtmlOf(item)
    if (html != null) {
        val normalized = ArticleContentNormalizer.normalizeFromHtml(html, item.link)
        val htmlBlocks = ArticleContentNormalizer.resolveBlockMediaUrls(normalized.blocks, item.link)
        if (htmlBlocks.isNotEmpty()) {
            val plain = articleBlocksPlainTextForLlm(htmlBlocks, maxChars = maxChars)
            if (plain.length >= MIN_PLAIN_TEXT_CHARS_FOR_FULL_BODY_INSIGHT / 2) {
                return ArticleBodyResolveResult(plain.trim(), ArticleBodySourceKind.HTML)
            }
        }
    }
    val rss = listOf(item.title, item.description).joinToString("\n").trim()
    return ArticleBodyResolveResult(rss, ArticleBodySourceKind.RSS)
}
