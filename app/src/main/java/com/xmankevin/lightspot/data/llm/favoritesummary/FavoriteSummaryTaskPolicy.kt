package com.xmankevin.lightspot.data.llm.favoritesummary
/** 收藏任务跨文章切换：状态按 link，离开文章不取消。 */
object FavoriteSummaryTaskPolicy {
    fun shouldCancelFavoriteOnArticleClose(): Boolean = false

    fun uiGenerating(activeLinks: Set<String>, currentArticleLink: String?): Boolean =
        currentArticleLink != null && currentArticleLink in activeLinks

    fun applyLinkGenerating(
        activeLinks: Set<String>,
        eventLink: String,
        generating: Boolean,
    ): Set<String> = if (generating) activeLinks + eventLink else activeLinks - eventLink
}
