package com.xmankevin.lightspot.ui.article

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced

/**
 * 正文整项内每个块的布局坐标，用来把阅读位置记成「第几块 + 块内比例」。
 *
 * 横竖屏栏宽不同：文字变宽会变矮，图片变宽会变高，整项高度的同一比例在两个方向上对应的不是同一段内容；
 * 只有按块记，转屏后才能落回同一段。
 *
 * 只在主线程读写，坐标只在放置回调里登记，不写 Compose 状态。键是横竖屏共用的那份列表状态。
 */
internal object ArticleBodyBlockAnchorStore {
    private class Entry(val link: String?) {
        var body: LayoutCoordinates? = null
        var blocks: Array<LayoutCoordinates?> = emptyArray()
    }

    private val entries = java.util.WeakHashMap<LazyListState, Entry>()

    private fun entry(listState: LazyListState, link: String?): Entry {
        val existing = entries[listState]
        if (existing != null && existing.link == link) return existing
        return Entry(link).also { entries[listState] = it }
    }

    fun bodyPlaced(listState: LazyListState, link: String?, coords: LayoutCoordinates) {
        entry(listState, link).body = coords
    }

    fun blockPlaced(listState: LazyListState, link: String?, index: Int, coords: LayoutCoordinates) {
        val e = entry(listState, link)
        if (index >= e.blocks.size) e.blocks = e.blocks.copyOf(index + 1)
        e.blocks[index] = coords
    }

    /** [index] 块顶在正文整项内的 y 与块高；块未挂上或已卸下返回 null。 */
    private fun Entry.span(index: Int): Pair<Float, Int>? {
        val body = body?.takeIf { it.isAttached } ?: return null
        val block = blocks.getOrNull(index)?.takeIf { it.isAttached } ?: return null
        return body.localPositionOf(block, Offset.Zero).y to block.size.height
    }

    /** 正文内 [y] 处是第几块、块内比例；没有可用坐标返回 null。 */
    fun anchorAt(listState: LazyListState, link: String?, y: Int): Pair<Int, Float>? {
        val e = entries[listState]?.takeIf { it.link == link } ?: return null
        var found: Pair<Int, Float>? = null
        for (i in e.blocks.indices) {
            val (top, height) = e.span(i) ?: continue
            if (top > y) break
            found = i to if (height > 0) ((y - top) / height).coerceIn(0f, 1f) else 0f
        }
        return found
    }

    /** [blockIndex] 块内 [fraction] 处在正文整项内的 y；该块尚未放置返回 null。 */
    fun offsetOf(listState: LazyListState, link: String?, blockIndex: Int, fraction: Float): Int? {
        val e = entries[listState]?.takeIf { it.link == link } ?: return null
        val (top, height) = e.span(blockIndex) ?: return null
        return (top + fraction * height).toInt()
    }
}

internal fun Modifier.articleBodyAnchorBody(listState: LazyListState, link: String?): Modifier =
    onPlaced { ArticleBodyBlockAnchorStore.bodyPlaced(listState, link, it) }

internal fun Modifier.articleBodyAnchorBlock(listState: LazyListState, link: String?, index: Int): Modifier =
    onPlaced { ArticleBodyBlockAnchorStore.blockPlaced(listState, link, index, it) }
