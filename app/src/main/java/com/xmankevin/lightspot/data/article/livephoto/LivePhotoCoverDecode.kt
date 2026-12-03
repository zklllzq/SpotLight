package com.xmankevin.lightspot.data.article.livephoto

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.xmankevin.lightspot.data.image.HdrImageDetector
import com.xmankevin.lightspot.data.image.HdrStillBitmapDecoder
import com.xmankevin.lightspot.data.media.LivePhotoDetector

/**
 * 实况封面解码（纯逻辑，无 Compose）：资讯正文 [com.xmankevin.lightspot.ui.article.LivePhotoStillHost]、
 * 全屏、验证页与 [LivePhotoSourceCache] 共用同一套「静图截取 → gainmap 优先解码 → 封顶采样」。
 *
 * 封面解码必须在 Default 线程、按显示宽度封顶；仅 gainmap 解码成功才写入 [LivePhotoCoverCache]，
 * SDR 回退禁止污染全局 HDR 路径。
 */
internal const val LiveCoverDefaultMaxWidthPx = 1440

internal fun liveCoverDecodeCapPx(requested: Int): Int =
    if (requested > 0) requested else LiveCoverDefaultMaxWidthPx

internal fun liveCoverStillBytes(bytes: ByteArray, mp4Offset: Int?): ByteArray {
    val jpeg = bytes.size >= 2 &&
        bytes[0] == 0xFF.toByte() &&
        bytes[1] == 0xD8.toByte()
    val stillLen = when {
        jpeg && mp4Offset != null && mp4Offset > 2 -> mp4Offset
        jpeg -> LivePhotoDetector.jpegStillEndExclusive(bytes) ?: bytes.size
        else -> bytes.size
    }
    return if (stillLen in 3 until bytes.size) bytes.copyOfRange(0, stillLen) else bytes
}

internal fun decodeLiveCover(
    bytes: ByteArray,
    mp4Offset: Int?,
    maxWidthPx: Int,
    sourceId: String? = null,
): Bitmap? {
    val cap = liveCoverDecodeCapPx(maxWidthPx)
    val cacheKey = sourceId?.let { LivePhotoCoverCache.key(it, cap) }
        ?: LivePhotoCoverCache.key(bytes, mp4Offset, cap)
    LivePhotoCoverCache.get(cacheKey)?.let { cached ->
        if (HdrImageDetector.hasGainmap(cached)) return cached
        // 旧版曾把 SDR 回退写入 LRU，会永久压掉 HDR；丢弃后强制 gainmap 解码
        LivePhotoCoverCache.remove(cacheKey)
    }
    // 小米实况的 gainmap 在整文件上才能被 BitmapFactory 读到；先按 MP4 偏移截断会变成普通静图。
    val fullHdr = HdrStillBitmapDecoder.decodePreservingGainmap(bytes, cap)
    if (fullHdr != null && HdrImageDetector.hasGainmap(fullHdr)) {
        LivePhotoCoverCache.put(cacheKey, fullHdr)
        return fullHdr
    }
    val still = liveCoverStillBytes(bytes, mp4Offset)
    if (still.size <= 2) return fullHdr
    val hdrDecoded = if (still === bytes) {
        fullHdr
    } else {
        if (fullHdr != null && !fullHdr.isRecycled) fullHdr.recycle()
        HdrStillBitmapDecoder.decodePreservingGainmap(still, cap)
    }
    if (hdrDecoded != null && HdrImageDetector.hasGainmap(hdrDecoded)) {
        LivePhotoCoverCache.put(cacheKey, hdrDecoded)
        return hdrDecoded
    }
    // 有像素但无 gainmap：可立刻展示，禁止写 CoverCache / 污染全局 HDR 路径
    if (hdrDecoded != null) return hdrDecoded
    return decodeSampledSoftwareBitmap(still, cap)
}

private fun decodeSampledSoftwareBitmap(still: ByteArray, cap: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(still, 0, still.size, bounds)
    val w = bounds.outWidth
    if (w <= 0) return null
    val opts = BitmapFactory.Options().apply {
        inPreferredConfig = Bitmap.Config.ARGB_8888
        if (w > cap) {
            var sample = 1
            while (w / sample > cap) sample *= 2
            inSampleSize = sample
        }
    }
    return BitmapFactory.decodeByteArray(still, 0, still.size, opts)
}
