package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.model.FeedItem

/** 主 Tab 索引：与底部导航 Home / Podcast / Settings 一致。 */
object ArticlePresentationTab {
    const val HOME = 0
    const val PODCAST = 1
    const val SETTINGS = 2
}

fun ArticleState.ownerTabOrHome(): Int = presentationTab ?: ArticlePresentationTab.HOME

fun ArticleState.isOwnedByTab(tabIndex: Int): Boolean = ownerTabOrHome() == tabIndex

fun ArticleState.homePaneArticle(): FeedItem? =
    selectedArticle.takeIf { ownerTabOrHome() == ArticlePresentationTab.HOME }

/**
 * 正文还压着下面那层：关页一开始就不算，下面那层随正文收回同时退回原样。
 * [selectedArticle] 要等收回与收尾错峰都播完才清空，不能拿来判断压没压着；
 * 凡是「正文压没压着 / 正文层开没开」都走这里，不得直接拿 [selectedArticle] 判。
 */
fun ArticleState.articleCovering(): Boolean =
    selectedArticle != null && !isArticleClosing

/** 首页（资讯）名下的正文还压着下面那层（空页 / 查看更多），口径同 [articleCovering]。 */
fun ArticleState.homePaneArticleCovering(): Boolean =
    articleCovering() && ownerTabOrHome() == ArticlePresentationTab.HOME
