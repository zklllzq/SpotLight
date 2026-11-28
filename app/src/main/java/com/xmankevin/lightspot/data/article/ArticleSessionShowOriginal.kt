package com.xmankevin.lightspot.data.article

import kotlinx.coroutines.flow.update

/**
 * 文章会话「显示原文」偏好：列表标题与正文各一份，从 [ArticleSessionCoordinator] 按所有权拆出。
 */

fun ArticleSessionCoordinator.toggleTitleShowOriginalInList(
    link: String,
    launchIO: (suspend () -> Unit) -> Unit,
) {
    val current = _session.value.article.itemTitleShowOriginal[link] ?: true
    val next = !current
    launchIO {
        showOriginalTitleInListDataStore.setShowOriginalTitleInList(link, next)
    }
    _session.update { it.copy(article = it.article.copy(itemTitleShowOriginal = it.article.itemTitleShowOriginal + (link to next))) }
}

suspend fun ArticleSessionCoordinator.loadItemTitleShowOriginalMap() {
    val map = showOriginalTitleInListDataStore.getAllShowOriginalTitleInList()
    if (map.isNotEmpty()) _session.update { it.copy(article = it.article.copy(itemTitleShowOriginal = map)) }
}

/** 正文显示偏好随 feed 加载批量水合：openArticle 首帧零 IO 直接读内存。 */
suspend fun ArticleSessionCoordinator.loadItemBodyShowOriginalMap() {
    val map = showOriginalDataStore.getAllShowOriginal()
    if (map.isNotEmpty()) _session.update { it.copy(article = it.article.copy(itemBodyShowOriginal = map)) }
}
