package com.xmankevin.lightspot.data.article

import android.util.Log
import com.xmankevin.lightspot.data.insight.article.ArticleReadingSessionTracker
import com.xmankevin.lightspot.data.insight.article.articleBlocksPlainTextCharCount
import com.xmankevin.lightspot.data.model.FeedItem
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
                preloadedBlocksSettled = false,
                preloadedTranslatedBlocks = null,
                currentArticleAutoSummary = null,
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
        runCatching {
            reloadArticleFromNetwork(item)
        }.fold(
            onSuccess = { outcome ->
                _session.update { st ->
                    if (st.article.selectedArticle?.link != link) return@update st
                    st.copy(
                        article = st.article.copy(
                            selectedArticle = outcome.feedItem,
                            isArticleReloading = false,
                            preloadedBlocks = outcome.blocks.takeIf { it.isNotEmpty() },
                            preloadedBlocksIsFullText = outcome.isFullText,
                            preloadedBlocksSettled = true,
                            preloadedTranslatedBlocks = null,
                            currentArticleAutoSummary = null,
                        ),
                        translation = TranslationState(showOriginal = true),
                    )
                }
                if (_session.value.article.selectedArticle?.link == link) {
                    host.replaceFeedItem(link, outcome.feedItem)
                    host.showToast(
                        when {
                            outcome.blocks.isEmpty() ->
                                ArticleReloadUiMessages.emptyBlocksToast(networkReachableAtStart)
                            else -> ArticleReloadUiMessages.SUCCESS
                        },
                    )
                }
                if (outcome.blocks.isNotEmpty()) {
                    ArticleReadingSessionTracker.updateWordCount(
                        articleBlocksPlainTextCharCount(outcome.blocks),
                    )
                }
                val isFavorited = host.favoriteLinks.contains(link)
                if (isFavorited && outcome.blocks.isNotEmpty()) {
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
