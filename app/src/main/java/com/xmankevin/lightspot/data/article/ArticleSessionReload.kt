package com.xmankevin.lightspot.data.article

import android.util.Log
import com.xmankevin.lightspot.data.insight.article.ArticleReadingSessionTracker
import com.xmankevin.lightspot.data.insight.article.articleBlocksPlainTextCharCount
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.util.coroutines.runCatchingCancellable
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.update

/**
 * 文章会话「重新加载 / 卡片换篇」：从 [ArticleSessionCoordinator] 按所有权拆出。
 */

/**
 * 文章页「重新加载」：清除本地缓存与关联数据，从 RSS / 网络重新拉取并刷新当前页。
 * @return 是否已受理（当前有 selectedArticle）
 */
fun ArticleSessionCoordinator.reloadCurrentArticle(
    launchIO: (suspend () -> Unit) -> Unit,
): Boolean {
    val item = _session.value.article.selectedArticle ?: return false
    if (_session.value.article.isArticleReloading) return false
    if (!isNetworkAvailable()) {
        host.showToast(ArticleReloadUiMessages.offlinePreflightToast())
        return false
    }
    translationJob?.cancel()
    openArticleHeavyIOJob?.cancel()
    val link = item.link
    // 用户点重新加载是明确重试：解除这一篇的客户端渲染失败冷却。
    ClientRenderFailureCache.clear(link)
    val networkReachableAtStart = isNetworkAvailable()
    _session.update { st ->
        st.copy(
            article = st.article.copy(
                isArticleReloading = true,
                preloadedBlocks = null,
                preloadedBlocksIsFullText = false,
                openingBodyCachePending = false,
                preloadedBlocksSettled = false,
                bodyLoadFailed = false,
                wafUnlockClientRender = st.article.wafUnlockInProgress && st.article.wafUnlockClientRender,
                preloadedTranslatedBlocks = null,
                currentArticleAutoSummary = st.article.currentArticleAutoSummary?.takeIf { it.fromPdf },
                cachedArticleHtml = st.article.cachedArticleHtml - link,
                itemTranslations = st.article.itemTranslations - link,
                itemBodyShowOriginal = st.article.itemBodyShowOriginal - link,
                translationHydratedFromDisk = true,
                contentReloadGeneration = st.article.contentReloadGeneration + 1,
            ),
            translation = TranslationState(showOriginal = true),
        )
    }
    launchIO {
        runCatchingCancellable {
            val outcome = reloadArticleFromNetwork(item)
            val preview = outcome.blocks.takeIf { ArticleBodyReadabilityPolicy.hasContent(it, outcome.feedItem.title) }
            // 页面不再把纯链接当成可读预览，重新加载也必须直接交接，不能靠预览触发第二次请求。
            outcome.attempt?.let { routeOpenedBody(outcome.feedItem, it, preview) }
            outcome to preview
        }.fold(
            onSuccess = { (outcome, preview) ->
                _session.update { st ->
                    if (st.article.selectedArticle?.link != link) return@update st
                    st.copy(
                        article = st.article.copy(
                            selectedArticle = outcome.feedItem,
                            isArticleReloading = false,
                            preloadedBlocks = st.article.preloadedBlocks ?: preview,
                            preloadedBlocksIsFullText = st.article.preloadedBlocksIsFullText || (preview != null && outcome.isFullText),
                            preloadedBlocksSettled = true,
                            bodyLoadFailed = st.article.bodyLoadFailed || outcome.attempt?.fetchFailed == true,
                            preloadedTranslatedBlocks = null,
                            currentArticleAutoSummary = st.article.currentArticleAutoSummary?.takeIf { it.fromPdf },
                        ),
                        translation = TranslationState(showOriginal = true),
                    )
                }
                val current = _session.value.article
                if (current.selectedArticle?.link == link) {
                    host.replaceFeedItem(link, outcome.feedItem)
                    if (!current.wafUnlockInProgress && current.fileBody == null) {
                        host.showToast(
                            if (current.preloadedBlocks.isNullOrEmpty()) ArticleReloadUiMessages.emptyBlocksToast(networkReachableAtStart)
                            else ArticleReloadUiMessages.SUCCESS,
                        )
                    }
                }
                if (preview != null) {
                    ArticleReadingSessionTracker.updateWordCount(
                        articleBlocksPlainTextCharCount(preview),
                    )
                }
                val isFavorited = host.favoriteLinks.contains(link)
                if (isFavorited && (preview != null || current.fileBody is ArticleFileBody.PdfReady)) {
                    runSilentAutoSummaryIfNeeded(link, true)
                }
            },
            onFailure = { err ->
                Log.w("LightSpot/Article", "reloadCurrentArticle failed link=$link", err)
                _session.update { st ->
                    if (st.article.selectedArticle?.link != link) return@update st
                    st.copy(
                        article = st.article.copy(
                            isArticleReloading = false,
                            preloadedBlocksSettled = true,
                            bodyLoadFailed = true,
                        ),
                    )
                }
                host.showToast(ArticleReloadUiMessages.failureToast(err))
            },
        )
    }
    return true
}

fun ArticleSessionCoordinator.replaceArticleWithItemFromCard(
    link: String,
    isDark: Boolean,
    openArticle: (FeedItem, Boolean) -> Unit,
) {
    val item = host.feedItems.find { it.link == link } ?: return
    openArticle(item, isDark)
}

/**
 * 取消进行中的关闭协程并立即退出「关闭中」态，避免 [isArticleClosing] 残留导致 MainActivity 底层误拦触摸。
 * 不清理 [selectedArticle]（由紧随其后的 [openArticle] 或 [finalizeCloseArticle] 负责）。
 */
fun ArticleSessionCoordinator.abortArticleCloseJob() {
    closeArticleJob?.cancel()
    closeArticleJob = null
    if (!_session.value.article.isArticleClosing) return
    host.setUiPerformanceProtected(false)
    _session.update { it.copy(article = it.article.copy(isArticleClosing = false)) }
}
