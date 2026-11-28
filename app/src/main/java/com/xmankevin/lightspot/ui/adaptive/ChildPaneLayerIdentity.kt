package com.xmankevin.lightspot.ui.adaptive

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.xmankevin.lightspot.data.article.ArticlePresentationTab

/** 各栏目子栈长出层的身份，横竖屏宿主同名，转屏后收回打开时那张入口卡。 */
internal fun childStackLayerIdentity(articlePresentationTab: Int): String = "child_stack:$articlePresentationTab"

/**
 * 正文长出层的身份，按打开它的栏目取。同一篇正文竖屏挂在全局正文层、横屏挂在本栏子栈，
 * 两边都用这个名字，转屏后才收得回打开时那张卡。
 */
internal fun articleLayerIdentity(articlePresentationTab: Int): String =
    if (articlePresentationTab == ArticlePresentationTab.HOME) {
        com.xmankevin.lightspot.ui.HOME_ARTICLE_LAYER
    } else {
        "article:$articlePresentationTab"
    }

/** 子栈长出层当前的身份：栈顶是正文时用 [articleLayerIdentity]，其余用 [childStackLayerIdentity]。出栈收回期间沿用最后一个非空栈顶。 */
@Composable
internal fun rememberChildStackLayerIdentity(stack: ChildPaneStackState, articlePresentationTab: Int): String {
    val topIsArticle = remember(stack) { booleanArrayOf(false) }
    val top = stack.top
    if (top != ChildPaneRoute.None) topIsArticle[0] = top is ChildPaneRoute.ArticleFromSettings
    return if (topIsArticle[0]) {
        articleLayerIdentity(articlePresentationTab)
    } else {
        childStackLayerIdentity(articlePresentationTab)
    }
}

/** 子栈一页的内容键：正文按链接、推理详情按任务，其余按页型。换页过渡和重内容闸门共用。 */
internal fun childPaneRouteContentKey(route: ChildPaneRoute): String? = when (route) {
    is ChildPaneRoute.ArticleFromSettings -> route.articleLink
    is ChildPaneRoute.InferenceTaskDetail -> route.taskId
    else -> route::class.simpleName
}
