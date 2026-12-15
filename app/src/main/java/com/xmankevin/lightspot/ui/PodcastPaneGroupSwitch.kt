package com.xmankevin.lightspot.ui

import com.xmankevin.lightspot.data.article.ArticlePresentationTab
import com.xmankevin.lightspot.ui.adaptive.ChildPaneRoute
import com.xmankevin.lightspot.ui.adaptive.ChildPaneStackState
import com.xmankevin.lightspot.ui.adaptive.articleLayerIdentity
import com.xmankevin.lightspot.ui.adaptive.overlayRouteOrNull
import com.xmankevin.lightspot.ui.screens.PODCAST_FULL_LAYER
import com.xmankevin.lightspot.ui.unified.FluxGrowOriginStore
import com.xmankevin.lightspot.ui.unified.FluxPaneGroupLeaveCoordinator

/** 播客 TAB 右栏正文层（子栈长出层）在整组换 L2 里的身份。 */
internal const val PODCAST_ARTICLE_LAYER = "podcast_pane_article"

/** 横屏播客右栏整组换 L2 的现场：离场编排、子栈、播客全页是否压在本栏、怎么收起、怎么清掉正文。 */
internal class PodcastPaneGroupCoordinator(
    val group: FluxPaneGroupLeaveCoordinator,
    val stack: ChildPaneStackState,
    val podcastShownHere: () -> Boolean,
    val shownPodcastId: () -> String?,
    val collapsePodcast: () -> Unit,
    val dropArticle: () -> Unit,
)

/** 右栏此刻 L2 的入口：开着正文时是正文（播客全页是它的 L3），否则是播客全页。 */
private fun PodcastPaneGroupCoordinator.l2EntryKey(): String? =
    if (stack.overlayRouteOrNull() != null) {
        FluxGrowOriginStore.layerAnchor(articleLayerIdentity(ArticlePresentationTab.PODCAST))
    } else {
        FluxGrowOriginStore.layerAnchor(PODCAST_FULL_LAYER)
    }

/** 列表点开一篇正文：右栏的播客全页（不论是 L2 还是正文的 L3）随旧 L2 离场，正文换篇或在位进来。 */
internal fun PodcastPaneGroupCoordinator.beforeOpenArticleFromList(link: String) {
    if (!podcastShownHere()) return
    val articleOpen = stack.overlayRouteOrNull() != null
    group.leave(
        layers = setOf(PODCAST_FULL_LAYER),
        incoming = if (articleOpen) null else PODCAST_ARTICLE_LAYER,
        fromKey = l2EntryKey(),
        toKey = FluxGrowOriginStore.openedAnchorKey,
        readyWhen = { (stack.top as? ChildPaneRoute.ArticleFromSettings)?.articleLink == link },
        onLeft = collapsePodcast,
    )
}

/** 列表拉起一条播客：右栏开着的正文（连同它上面的播客全页）随旧 L2 离场，播客全页换条目或在位进来。 */
internal fun PodcastPaneGroupCoordinator.beforeExpandFromList(entryId: String) {
    if (stack.overlayRouteOrNull() == null) return
    group.leave(
        layers = setOf(PODCAST_ARTICLE_LAYER),
        incoming = if (podcastShownHere()) null else PODCAST_FULL_LAYER,
        fromKey = l2EntryKey(),
        toKey = FluxGrowOriginStore.openedAnchorKey,
        readyWhen = { podcastShownHere() && shownPodcastId() == entryId },
        onLeft = dropArticle,
    )
}
