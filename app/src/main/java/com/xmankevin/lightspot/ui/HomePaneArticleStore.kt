package com.xmankevin.lightspot.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.xmankevin.lightspot.data.article.ArticlePresentationTab
import com.xmankevin.lightspot.data.article.ArticleState
import com.xmankevin.lightspot.data.article.homePaneArticle
import com.xmankevin.lightspot.data.article.homePaneArticleCovering
import com.xmankevin.lightspot.data.article.ownerTabOrHome
import com.xmankevin.lightspot.data.model.FeedItem

/** 横屏资讯子栏这一刻该画的正文、是否被别的栏目的正文盖着、是否正在收回。 */
internal data class HomePaneArticleView(
    val selected: FeedItem?,
    val covering: Boolean,
    val closing: Boolean,
)

/**
 * 横屏资讯子栏自己记住的那一篇。
 * 别的栏目占着会话时，资讯子栏留着自己的那篇；用户在资讯栏关掉之后，不能再被记住的那篇顶回来。
 */
@Stable
internal class HomePaneArticleStore {
    private var hold by mutableStateOf<FeedItem?>(null)
    private var dismissed by mutableStateOf(false)
    private var closePending = false

    fun resolve(session: ArticleState): HomePaneArticleView {
        val homeOwned = session.ownerTabOrHome() == ArticlePresentationTab.HOME
        val homeSession = session.homePaneArticle()
        val closingHome = session.isArticleClosing && homeOwned
        // 不管从哪条路关（子栏返回、文章页自己的返回、别处关文章），一开始收回就不再记住，
        // 收回播完要报给会话；否则收完会被记住的那篇重新长出来。
        if (closingHome) {
            dismissed = true
            hold = null
            closePending = true
        } else if (homeSession != null) {
            hold = homeSession
            dismissed = false
        }
        val selected = when {
            dismissed && closingHome -> session.selectedArticle
            dismissed -> null
            homeSession != null -> homeSession
            else -> hold
        }
        return HomePaneArticleView(
            selected = selected,
            covering = session.homePaneArticleCovering() || (selected != null && !homeOwned),
            closing = closingHome,
        )
    }

    fun close(session: ArticleState, closeArticle: () -> Unit) {
        dismissed = true
        hold = null
        if (session.ownerTabOrHome() == ArticlePresentationTab.HOME && session.selectedArticle != null) {
            closePending = true
            closeArticle()
        }
    }

    fun onCloseFinished(finish: () -> Unit) {
        if (!closePending) return
        closePending = false
        hold = null
        finish()
    }
}

/**
 * 横屏父子级：父级（首页列表 / 搜索结果列表）另选一篇文章时，收起本栏已展开的播客全屏，让右栏切到新文章。
 * 用 state 变化驱动而非点击回调：列表项的 onClick 被 remember(link) 缓存，旧闭包会捕获过期的播客状态。
 * 从文章内拉起播客时 currentLink 不变，不会误收起；转屏、切回资讯栏会重跑，同样不收。
 */
@Composable
internal fun CollapsePodcastWhenArticleChanges(
    podcastExpanded: Boolean,
    currentLink: String?,
    onCollapse: () -> Unit,
    /** 播客全页正随旧 L2 整组离场：离场播完由那一段收起，这里不再先收一次。 */
    leavesWithGroup: () -> Boolean,
) {
    var linkWhenPodcastOpened by remember { mutableStateOf<String?>(null) }
    val latestCollapse by rememberUpdatedState(onCollapse)
    LaunchedEffect(podcastExpanded) {
        if (podcastExpanded) linkWhenPodcastOpened = currentLink
    }
    LaunchedEffect(currentLink) {
        if (
            !leavesWithGroup() &&
            podcastExpanded &&
            currentLink != null &&
            linkWhenPodcastOpened != null &&
            currentLink != linkWhenPodcastOpened
        ) {
            latestCollapse()
        }
    }
}
