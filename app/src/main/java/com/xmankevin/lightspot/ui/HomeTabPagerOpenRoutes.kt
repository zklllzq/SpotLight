package com.xmankevin.lightspot.ui

import com.xmankevin.lightspot.data.article.homePaneArticle
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.article.ArticleSessionViewModel
import com.xmankevin.lightspot.ui.navigation.NavTransitions
import com.xmankevin.lightspot.ui.screens.HomeViewModel
import com.xmankevin.lightspot.ui.screens.home.HomeNewsL2Route
import com.xmankevin.lightspot.ui.shell.AppShellNavigationViewModel
import com.xmankevin.lightspot.ui.unified.chrome.InteractiveChromeGlowNavigationGate
import com.xmankevin.lightspot.util.perf.NavigationPerfBooster
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 资讯列表点开一篇：在窗口内从被点的卡片长出；
 * 横屏右栏已开着另一篇时旧篇淡出、新篇淡入（方案稿 `.a-in.xo` / `.xi`）。
 */
internal fun openHomeArticleFromList(
    item: FeedItem,
    isDark: Boolean,
    useNavRail: Boolean,
    navVm: AppShellNavigationViewModel,
    viewModel: HomeViewModel,
    articleSession: ArticleSessionViewModel,
    scope: CoroutineScope,
) {
    val openHeap = navVm.homeNewsL2.value
    if (useNavRail && openHeap is HomeNewsL2Route.TopicHeap) {
        val triage = viewModel.inboxTriageUiState.value
        val inOpenHeap = (triage.unfilteredHeaps + triage.visibleHeaps).any { heap ->
            heap.heapId == openHeap.heapId && heap.articles.any { it.item.link == item.link }
        }
        if (!inOpenHeap) navVm.closeHomeNewsL2()
    }
    NavigationPerfBooster.onNavigationStart(articleContentTransition = true)
    scope.launch {
        InteractiveChromeGlowNavigationGate.navigateCoveringGlow {
            articleSession.openArticle(item, isDark)
        }
    }
}

/**
 * 打开资讯 L2（AI 搜索结果 / 分组查看更多）。横屏右栏开着文章时先关文章；
 * 右栏原本没有 L2 时等文章收回再开，免得两段动画叠在一起。
 */
internal fun openHomeNewsL2ClosingArticle(
    route: HomeNewsL2Route,
    useNavRail: Boolean,
    articleOpen: Boolean,
    navVm: AppShellNavigationViewModel,
    articleSession: ArticleSessionViewModel,
    scope: CoroutineScope,
) {
    if (!useNavRail || !articleOpen) {
        navVm.openHomeNewsL2(route)
        return
    }
    val needSlideIn = navVm.homeNewsL2.value is HomeNewsL2Route.None
    articleSession.closeArticle()
    if (!needSlideIn) {
        navVm.openHomeNewsL2(route)
        return
    }
    scope.launch {
        delay(NavTransitions.DETAIL_TRANSITION_DURATION_MS.toLong() + 24L)
        navVm.openHomeNewsL2(route)
    }
}
