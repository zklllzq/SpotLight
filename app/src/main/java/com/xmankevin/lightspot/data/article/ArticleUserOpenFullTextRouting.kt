package com.xmankevin.lightspot.data.article

import android.util.Log
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.FeedItem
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
    session: ArticleSessionStateWriter,
    visibleBlocks: suspend () -> List<ArticleBlock>,
    openFileBody: (ArticleFileKind) -> Unit,
) {
    if (session.value.article.selectedArticle?.link != link || session.value.article.isArticleClosing) return
    // 队列在进程协程中异步发布。先把交接写进同一篇会话，避免常规抓取先结束一帧。
    fun beginBrowser(clientRender: Boolean) {
        session.update { st ->
            if (st.article.selectedArticle?.link != link || st.article.isArticleClosing) return@update st
            st.copy(article = st.article.copy(wafUnlockInProgress = true, wafUnlockClientRender = clientRender))
        }
    }
    fun requestClientRender() {
        // 冷却中的同一篇不会再发进度或终态，不能把上一次渲染失败改报为「暂无正文」。
        var accepted = false
        ArticleWafUnlockCoordinator.enqueueClientRender(link, title) {
            accepted = true
            beginBrowser(true)
        }
        if (!accepted) session.update { st ->
            if (st.article.selectedArticle?.link != link || st.article.isArticleClosing ||
                st.article.wafUnlockInProgress || st.article.preloadedBlocksIsFullText
            ) return@update st
            st.copy(article = st.article.copy(bodyLoadFailed = true, wafUnlockClientRender = true))
        }
    }
    attempt.fileKind?.let { kind ->
        openFileBody(kind)
        return
    }
    if (attempt.openOriginalPage) {
        // 源站拒绝时同样只在用户已见正文不完整时才渲染原网页，可读摘要不被加载页顶替。
        if (ArticleWafUnlockPolicy.shouldEscalateToBrowserChannel(visibleBlocks(), title)) requestClientRender()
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
        beginBrowser(false)
        ArticleWafUnlockCoordinator.enqueue(
            link,
            title,
            visibleCaptcha = attempt.humanCaptcha,
            interstitialHtml = attempt.interstitialHtml,
        )
    }
    if (attempt.needsBrowserRender && escalate) {
        requestClientRender()
    }
}

/**
 * 浏览器通道升级判定用的「用户已见正文」。
 * early 块缓存未命中时 Screen 会从块缓存 / RSS 摘要解出正文并上屏；此处必须同源，
 * 禁止用空的 early/raw 误判 escalate，从而在已有全文时显示网页加载页。
 */
internal suspend fun resolveBlocksForBrowserChannelEscalate(
    feedRepo: FeedRepository,
    item: FeedItem,
    openedBlocks: List<ArticleBlock>?,
): List<ArticleBlock> {
    if (ArticleBodyReadabilityPolicy.hasContent(openedBlocks, item.title)) return openedBlocks.orEmpty()
    val cached = feedRepo.getArticleBlockCache(item.link)
    cached?.let { item.readableCachedBody(it.blockVersion, it.blockJson, it.isFullTextVersion) }
        ?.let { (blocks, _) -> return blocks }
    val html = feedRepo.descriptionHtmlOf(item)
        ?: cached?.rawContentBackup?.takeIf { it.isNotBlank() }
    return item.readableSummaryBody(html)?.second.orEmpty()
}
