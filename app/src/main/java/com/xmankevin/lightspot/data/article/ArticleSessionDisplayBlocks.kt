package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.parser.ArticleContentNormalizer
import com.xmankevin.lightspot.data.parser.ArticleContentQualityGate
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

/**
 * 开篇已有的块如果还不是全文，而订阅源 HTML 更长，就用订阅源这份。
 * 爱范儿这类源的网页预览只有一两段，全文在 `content:encoded` 里；重新加载会读这份，开篇也必须读。
 * 缓存被标成全文但分数不够时，把标记清掉，后面的补全文不能被这个标记跳过。
 */
internal suspend fun preferRicherRssBody(
    cached: Pair<List<ArticleBlock>, Boolean>?,
    rssBlocks: suspend () -> List<ArticleBlock>?,
    title: String,
): Pair<List<ArticleBlock>, Boolean>? {
    val cachedKept = when {
        cached == null || !cached.second -> cached
        ArticleWafUnlockPolicy.isCompleteDisplayedBody(cached.first, title) -> return cached
        else -> cached.first to false
    }
    val rssBlocks = rssBlocks()
    if (rssBlocks.isNullOrEmpty()) return cachedKept
    val rssLength = ArticleContentQualityGate.evaluate(rssBlocks, title).textLength
    val cachedLength = cachedKept?.let { ArticleContentQualityGate.evaluate(it.first, title).textLength } ?: -1
    if (rssLength <= cachedLength) return cachedKept
    return rssBlocks to ArticleWafUnlockPolicy.isCompleteDisplayedBody(rssBlocks, title)
}

internal suspend fun FeedItem.preferRicherRssBody(
    cached: Pair<List<ArticleBlock>, Boolean>?,
    feedRepo: FeedRepository,
): Pair<List<ArticleBlock>, Boolean>? =
    preferRicherRssBody(cached, { readableSummaryBody(feedRepo.descriptionHtmlOf(this))?.second }, title)

/** 标成全文且分数够才算完整正文；只有标记、分数不够的，后面的补全文不能被它跳过。 */
internal fun isCompleteFullBody(blocks: List<ArticleBlock>?, fullText: Boolean, title: String?): Boolean =
    fullText && !blocks.isNullOrEmpty() && ArticleWafUnlockPolicy.isCompleteDisplayedBody(blocks, title)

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
