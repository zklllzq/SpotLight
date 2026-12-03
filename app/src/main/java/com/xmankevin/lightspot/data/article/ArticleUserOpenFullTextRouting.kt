package com.xmankevin.lightspot.data.article

import android.util.Log
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.parser.ArticleContentNormalizer
import com.xmankevin.lightspot.data.parser.ArticleContentQualityGate
import com.xmankevin.lightspot.data.source.FeedRepository

/**
 * 用户打开这一篇拿到全文结果后的去向，打开文章与补全文两条路径共用：
 * 文件进文件正文面；被 WAF 拦或客户端渲染空壳，且用户已见正文不完整时，才进浏览器通道。
 * 自动缓存、播客等后台路径不得调用（守卫冻结调用方）。
 *
 * [visibleBlocks] 只在需要判定是否升浏览器通道时才取。
 */
internal suspend fun routeUserOpenFullTextAttempt(
    link: String,
    title: String,
    attempt: ArticleContentEngine.FullTextFetchAttempt,
    visibleBlocks: suspend () -> List<ArticleBlock>,
    openFileBody: (ArticleFileKind) -> Unit,
) {
    attempt.fileKind?.let { kind ->
        openFileBody(kind)
        return
    }
    if (attempt.openOriginalPage) {
        ArticleWafUnlockCoordinator.enqueueClientRender(link, title)
        return
    }
    if (!attempt.blockedByWaf && !attempt.needsBrowserRender) return
    val blocks = visibleBlocks()
    val escalate = ArticleWafUnlockPolicy.shouldEscalateToBrowserChannel(blocks, title)
    Log.i(
        "ArticleWafUnlock",
        "browserEscalate link=${link.takeLast(48)} escalate=$escalate " +
            "score=${ArticleContentQualityGate.evaluate(blocks, title).score} blocks=${blocks.size} " +
            "needsBrowser=${attempt.needsBrowserRender} waf=${attempt.blockedByWaf}",
    )
    if (attempt.blockedByWaf && escalate) {
        ArticleWafUnlockCoordinator.enqueue(
            link,
            title,
            visibleCaptcha = attempt.humanCaptcha,
            interstitialHtml = attempt.interstitialHtml,
        )
    }
    if (attempt.needsBrowserRender && escalate) {
        ArticleWafUnlockCoordinator.enqueueClientRender(link, title)
    }
}

/**
 * 浏览器通道升级判定用的「用户已见正文」。
 * early 块缓存未命中时 Screen 会从块缓存 / RSS 摘要解出正文并上屏；此处必须同源，
 * 禁止用空的 early/raw 误判 escalate，从而弹出「正在渲染原网页」tip。
 */
internal suspend fun resolveBlocksForBrowserChannelEscalate(
    feedRepo: FeedRepository,
    item: FeedItem,
    openedBlocks: List<ArticleBlock>?,
): List<ArticleBlock> {
    if (!openedBlocks.isNullOrEmpty()) return openedBlocks
    val cached = feedRepo.getArticleBlockCache(item.link)
    if (cached != null && ArticleBlockCachePolicy.isReadable(cached.blockVersion, cached.blockJson)) {
        val parsed = ArticleBlockJson.fromJson(cached.blockJson)
        val resolved = ArticleContentNormalizer.resolveBlockMediaUrls(parsed, item.link)
        if (resolved.isNotEmpty()) return resolved
    }
    val html = feedRepo.descriptionHtmlOf(item)
        ?: cached?.rawContentBackup?.takeIf { it.isNotBlank() }
    if (html.isNullOrBlank()) return emptyList()
    val normalized = ArticleContentNormalizer.normalizeFromHtml(html, item.link)
    return ArticleContentNormalizer.resolveBlockMediaUrls(normalized.blocks, item.link)
}
