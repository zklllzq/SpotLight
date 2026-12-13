package com.xmankevin.lightspot.ui.business

/** 只在文档变化时建一次前缀和。间距在 PDF 坐标系内，和页面一起缩放，末页后没有间距。 */
internal class ArticlePdfPageIndexStore(heights: List<Int>) {
    private val sums = LongArray(heights.size + 1)
    val count = heights.size

    init {
        heights.forEachIndexed { i, height ->
            require(height > 0)
            sums[i + 1] = sums[i] + height
        }
    }

    fun top(page: Int, gap: Float): Double = sums[page] + page * gap.toDouble()
    fun height(page: Int): Long = sums[page + 1] - sums[page]
    fun total(gap: Float): Double = sums.last() + (count - 1) * gap.toDouble()

    /** 页缝仍属于上一页；只有阅读线跨过下一页顶才切换页码。 */
    fun anchor(y: Double, gap: Float): ArticlePdfScrollAnchor {
        var low = 0
        var high = count
        while (low + 1 < high) {
            val mid = (low + high) ushr 1
            if (top(mid, gap) <= y) low = mid else high = mid
        }
        return ArticlePdfScrollAnchor(low, ((y - top(low, gap)) / height(low)).toFloat().coerceIn(0f, 1f))
    }
}

/** 页码和阅读记忆取自阅读线；滑块和拖动使用整个文档实际可滚动的像素长度。 */
internal data class ArticlePdfScrollGeometry(
    val anchor: ArticlePdfScrollAnchor,
    val positionPx: Double,
    val maxPositionPx: Double,
    val stridePx: Float,
    private val index: ArticlePdfPageIndexStore? = null,
    private val gap: Float = 0f,
    private val zoom: Float = 1f,
) {
    val fraction: Float get() = (positionPx / maxPositionPx).toFloat().coerceIn(0f, 1f)

    /** 短末页无法滚到阅读线时，到底仍明确显示最后一页，不改变真实阅读锚点。 */
    fun currentPage(pageCount: Int): Int =
        if (maxPositionPx - positionPx < 1.0 && positionPx > 0.0) pageCount
        else (anchor.page + 1).coerceIn(1, pageCount.coerceAtLeast(1))

    /** 从当前位置滚到 [targetFraction] 需要的纵向像素，正数向后翻。 */
    fun scrollDeltaPx(targetFraction: Float): Float =
        (targetFraction.coerceIn(0f, 1f) * maxPositionPx - positionPx).toFloat()

    fun deltaToAnchor(target: ArticlePdfScrollAnchor): Float {
        val ratio = target.contentY.coerceIn(0f, 1f).toDouble()
        val offset = if (index != null) {
            val page = target.page.coerceIn(0, index.count - 1)
            (index.top(page, gap) + ratio * index.height(page)) * zoom
        } else (target.page + ratio) * stridePx
        return (offset.coerceIn(0.0, maxPositionPx) - positionPx).toFloat()
    }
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
    index: ArticlePdfPageIndexStore? = null,
    zoom: Float = 1f,
    gap: Float = 0f,
): ArticlePdfScrollGeometry? {
    if (firstVisiblePage !in 0 until pageCount || viewportHeightPx <= 0 || !firstPageTopPx.isFinite()) return null
    val readablePx = (viewportHeightPx - topInsetPx - bottomInsetPx).coerceAtLeast(1)
    if (index != null && index.count == pageCount) {
        if (zoom <= 0f || !zoom.isFinite()) return null
        val max = index.total(gap) * zoom - readablePx
        if (max <= 0) return null
        val y = (index.top(firstVisiblePage, gap) * zoom + topInsetPx - firstPageTopPx).coerceIn(0.0, max)
        return ArticlePdfScrollGeometry(
            index.anchor(y / zoom, gap), y, max, index.height(firstVisiblePage) * zoom, index, gap, zoom,
        )
    }
    // 原件的尺寸尚未返回时才使用可见页估计。生成的译本随页码映射携带精确页高。
    val stride = nextPageTopPx?.minus(firstPageTopPx)?.takeIf { it > 0f }
        ?: fallbackStridePx.takeIf { it > 0f }
        ?: return null
    val max = pageCount * stride.toDouble() - readablePx
    if (max <= 0.0) return null
    val y = (firstVisiblePage * stride.toDouble() + topInsetPx - firstPageTopPx).coerceIn(0.0, max)
    val position = y / stride
    return ArticlePdfScrollGeometry(
        anchor = ArticlePdfScrollAnchor(position.toInt(), (position % 1).toFloat()),
        positionPx = y,
        maxPositionPx = max,
        stridePx = stride,
    )
}
