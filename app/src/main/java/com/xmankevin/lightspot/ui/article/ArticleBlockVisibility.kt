package com.xmankevin.lightspot.ui.article

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import kotlin.math.max
import kotlin.math.min

/** 列表项至少 [ARTICLE_BLOCK_VISIBILITY_PAUSE_THRESHOLD] % 可见时视为在视口内（与视频块 pause 一致）。
 *  阈值 0.1%：GIF 仅在几乎完全滚出视口才暂停，避免滚动到部分可见时 blockVisible 切换触发 recompose 导致 GIF 重新播放闪。 */
const val ARTICLE_BLOCK_VISIBILITY_PAUSE_THRESHOLD = 0.1f

/** 正文跨段落选区文档在 LazyColumn 中的稳定 key（与 Lazy item key 一致）。 */
internal const val ArticleBodyDocumentItemKey = "article_body_document"

/** 判定 [blockId] 对应 Lazy 项是否仍处于可视区。不在 visibleItemsInfo 中即不可见。 */
fun isArticleBlockRoughlyVisible(listState: LazyListState, blockId: String): Boolean {
    val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == blockId }
        ?: return false
    val vStart = listState.layoutInfo.viewportStartOffset
    val vEnd = listState.layoutInfo.viewportEndOffset
    val itemStart = info.offset
    val itemEnd = info.offset + info.size
    val visiblePx = (min(itemEnd, vEnd) - max(itemStart, vStart)).coerceAtLeast(0)
    return info.size == 0 || visiblePx * 100f / info.size >= ARTICLE_BLOCK_VISIBILITY_PAUSE_THRESHOLD
}

/**
 * 按窗口相交判断可见性。正文块嵌在跨段落选区文档（非整列 Lazy item）时，
 * [isArticleBlockRoughlyVisible] 找不到 [blockId] 对应项，须走本 Modifier。
 * 仅在可见布尔变化时回调，避免滚动期每帧写 Snapshot。
 */
@Composable
fun Modifier.articleBlockViewportVisibility(
    enabled: Boolean = true,
    thresholdPercent: Float = ARTICLE_BLOCK_VISIBILITY_PAUSE_THRESHOLD,
    onVisibleChange: (Boolean) -> Unit,
): Modifier {
    if (!enabled) return this
    val view = LocalView.current
    val lastVisible = remember { booleanArrayOf(true) }
    return onGloballyPositioned { coords ->
        if (!coords.isAttached) return@onGloballyPositioned
        val b = coords.boundsInWindow()
        val loc = IntArray(2)
        // 与 boundsInWindow 同一套窗口坐标。屏幕坐标会叠上状态栏/窗口偏移，右栏图会被判出视口。
        view.getLocationInWindow(loc)
        val viewTop = loc[1].toFloat()
        val viewBottom = viewTop + view.height
        val visiblePx = (minOf(b.bottom, viewBottom) - maxOf(b.top, viewTop)).coerceAtLeast(0f)
        val now = b.height <= 0f || visiblePx * 100f / b.height >= thresholdPercent
        if (now != lastVisible[0]) {
            lastVisible[0] = now
            onVisibleChange(now)
        }
    }
}

/**
 * 块级图嵌在整篇选区文档里，Lazy 不会按张卸载。
 * [near] = 视口上下各扩一屏；[inViewport] = 与视口相交。
 * 高度还没测出来时两者都是 false，避免 34 张一起抢解码。
 */
internal fun articleImageViewportBand(
    blockTop: Float,
    blockBottom: Float,
    viewTop: Float,
    viewBottom: Float,
): Pair<Boolean, Boolean> {
    val blockHeight = blockBottom - blockTop
    if (blockHeight <= 0f) return false to false
    val viewHeight = (viewBottom - viewTop).coerceAtLeast(1f)
    val inViewport = (min(blockBottom, viewBottom) - max(blockTop, viewTop)) > 0f
    val near = blockBottom > viewTop - viewHeight && blockTop < viewBottom + viewHeight
    return near to inViewport
}

/**
 * 只在 near / 视口相交发生变化时回调，滚动期不每帧写 Snapshot。
 * [initialNear] / [initialInViewport] 须与调用方状态的起步值一致，否则首个布局回调判不出变化。
 */
@Composable
internal fun Modifier.articleBlockViewportBand(
    initialNear: Boolean = false,
    initialInViewport: Boolean = false,
    suspended: () -> Boolean = { false },
    onBandChange: (near: Boolean, inViewport: Boolean) -> Unit,
): Modifier {
    val view = LocalView.current
    val lastNear = remember { booleanArrayOf(initialNear) }
    val lastInViewport = remember { booleanArrayOf(initialInViewport) }
    return onGloballyPositioned { coords ->
        if (!coords.isAttached || suspended()) return@onGloballyPositioned
        val b = coords.boundsInWindow()
        val loc = IntArray(2)
        view.getLocationInWindow(loc)
        val viewTop = loc[1].toFloat()
        val viewBottom = viewTop + view.height
        val (near, inViewport) = articleImageViewportBand(b.top, b.bottom, viewTop, viewBottom)
        if (near != lastNear[0] || inViewport != lastInViewport[0]) {
            lastNear[0] = near
            lastInViewport[0] = inViewport
            onBandChange(near, inViewport)
        }
    }
}
