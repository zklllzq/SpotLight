package com.xmankevin.lightspot.data.article

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.toBitmap
import com.xmankevin.lightspot.data.image.ArticleImageCacheKeys
import java.util.concurrent.ConcurrentHashMap

/**
 * 全屏看图首帧种图：正文 / 表内 / 实况验证同一规则。
 *
 * 正文图像素在 Coil **preview** 键；全屏旧逻辑只 peek HD / full → miss →
 * 黑遮罩先盖住、异步解码后才出图（表内/实况因 HD 已种或更快命中而不显）。
 *
 * 打开前同步按 HD → Coil memory(full/preview) 取首帧，供全屏 overlay 首帧 `peek` 命中，实现无缝 hero。
 * Coil 来的是栏宽预览、硬件位图复制还会丢增益图，只放本对象的种图槽，不写 HD 缓存：
 * HD 缓存的读者（正文 HDR、全屏终图）都把命中当原图。
 */
object ArticleFullscreenImageSeed {

    /** [isFinal] 为 false 时只是首帧占位，全屏仍须解码原图替换。 */
    data class Seed(val bitmap: Bitmap, val isFinal: Boolean)

    private const val MAX_PREVIEW_SEEDS = 4

    private val previewSeeds = object : LinkedHashMap<String, Bitmap>(MAX_PREVIEW_SEEDS, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean =
            size > MAX_PREVIEW_SEEDS
    }

    /** Coil `full` 键也有正文预缓存写的屏宽图；只有全屏原图解码写进去的才算原图。 */
    private val originalDecodedSizes = ConcurrentHashMap<String, Long>()

    private fun sizeKey(bitmap: Bitmap): Long = (bitmap.width.toLong() shl 32) or bitmap.height.toLong()

    /** 全屏原图解码成功后调用：此后 Coil `full` 键里同尺寸的软件位图可直接当终图，重开不再排队重解。 */
    fun markOriginalDecoded(url: String, original: Bitmap) {
        originalDecodedSizes[url] = sizeKey(original)
        synchronized(previewSeeds) { previewSeeds.remove(url) }
    }

    private fun peekDecodedOriginal(context: Context, url: String): Bitmap? {
        val expected = originalDecodedSizes[url] ?: return null
        val cache = SingletonImageLoader.get(context).memoryCache ?: return null
        val image = cache.get(MemoryCache.Key(ArticleImageCacheKeys.full(url)))?.image ?: return null
        val bmp = runCatching { image.toBitmap() }.getOrNull() ?: return null
        if (bmp.isRecycled || sizeKey(bmp) != expected) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bmp.config == Bitmap.Config.HARDWARE) return null
        return bmp
    }

    /**
     * @param layoutWidthPx 点击时组件布局宽（session.sourcePaneWidthPx / bounds.width），
     *   用于命中正文 [ArticleImageCacheKeys.preview] 分桶键。
     * @return HD 或全屏解过的原图为终图；正文预览为占位；都未命中返回 null（仍禁止进场拉黑遮罩）。
     */
    fun warmSeed(
        context: Context,
        url: String,
        layoutWidthPx: Int = 0,
    ): Seed? {
        peekArticleImageHdBitmap(url)?.takeIf { !it.isRecycled }?.let { return Seed(it, isFinal = true) }
        peekDecodedOriginal(context, url)?.let { return Seed(it, isFinal = true) }
        synchronized(previewSeeds) {
            previewSeeds[url]?.takeIf { !it.isRecycled }?.let { return Seed(it, isFinal = false) }
        }
        val fromCoil = peekCoilMemoryBitmap(context, url, layoutWidthPx) ?: return null
        synchronized(previewSeeds) { previewSeeds[url] = fromCoil }
        return Seed(fromCoil, isFinal = false)
    }

    private fun peekCoilMemoryBitmap(
        context: Context,
        url: String,
        layoutWidthPx: Int = 0,
    ): Bitmap? {
        val keys = LinkedHashSet<String>()
        keys.add(ArticleImageCacheKeys.full(url))
        val bucket = ArticleImageCacheKeys.PreviewKeyBucketSize
        val screenPx = context.resources.displayMetrics.widthPixels
        val anchors = intArrayOf(layoutWidthPx, screenPx, (screenPx - bucket * 4).coerceAtLeast(1))
        for (anchor in anchors) {
            if (anchor <= 0) continue
            val base = (anchor.coerceAtLeast(1) / bucket) * bucket
            for (step in -2..2) {
                keys.add(ArticleImageCacheKeys.preview(url, (base + step * bucket).coerceAtLeast(1)))
            }
        }
        return peekCoilMemory(context, keys)
    }

    private fun peekCoilMemory(context: Context, keys: Collection<String>): Bitmap? {
        val cache = SingletonImageLoader.get(context).memoryCache ?: return null
        for (key in keys) {
            val image = cache.get(MemoryCache.Key(key))?.image ?: continue
            val bmp = runCatching { image.toBitmap() }.getOrNull() ?: continue
            val software = ensureSoftwareBitmap(bmp) ?: continue
            if (!software.isRecycled) return software
        }
        return null
    }

    private fun ensureSoftwareBitmap(source: Bitmap): Bitmap? {
        if (source.isRecycled) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && source.config == Bitmap.Config.HARDWARE) {
            val copy = runCatching { source.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
            return copy?.takeIf { !it.isRecycled }
        }
        return source
    }
}
