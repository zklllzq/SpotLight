package com.xmankevin.lightspot.data.article

import android.graphics.Bitmap

/**
 * 正文图 HD 位图 LRU（url → 已解码软件/硬件位图），正文块、表内图、实况封面、全屏画廊共用。
 * 纯 Bitmap 缓存，无 Compose 依赖；全屏查看优先复用，避免重复 2048 Coil 解码。
 */
object ImageBlockHdBitmapCache {
    private const val MAX_ENTRIES = 24

    private val cache = object : LinkedHashMap<String, Bitmap>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean =
            size > MAX_ENTRIES
    }

    @Synchronized
    fun get(url: String): Bitmap? {
        val bmp = cache[url] ?: return null
        if (bmp.isRecycled) {
            cache.remove(url)
            return null
        }
        return bmp
    }

    @Synchronized
    fun put(url: String, bitmap: Bitmap) {
        if (bitmap.isRecycled) return
        cache[url] = bitmap
    }

    @Synchronized
    fun remove(url: String) {
        cache.remove(url)
    }
}

/** 全屏查看优先复用正文已解码 HD 位图，避免重复 2048 Coil 解码。 */
fun peekArticleImageHdBitmap(url: String): Bitmap? =
    ImageBlockHdBitmapCache.get(url)

/** 1.4.7.09：HDR 验证页面等本地 asset 预解码入口，避免全屏画廊翻页异步解码 loading。 */
fun putArticleImageHdBitmap(url: String, bitmap: Bitmap) {
    ImageBlockHdBitmapCache.put(url, bitmap)
}
