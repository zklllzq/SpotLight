package com.xmankevin.lightspot.data.insight.article
import com.xmankevin.lightspot.data.article.ArticleBlockCachePolicy
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.parser.ArticleContentNormalizer
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.data.llm.translate.ArticleBlocksTranslationSource

import com.xmankevin.lightspot.data.insight.store.ArticleInsightLlmPolicy
import com.xmankevin.lightspot.data.insight.store.InsightInputKind
/**
 * 与资讯正文页展示同源的正文纯文本，仅供 AI 速览字数阈值判断。
 * 逻辑对齐 [com.xmankevin.lightspot.ui.screens.ArticleScreen] 磁盘 blocks → descriptionHtml 回退链，
 * 计长使用 [ArticleBlocksTranslationSource.toPlainText]（与正文页/翻译提取一致）。
 */
suspend fun resolveArticlePagePlainBodyForInsightThreshold(
    item: FeedItem,
    feedRepository: FeedRepository,
): String {
    val blockEntry = feedRepository.getArticleBlockCache(item.link)
    val cachedBlocks = if (blockEntry != null && ArticleBlockCachePolicy.isReadable(blockEntry.blockVersion, blockEntry.blockJson)) {
        ArticleBlockJson.fromJson(blockEntry.blockJson)
    } else {
        null
    }
    if (!cachedBlocks.isNullOrEmpty()) {
        val resolved = ArticleContentNormalizer.resolveBlockMediaUrls(cachedBlocks, item.link)
        val plain = ArticleBlocksTranslationSource.toPlainText(resolved)
        if (plain.isNotBlank()) return plain
    }
    val html = feedRepository.descriptionHtmlOf(item)
        ?: blockEntry?.rawContentBackup?.takeIf { it.isNotBlank() }
    if (html != null) {
        val normalized = ArticleContentNormalizer.normalizeFromHtml(html, item.link)
        val resolved = ArticleContentNormalizer.resolveBlockMediaUrls(normalized.blocks, item.link)
        if (resolved.isNotEmpty()) {
            return ArticleBlocksTranslationSource.toPlainText(resolved)
        }
    }
    val desc = item.description.trim()
    return when {
        desc.isBlank() -> ""
        desc.contains('<') && desc.contains('>') -> rssPlainTextForInsightThreshold(desc)
        else -> desc
    }
}

/** 正文页纯文本是否达到 AI 速览字数阈值（中文 5000 / 英文 10000）；裸 URL 不计入字数。 */
fun shouldRunInsightLlmForArticlePagePlainBody(plainBody: String): Boolean {
    val stripped = stripBareUrlsForInsightThreshold(plainBody.trim())
    if (stripped.isEmpty()) return false
    val threshold = ArticleInsightLlmPolicy.inputCharThresholdForInsight(
        stripped,
        InsightInputKind.FULL_BODY,
    )
    return stripped.length >= threshold
}
