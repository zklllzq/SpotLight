package com.xmankevin.lightspot.ui.article

import android.graphics.Bitmap
import java.util.concurrent.ConcurrentHashMap

/** 同一地址只留一份分块，不按像素宽度再开键。 */
internal object LongImageTileCache {
    private const val MaxEntries = 2
    private val tiles = LinkedHashMap<String, List<Bitmap>>(MaxEntries, 0.75f, true)
    private val claimed = ConcurrentHashMap.newKeySet<String>()
    private val longUrls = ConcurrentHashMap.newKeySet<String>()

    fun peek(url: String): List<Bitmap>? = synchronized(tiles) {
        tiles[url]?.takeIf { bitmaps -> bitmaps.all { !it.isRecycled } }
    }

    fun put(url: String, bitmaps: List<Bitmap>) {
        synchronized(tiles) {
            tiles[url] = bitmaps
            while (tiles.size > MaxEntries) {
                val eldest = tiles.entries.first()
                tiles.remove(eldest.key)
                eldest.value.forEach { bitmap ->
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            }
        }
    }

    fun claim(url: String): Boolean = claimed.add(url)

    fun release(url: String) {
        claimed.remove(url)
    }

    fun isLong(url: String): Boolean = url in longUrls

    fun markLong(url: String) {
        longUrls.add(url)
    }

    private val shortUrls = ConcurrentHashMap.newKeySet<String>()

    fun isKnownShort(url: String): Boolean = url in shortUrls

    fun markShort(url: String) {
        shortUrls.add(url)
    }
}
