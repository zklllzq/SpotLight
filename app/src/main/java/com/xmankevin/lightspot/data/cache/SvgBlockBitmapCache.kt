package com.xmankevin.lightspot.data.cache

import android.graphics.Bitmap

/**
 * SVG 正文块光栅位图的进程内 LRU 缓存。
 * LazyColumn 滚出视口后 composable 会 dispose，此缓存避免重复 IO/光栅化与 loading 闪烁。
 */
object SvgBlockBitmapCache {
    private const val MAX_ENTRIES = 32

    private val cache = object : LinkedHashMap<String, Bitmap>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean =
            size > MAX_ENTRIES
    }

    fun memoryKey(link: String, blockIndex: Int, targetWidthPx: Int): String =
        "${link}#${blockIndex}#w$targetWidthPx"

    @Synchronized
    fun get(key: String): Bitmap? {
        val bmp = cache[key] ?: return null
        if (bmp.isRecycled) {
            cache.remove(key)
            return null
        }
        return bmp
    }

    @Synchronized
    fun put(key: String, bitmap: Bitmap) {
        if (bitmap.isRecycled) return
        cache[key] = bitmap
    }

    @Synchronized
    fun removeForLink(link: String) {
        val prefix = "$link#"
        cache.keys.filter { it.startsWith(prefix) }.forEach { cache.remove(it) }
    }

    /** 移除某正文块全部宽度的内存缓存（旋转/折叠导致 pane 宽度变化时调用）。 */
    @Synchronized
    fun removeBlock(link: String, blockIndex: Int) {
        val prefix = "${link}#${blockIndex}#"
        cache.keys.filter { it.startsWith(prefix) }.forEach { cache.remove(it) }
    }
}
