package com.xmankevin.lightspot.ui.article

import androidx.compose.foundation.lazy.LazyListState

/**
 * 正文是一整项，只装已挂载的块。转屏重挂载若退回初始预算，正文变短，深位被夹在这批末尾，
 * 每次转屏都落在同一个固定位置；所以重挂载沿用之前已挂载的块数。
 *
 * 只在主线程读写。键是横竖屏共用的那份列表状态，进程内有效。
 */
internal object ArticleMountedBlockCountStore {
    private class Entry(val link: String?, var count: Int)

    private val entries = java.util.WeakHashMap<LazyListState, Entry>()

    /** 只有转屏恢复（[restoreFloor] > 0）才沿用；新开或回顶仍从初始预算起步。 */
    fun recall(listState: LazyListState, link: String?, restoreFloor: Int): Int =
        if (restoreFloor <= 0) 0 else entries[listState]?.takeIf { it.link == link }?.count ?: 0

    fun record(listState: LazyListState, link: String?, count: Int) {
        val entry = entries[listState]
        if (entry == null || entry.link != link) {
            entries[listState] = Entry(link, count)
        } else {
            entry.count = count
        }
    }
}
