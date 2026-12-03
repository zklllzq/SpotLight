package com.xmankevin.lightspot.data.article.livephoto

import android.graphics.Bitmap
import android.util.LruCache

/**
 * 实况封面进程级 LRU。Lazy 划走卸载宿主后再划回必须立刻命中，
 * 禁止每次从 `cover = null` 空白再解一次 HEIC/JPEG。
 * 资讯正文、全屏、验证页共用 [decodeLiveCover]。
 *
 * **gainmap 升级记忆**：HDR 门控开启时宿主会对无 gainmap 的封面重解一次「升级」。
 * 该「已尝试且确无 gainmap」的事实必须记在本缓存层（与封面同生命周期），
 * 不得只存在宿主 Composable 的 remember 里 —— 否则 Lazy 划出划回即重置，
 * 每次划回都重解一遍全尺寸原图（HARDWARE→软件回读占 RenderThread + GC 抖动）。
 */
internal object LivePhotoCoverCache {
    private const val MaxSizeKb = 24 * 1024
    private const val MaxExhaustedKeys = 512

    private val lru = object : LruCache<String, Bitmap>(MaxSizeKb) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.byteCount / 1024).coerceAtLeast(1)
    }

    /**
     * coverKey → 升级解码已跑过且结果无 gainmap。
     * 用纯 JVM 有界 LRU（不用 `android.util.LruCache`），使 JVM 单测能直接验证记忆语义。
     */
    private val gainmapExhausted = object : LinkedHashMap<String, Boolean>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>): Boolean =
            size > MaxExhaustedKeys
    }

    fun key(sourceId: String, capPx: Int): String = "src:$sourceId#$capPx"

    fun key(bytes: ByteArray, mp4Offset: Int?, capPx: Int): String {
        var h = bytes.size.toLong()
        h = h * 31 + (mp4Offset ?: -1).toLong()
        if (bytes.isNotEmpty()) {
            h = h * 31 + (bytes[0].toInt() and 0xff)
            h = h * 31 + (bytes[bytes.lastIndex].toInt() and 0xff)
            h = h * 31 + (bytes[bytes.size / 2].toInt() and 0xff)
        }
        return "bytes:$h#$capPx"
    }

    /** 有没有 gainmap 只看源图，与解码宽度无关；转屏换宽度不得让升级结论失效。 */
    private fun upgradeKey(key: String): String = key.substringBeforeLast('#')

    @Synchronized
    fun get(key: String): Bitmap? {
        val cached = lru.get(key) ?: return null
        if (cached.isRecycled) {
            lru.remove(key)
            return null
        }
        return cached
    }

    @Synchronized
    fun put(key: String, bitmap: Bitmap) {
        if (bitmap.isRecycled) return
        lru.put(key, bitmap)
        // 只有带 gainmap 的封面会写入本 LRU；拿到即说明升级成功，清掉旧的「无 gainmap」结论
        gainmapExhausted.remove(upgradeKey(key))
    }

    /** [remove] 仅为强制重解清像素；升级结论由 [markGainmapExhausted] 单独管理，不在此清除。 */
    @Synchronized
    fun remove(key: String) {
        lru.remove(key)
    }

    /** 升级解码已跑过且确无 gainmap：同 key 不再重解，直接沿用现有 SDR 像素。 */
    @Synchronized
    fun markGainmapExhausted(key: String) {
        gainmapExhausted[upgradeKey(key)] = true
    }

    @Synchronized
    fun isGainmapExhausted(key: String): Boolean = gainmapExhausted[upgradeKey(key)] == true
}
