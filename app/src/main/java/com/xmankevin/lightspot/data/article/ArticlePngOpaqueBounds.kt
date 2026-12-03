package com.xmankevin.lightspot.data.article

import android.graphics.Bitmap

/** 不透明区域；有透明留边时附带裁好的实图（调用方缓存，不回收）。 */
internal data class ArticleOpaqueCropResult(val crop: ArticleOpaqueCrop, val piece: Bitmap?)

/**
 * 从已解码 PNG 找出不透明像素外接框，整图像素只读一遍，须在后台线程调用。
 * 失败时返回 null，调用方按整张画布排，避免图块高度变成 0。
 */
internal fun opaqueCropOf(bitmap: Bitmap): ArticleOpaqueCropResult? {
    if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return null
    if (!bitmap.hasAlpha()) return null
    val soft = if (bitmap.config == Bitmap.Config.HARDWARE) {
        runCatching { bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull() ?: return null
    } else {
        bitmap
    }
    return try {
        val width = soft.width
        val height = soft.height
        val pixels = if (width.toLong() * height <= 1_500_000L) {
            IntArray(width * height).also { soft.getPixels(it, 0, width, 0, 0, width, height) }
        } else {
            null
        }
        val bounds = if (pixels != null) boundsOf(pixels, width, height) else boundsByRow(soft)
        val tight = pixels?.let {
            ArticleImageBlockLayout.opaqueContentBox(it, width, height)
                ?: ArticleImageBlockLayout.contentBoxIgnoringCornerColor(it, width, height)
        }
        val padded = tight != null && (tight[2] < width || tight[3] < height)
        val transparent = padded || ArticleImageBlockLayout.hidesImageElevationForTransparentSamples(
            bounds.transparentSamples,
            bounds.samples,
        )
        when {
            !transparent -> null
            padded -> ArticleOpaqueCropResult(
                crop = ArticleOpaqueCrop(
                    left = tight[0],
                    top = tight[1],
                    width = tight[2],
                    height = tight[3],
                    canvasWidth = width,
                    canvasHeight = height,
                    hasTransparency = true,
                ),
                piece = runCatching { Bitmap.createBitmap(soft, tight[0], tight[1], tight[2], tight[3]) }.getOrNull(),
            )
            else -> ArticleOpaqueCropResult(
                crop = ArticleOpaqueCrop(
                    left = 0,
                    top = 0,
                    width = width,
                    height = height,
                    canvasWidth = width,
                    canvasHeight = height,
                    hasTransparency = true,
                ),
                piece = null,
            )
        }
    } catch (_: Throwable) {
        null
    } finally {
        if (soft !== bitmap && !soft.isRecycled) soft.recycle()
    }
}

private class PixelBounds {
    var samples: Int = 0
    var transparentSamples: Int = 0

    fun hit(alpha: Int) {
        samples++
        if (alpha < 16) transparentSamples++
    }
}

private fun boundsOf(pixels: IntArray, width: Int, height: Int): PixelBounds {
    val bounds = PixelBounds()
    val step = if (width.toLong() * height > 250_000L) 4 else 1
    var y = 0
    while (y < height) {
        var x = 0
        var i = y * width
        while (x < width) {
            bounds.hit((pixels[i] ushr 24) and 0xFF)
            x += step
            i += step
        }
        y += step
    }
    return bounds
}

private fun boundsByRow(bitmap: Bitmap): PixelBounds {
    val bounds = PixelBounds()
    val step = if (bitmap.width.toLong() * bitmap.height > 250_000L) 4 else 1
    val row = IntArray(bitmap.width)
    var y = 0
    while (y < bitmap.height) {
        bitmap.getPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
        var x = 0
        while (x < bitmap.width) {
            bounds.hit((row[x] ushr 24) and 0xFF)
            x += step
        }
        y += step
    }
    return bounds
}
