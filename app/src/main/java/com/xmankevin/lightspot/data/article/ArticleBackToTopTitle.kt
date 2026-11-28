package com.xmankevin.lightspot.data.article

/**
 * 资讯内容页顶栏文章标题可见性。
 * 回顶一开始即隐藏，避免等滚动结束 + motion suppress 才开始淡出。
 */
internal fun resolveArticleTopBarTitleVisible(
    backToTopInProgress: Boolean,
    firstVisibleItemIndex: Int,
): Boolean {
    if (backToTopInProgress) return false
    return firstVisibleItemIndex > 0
}
