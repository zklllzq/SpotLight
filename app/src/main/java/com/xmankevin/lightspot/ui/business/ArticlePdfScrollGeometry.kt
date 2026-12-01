package com.xmankevin.lightspot.ui.business

/**
 * PDF 阅读位置，以「页」为单位：阅读线（顶部内边距处）落在第几页的哪个比例。
 * 页距取相邻两页顶边之差，不可得时用上次的页距；页高不一致时只影响比例的线性度，
 * 拖动每一帧按当前位置重新求差值，不会累积偏差。
 */
internal data class ArticlePdfScrollGeometry(
    val positionPages: Float,
    val maxPositionPages: Float,
    val stridePx: Float,
) {
    val fraction: Float get() = (positionPages / maxPositionPages).coerceIn(0f, 1f)

    /** 阅读线所在页，从 1 起。 */
    fun currentPage(pageCount: Int): Int = (positionPages.toInt() + 1).coerceIn(1, pageCount.coerceAtLeast(1))

    /** 从当前位置滚到 [targetFraction] 需要的纵向像素，正数向后翻。 */
    fun scrollDeltaPx(targetFraction: Float): Float =
        (targetFraction.coerceIn(0f, 1f) * maxPositionPages - positionPages) * stridePx
}

/** 阅读线落在第 [page] 页（从 0 起）、页内比例 [contentY]（0 到 1），不随缩放与屏幕宽度变。 */
internal data class ArticlePdfScrollAnchor(val page: Int, val contentY: Float)

/** 还在第 1 页顶上时不必恢复。contentY 是阅读线在该页内的比例，0 到 1。 */
internal fun articlePdfAnchorWorthRestoring(anchor: ArticlePdfScrollAnchor): Boolean =
    anchor.page > 0 || anchor.contentY >= 0.02f

/**
 * 阅读器被拆掉时，可见页会从后面某一页直接变成第 1 页，页内位移往往还有一整段顶部内边距，
 * 看起来像「还在第 1 页中部」。这一下不能覆盖切换前的页码。
 * 自己滚回第 1 页会先经过相邻页，不会从更后面的页一帧跳到第 1 页。
 */
internal fun articlePdfNextAnchor(
    current: ArticlePdfScrollAnchor,
    sample: ArticlePdfScrollAnchor,
): ArticlePdfScrollAnchor = when {
    sample.page == 0 && current.page > 0 -> current
    !articlePdfAnchorWorthRestoring(sample) && articlePdfAnchorWorthRestoring(current) -> current
    else -> sample
}

/** 文档不足一屏或页距未知时返回 null（无从定位，也不显示滑块）。 */
internal fun articlePdfScrollGeometry(
    firstVisiblePage: Int,
    firstPageTopPx: Float,
    nextPageTopPx: Float?,
    fallbackStridePx: Float,
    pageCount: Int,
    viewportHeightPx: Int,
    topInsetPx: Int,
    bottomInsetPx: Int,
): ArticlePdfScrollGeometry? {
    if (pageCount <= 0 || viewportHeightPx <= 0) return null
    val stride = nextPageTopPx?.minus(firstPageTopPx)?.takeIf { it > 0f }
        ?: fallbackStridePx.takeIf { it > 0f }
        ?: return null
    val readablePx = (viewportHeightPx - topInsetPx - bottomInsetPx).coerceAtLeast(1)
    val maxPosition = pageCount - readablePx / stride
    if (maxPosition <= 0f) return null
    val position = firstVisiblePage + (topInsetPx - firstPageTopPx) / stride
    return ArticlePdfScrollGeometry(
        positionPages = position.coerceIn(0f, maxPosition),
        maxPositionPages = maxPosition,
        stridePx = stride,
    )
}
