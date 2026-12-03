package com.xmankevin.lightspot.data.article

import android.graphics.Bitmap
import java.util.concurrent.ConcurrentHashMap

/** 正文 PNG 解码后的不透明区域。键用 Coil 实际请求的 URL，也回写文章块原 URL。 */
internal object ArticleOpaqueCropCache {
    private const val MaxBitmaps = 12

    private val map = ConcurrentHashMap<String, ArticleOpaqueCrop>()

    /** 裁好的图可能正画在屏幕上，也可能同时挂在请求 URL 和原 URL 下；淘汰只移出，不回收。 */
    private val bitmaps = object : LinkedHashMap<String, Bitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean =
            size > MaxBitmaps
    }

    fun get(url: String): ArticleOpaqueCrop? = map[url]

    fun set(url: String, crop: ArticleOpaqueCrop) {
        if (url.isBlank()) return
        map[url] = crop
    }

    /** 用请求 URL 取到结果后回写文章块原 URL，投影判断和裁切用同一份。 */
    fun adopt(fetchUrl: String, blockUrl: String): ArticleOpaqueCrop? {
        val found = get(fetchUrl) ?: get(blockUrl) ?: return null
        if (blockUrl.isNotBlank()) set(blockUrl, found)
        bitmap(fetchUrl)?.let { putBitmap(blockUrl, it) }
        return found
    }

    fun bitmap(url: String): Bitmap? = synchronized(bitmaps) { bitmaps[url] }?.takeIf { !it.isRecycled }

    fun putBitmap(url: String, bitmap: Bitmap) {
        if (url.isBlank() || bitmap.isRecycled) return
        synchronized(bitmaps) { bitmaps[url] = bitmap }
    }
}
