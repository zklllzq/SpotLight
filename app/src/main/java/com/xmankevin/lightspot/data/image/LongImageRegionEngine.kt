package com.xmankevin.lightspot.data.image

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import com.xmankevin.lightspot.util.perf.PerfTrace

/**
 * 从原图字节按栏宽分块解码。失败时不返回被缩小过的整图。
 */
object LongImageRegionEngine {
    data class Bounds(val width: Int, val height: Int)
    data class Decoded(val tiles: List<Bitmap>, val sourceWidth: Int, val sourceHeight: Int)

    fun bounds(bytes: ByteArray): Bounds? {
        if (bytes.isEmpty()) return null
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        if (options.outWidth <= 0 || options.outHeight <= 0) return null
        return Bounds(options.outWidth, options.outHeight)
    }

    fun bounds(input: java.io.InputStream): Bounds? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeStream(input, null, options)
        if (options.outWidth <= 0 || options.outHeight <= 0) return null
        return Bounds(options.outWidth, options.outHeight)
    }

    fun decode(bytes: ByteArray, paneWidthPx: Int): Decoded? = PerfTrace.asyncSection("LongImageRegionEngine.decode") {
        val source = bounds(bytes) ?: return null
        if (!LongImageTilePolicy.isSuperLong(source.width, source.height)) return null
        val sample = LongImageTilePolicy.inSampleSize(source.width, source.height, paneWidthPx)
        val rects = LongImageTilePolicy.sourceTiles(source.width, source.height, sample)
        if (rects.isEmpty()) return null
        val region = openRegion(bytes) ?: return null
        val tiles = ArrayList<Bitmap>(rects.size)
        try {
            for (rect in rects) {
                val options = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val tile = region.decodeRegion(
                    Rect(rect.left, rect.top, rect.right, rect.bottom),
                    options,
                )
                if (tile == null) {
                    tiles.forEach { if (!it.isRecycled) it.recycle() }
                    return null
                }
                tiles.add(tile)
            }
        } catch (oom: OutOfMemoryError) {
            tiles.forEach { if (!it.isRecycled) it.recycle() }
            return null
        } finally {
            region.recycle()
        }
        if (tiles.isEmpty()) return null
        Decoded(tiles, source.width, source.height)
    }

    @Suppress("DEPRECATION")
    private fun openRegion(bytes: ByteArray): BitmapRegionDecoder? =
        runCatching { BitmapRegionDecoder.newInstance(bytes, 0, bytes.size, false) }.getOrNull()
}
