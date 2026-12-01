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

/** PDF 正文里没有标题项：一离开顶部就在顶栏显示标题，回到顶部时收起。 */
internal fun resolveArticlePdfTopBarTitleVisible(scrolledPx: Int): Boolean = scrolledPx > 0
