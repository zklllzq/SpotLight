package com.xmankevin.lightspot.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.xmankevin.lightspot.data.article.homePaneArticle
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.article.ArticleSessionViewModel
import com.xmankevin.lightspot.ui.screens.AI_SEARCH_MORE_ANCHOR
import com.xmankevin.lightspot.ui.screens.PODCAST_FULL_LAYER
import com.xmankevin.lightspot.ui.screens.heapMoreAnchorKey
import com.xmankevin.lightspot.ui.screens.home.HomeNewsL2Route
import com.xmankevin.lightspot.ui.shell.AppShellNavigationViewModel
import com.xmankevin.lightspot.ui.unified.FluxGrowOriginStore
import com.xmankevin.lightspot.ui.unified.FluxPaneGroupLeaveCoordinator
import com.xmankevin.lightspot.ui.unified.chrome.InteractiveChromeGlowNavigationGate
import com.xmankevin.lightspot.util.perf.NavigationPerfBooster
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** 横屏资讯右栏整组换 L2 的现场：离场编排、播客全页是否压在本栏、怎么收起。 */
internal class HomePaneGroupCoordinator(
    val group: FluxPaneGroupLeaveCoordinator,
    val podcastExpandedHere: () -> Boolean,
    val collapsePodcast: () -> Unit,
)

@Composable
internal fun rememberHomePaneGroupCoordinator(
    podcastExpandedHere: Boolean,
    collapsePodcast: () -> Unit,
): HomePaneGroupCoordinator {
    val podcastHere by rememberUpdatedState(podcastExpandedHere)
    val collapse by rememberUpdatedState(collapsePodcast)
    return remember {
        HomePaneGroupCoordinator(
            group = FluxPaneGroupLeaveCoordinator(),
            podcastExpandedHere = { podcastHere },
            collapsePodcast = { collapse() },
        )
    }
}

internal fun homeNewsL2EntryKey(route: HomeNewsL2Route): String? = when (route) {
    HomeNewsL2Route.AiSearch -> AI_SEARCH_MORE_ANCHOR
    is HomeNewsL2Route.TopicHeap -> heapMoreAnchorKey(route.heapId)
    HomeNewsL2Route.None -> null
}

/** 右栏此刻 L2 的入口：分组页 / 搜索结果页开着就是它，否则是正文，再否则是播客全页。 */
private fun homePaneL2EntryKey(openL2: HomeNewsL2Route, articleOpen: Boolean): String? =
    homeNewsL2EntryKey(openL2)
        ?: FluxGrowOriginStore.layerAnchor(HOME_ARTICLE_LAYER).takeIf { articleOpen }
        ?: FluxGrowOriginStore.layerAnchor(PODCAST_FULL_LAYER)

/**
 * 资讯列表点开一篇：在窗口内从被点的卡片长出。
 * 横屏右栏已有别的 L2（分组页、另一篇连同上面的播客全页）时，整组按两个入口的上下方向离场，新篇同时进来。
 */
internal fun openHomeArticleFromList(
    item: FeedItem,
    isDark: Boolean,
    useNavRail: Boolean,
    navVm: AppShellNavigationViewModel,
    articleSession: ArticleSessionViewModel,
    scope: CoroutineScope,
    pane: HomePaneGroupCoordinator,
) {
    if (useNavRail) {
        val openL2 = navVm.homeNewsL2.value
        // 父栏卡片和「查看更多」是两个入口：卡片即使也在分组里，分组页照样整组离场。
        // 搜索结果页与左栏搜索结果同一组，留着。
        val articleOpen = articleSession.session.value.article.homePaneArticle() != null
        val leaving = buildSet {
            if (openL2 is HomeNewsL2Route.TopicHeap) add(HOME_NEWS_L2_LAYER)
            if (pane.podcastExpandedHere()) add(PODCAST_FULL_LAYER)
        }
        if (leaving.isNotEmpty()) {
            pane.group.leave(
                layers = leaving,
                incoming = if (articleOpen) null else HOME_ARTICLE_LAYER,
                fromKey = homePaneL2EntryKey(openL2, articleOpen),
                toKey = FluxGrowOriginStore.openedAnchorKey,
                readyWhen = { articleSession.session.value.article.homePaneArticle()?.link == item.link },
                onLeft = {
                    if (HOME_NEWS_L2_LAYER in leaving) navVm.closeHomeNewsL2()
                    if (PODCAST_FULL_LAYER in leaving) pane.collapsePodcast()
                },
            )
        }
    }
    NavigationPerfBooster.onNavigationStart(articleContentTransition = true)
    scope.launch {
        InteractiveChromeGlowNavigationGate.navigateCoveringGlow {
            articleSession.openArticle(item, isDark)
        }
    }
}

/**
 * 打开资讯 L2（AI 搜索结果 / 分组查看更多）。
 * 横屏右栏开着正文（连同上面的播客全页）时，整组按两个入口的上下方向离场，L2 同时进来；
 * 已开着别的 L2 时在原层里换页，同一个方向。
 */
internal fun openHomeNewsL2ClosingArticle(
    route: HomeNewsL2Route,
    useNavRail: Boolean,
    articleOpen: Boolean,
    navVm: AppShellNavigationViewModel,
    articleSession: ArticleSessionViewModel,
    pane: HomePaneGroupCoordinator,
) {
    if (!useNavRail) {
        navVm.openHomeNewsL2(route)
        return
    }
    val openL2 = navVm.homeNewsL2.value
    val leaving = buildSet {
        if (articleOpen) add(HOME_ARTICLE_LAYER)
        if (pane.podcastExpandedHere()) add(PODCAST_FULL_LAYER)
    }
    if (leaving.isNotEmpty()) {
        pane.group.leave(
            layers = leaving,
            incoming = if (openL2 is HomeNewsL2Route.None) HOME_NEWS_L2_LAYER else null,
            fromKey = homePaneL2EntryKey(openL2, articleOpen),
            toKey = homeNewsL2EntryKey(route),
            readyWhen = { navVm.homeNewsL2.value == route },
            onLeft = {
                if (HOME_ARTICLE_LAYER in leaving) articleSession.closeArticle()
                if (PODCAST_FULL_LAYER in leaving) pane.collapsePodcast()
            },
        )
    }
    navVm.openHomeNewsL2(route)
}
