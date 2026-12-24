package com.xmankevin.lightspot.ui.adaptive

import com.xmankevin.lightspot.data.article.OpenArticleIntent
import com.xmankevin.lightspot.data.article.ArticlePresentationTab

import androidx.lifecycle.viewModelScope
import com.xmankevin.lightspot.ui.article.ArticleSessionViewModel
import com.xmankevin.lightspot.ui.screens.HomeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** 大屏右栏子栈：压入文章 L4（须先由调用方打开 ViewModel 文章状态）。 */
fun ChildPaneStackState.pushSettingsArticle(
    articleLink: String,
    viewModel: HomeViewModel,
    articleSession: ArticleSessionViewModel,
    isDark: Boolean,
    presentationTab: Int = ArticlePresentationTab.SETTINGS,
    /** 调用方已构造的 [FeedItem]（如稍后阅读行），可避免打开前阻塞 IO。 */
    feedItem: com.xmankevin.lightspot.data.model.FeedItem? = null,
    /** 为 false 时首入文章路由用 replace 而非 push（播客 Tab 内打开文章避免叠栈）。 */
    pushToStack: Boolean = true,
    /** 打开前调用（如记下关文章后回哪个子页）。 */
    beforeOpen: () -> Unit = {},
) {
    viewModel.viewModelScope.launch(Dispatchers.Main.immediate) {
        val item = feedItem
            ?: viewModel.state.value.feed.items.find { it.link == articleLink }
            ?: articleSession.getCachedFeedItemByLink(articleLink)
            ?: return@launch
        beforeOpen()
        articleSession.openArticle(item, isDark, presentationTab)
        val route = ChildPaneRoute.ArticleFromSettings(articleLink)
        if (top is ChildPaneRoute.ArticleFromSettings) {
            replaceTop(route)
        } else if (pushToStack) {
            push(route)
        } else {
            replaceTop(route)
        }
    }
}

/** 设置 Tab 子栈与播客全屏展开对齐：大屏压栈播客路由，竖屏可走全局全屏展开。 */
fun ChildPaneStackState.openSettingsTabPodcastForCrossTabReconcile(
    entry: com.xmankevin.lightspot.data.prefs.PodcastEntry,
    queue: List<com.xmankevin.lightspot.data.prefs.PodcastEntry>,
    onExpandPodcastFullScreen: (com.xmankevin.lightspot.data.prefs.PodcastEntry, List<com.xmankevin.lightspot.data.prefs.PodcastEntry>) -> Unit,
    alsoExpandGlobally: Boolean = true,
) {
    if (alsoExpandGlobally) {
        onExpandPodcastFullScreen(entry, queue)
    } else {
        pushSettingsPodcast(entry.id)
    }
}

/** 在窗口里打开正文并压栈，从被点的卡片长出。 */
fun ChildPaneStackState.pushSettingsArticleItem(
    openArticle: () -> Unit,
    item: com.xmankevin.lightspot.data.model.FeedItem,
    beforeOpen: () -> Unit = {},
) {
    beforeOpen()
    openArticle()
    val route = ChildPaneRoute.ArticleFromSettings(item.link)
    // 方案C 换篇：栈顶已是文章时 replace 而非叠栈，减轻横屏 preceding 层与 Pop 退出复杂度。
    if (top is ChildPaneRoute.ArticleFromSettings) {
        replaceTop(route)
    } else {
        push(route)
    }
}

fun ChildPaneStackState.pushSettingsPodcast(podcastEntryId: String) {
    push(ChildPaneRoute.Podcast(podcastEntryId))
}

fun ChildPaneStackState.pushInferenceTaskDetail(taskId: String) {
    val route = ChildPaneRoute.InferenceTaskDetail(taskId)
    if (top is ChildPaneRoute.InferenceTaskDetail) {
        replaceTop(route)
    } else {
        push(route)
    }
}

fun ChildPaneStackState.pushHdrVerification() {
    if (top is ChildPaneRoute.HdrVerification) return
    push(ChildPaneRoute.HdrVerification)
}

fun ChildPaneStackState.pushLiveVerification() {
    if (top is ChildPaneRoute.LiveVerification) return
    push(ChildPaneRoute.LiveVerification)
}

fun ChildPaneStackState.pushProfileReadingMore() {
    if (top is ChildPaneRoute.ProfileReadingMore) return
    push(ChildPaneRoute.ProfileReadingMore)
}

/**
 * 弹出栈顶并处理关联副作用（关闭文章、无其它文章帧时 closeArticle；如果仍有文章则还原最顶部的文章状态以规避内存泄露与状态不同步）。
 */
fun ChildPaneStackState.popWithSideEffects(
    viewModel: HomeViewModel,
    articleSession: ArticleSessionViewModel,
    articlePresentationTab: Int = ArticlePresentationTab.SETTINGS,
) {
    val poppedRoute = top
    pop()
    val newTop = top

    when (poppedRoute) {
        is ChildPaneRoute.ArticleFromSettings -> {
            val stillHasArticle = stack.any { it is ChildPaneRoute.ArticleFromSettings }
            if (!stillHasArticle) {
                articleSession.closeArticleIfOwnedBy(articlePresentationTab)
            } else {
                // 栈中依然存在文章路由，恢复栈中最顶部的文章详情，避免状态不同步
                val topArticle = stack.lastOrNull { it is ChildPaneRoute.ArticleFromSettings } as? ChildPaneRoute.ArticleFromSettings
                if (topArticle != null) {
                    articleSession.openArticleByLink(
                        topArticle.articleLink,
                        false,
                        articlePresentationTab,
                        intent = OpenArticleIntent.StackReconcile,
                    )
                }
            }
        }
        is ChildPaneRoute.Podcast,
        is ChildPaneRoute.InferenceTaskDetail,
        is ChildPaneRoute.HdrVerification,
        is ChildPaneRoute.ProfileReadingMore,
        is ChildPaneRoute.LiveVerification -> {
            // 弹出了非文章层级（含 HDR 验证 L3）
            if (newTop is ChildPaneRoute.ArticleFromSettings) {
                // 如果回退后的栈顶刚好是文章，则恢复对应的文章在 ViewModel 中的状态
                articleSession.openArticleByLink(
                    newTop.articleLink,
                    false,
                    articlePresentationTab,
                    intent = OpenArticleIntent.StackReconcile,
                )
            } else {
                // 新的栈顶不是文章，检查整个栈里还有没有文章路由
                val stillHasArticle = stack.any { it is ChildPaneRoute.ArticleFromSettings }
                if (!stillHasArticle) {
                    // 栈中已无任何文章，主动关闭 ViewModel 中打开的文章，规避多级子栈内存泄露
                    articleSession.closeArticleIfOwnedBy(articlePresentationTab)
                } else {
                    // 栈中虽有文章，但被更浅的层级（如 TaskDetail）覆盖着，依然同步恢复它，以便后续弹出时顺畅承接
                    val topArticle = stack.lastOrNull { it is ChildPaneRoute.ArticleFromSettings } as? ChildPaneRoute.ArticleFromSettings
                    if (topArticle != null) {
                        articleSession.openArticleByLink(
                            topArticle.articleLink,
                            false,
                            articlePresentationTab,
                            intent = OpenArticleIntent.StackReconcile,
                        )
                    }
                }
            }
        }
        is ChildPaneRoute.None -> {
            // 如果栈空了，且 ViewModel 依然保持着 selectedArticle，则主动 close 以规避泄漏
            articleSession.closeArticleIfOwnedBy(articlePresentationTab)
        }
    }
}

private fun ArticleSessionViewModel.closeArticleIfOwnedBy(tab: Int) {
    val presentation = session.value.article.presentationTab
    if (presentation == tab) closeArticle()
}

/**
 * 主动清空子栈并同步释放关联的资讯详情内存。
 */
fun ChildPaneStackState.clearWithSideEffects(
    viewModel: HomeViewModel,
    articleSession: ArticleSessionViewModel,
) {
    clear()
    articleSession.closeArticle()
}

fun ChildPaneStackState.overlayRouteOrNull(): ChildPaneRoute? =
    top.takeIf { it !is ChildPaneRoute.None }
