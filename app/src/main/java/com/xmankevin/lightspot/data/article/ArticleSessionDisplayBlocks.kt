package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.parser.ArticleContentNormalizer
import com.xmankevin.lightspot.data.parser.NormalizeResult
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.util.display.DisplayCopyGateway
import com.xmankevin.lightspot.util.display.resolveArticleBlocksForUi

/**
 * 正文分片、详情快照、网页正文读回与页面磁盘读取共用的可读性判定：先解析媒体地址再判可读，
 * 只剩自引用或无效图片的缓存不算命中；过期版本和元数据也都不作为缓存命中。
 */
internal fun readableCachedBody(
    link: String,
    title: String,
    version: Int,
    json: String,
    fullText: Boolean,
): Pair<List<ArticleBlock>, Boolean>? {
    if (!ArticleBlockCachePolicy.isReadable(version, json)) return null
    val blocks = ArticleContentNormalizer.resolveBlockMediaUrls(ArticleBlockJson.fromJson(json), link)
    return if (ArticleBodyReadabilityPolicy.hasContent(blocks, title)) blocks to fullText else null
}

/** RSS 摘要 HTML 解出的正文，与 [readableCachedBody] 同一顺序：先解析媒体地址再判可读；不可读返回 null。 */
internal fun FeedItem.readableSummaryBody(html: String?): Pair<NormalizeResult, List<ArticleBlock>>? {
    if (html.isNullOrBlank()) return null
    val normalized = ArticleContentNormalizer.normalizeFromHtml(html, link)
    val blocks = ArticleContentNormalizer.resolveBlockMediaUrls(normalized.blocks, link)
    return if (ArticleBodyReadabilityPolicy.hasContent(blocks, title)) normalized to blocks else null
}

internal fun FeedItem.readableCachedBody(
    version: Int,
    json: String,
    fullText: Boolean,
): Pair<List<ArticleBlock>, Boolean>? = readableCachedBody(link, title, version, json, fullText)

/** 译文帧取哪一份：先用本次解析的译文，不可读再退回会话预载的译文；都不可读返回 null，由页面按失败处理。 */
internal fun readableTranslatedBlocks(
    resolved: List<ArticleBlock>?,
    preloaded: List<ArticleBlock>?,
    title: String,
): List<ArticleBlock>? =
    resolved?.takeIf { ArticleBodyReadabilityPolicy.hasContent(it, title) }
        ?: preloaded?.takeIf { ArticleBodyReadabilityPolicy.hasContent(it, title) }

internal suspend fun resolveDisplayBlocksForUi(
    feedRepo: FeedRepository,
    link: String,
    rawBlocks: List<ArticleBlock>?,
): List<ArticleBlock>? = DisplayCopyGateway.resolveArticleBlocksForUi(
    rawBlocks = rawBlocks,
    sidecarEntry = feedRepo.getArticleDisplayCopySidecarEntry(link),
    persistSidecar = { displayJson, rawFingerprint ->
        feedRepo.saveArticleDisplayCopyBlockJson(link, displayJson, rawFingerprint)
    },
)
