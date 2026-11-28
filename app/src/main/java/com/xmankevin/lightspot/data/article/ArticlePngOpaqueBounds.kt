package com.xmankevin.lightspot.data.article

import android.graphics.Bitmap

/**
 * 从已解码 PNG 找出不透明像素外接框。失败时返回 null，调用方按整张画布排，避免图块高度变成 0。
 */
internal fun opaqueCropOf(bitmap: Bitmap): ArticleOpaqueCrop? {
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
        val bounds = if (width.toLong() * height <= 1_500_000L) {
            val pixels = IntArray(width * height)
            soft.getPixels(pixels, 0, width, 0, 0, width, height)
            boundsOf(pixels, width, height)
        } else {
            boundsByRow(soft)
        }
        if (ArticleImageBlockLayout.hidesImageElevationForTransparentSamples(
                bounds.transparentSamples,
                bounds.samples,
            )
        ) {
            ArticleOpaqueCrop(
                left = 0,
                top = 0,
                width = width,
                height = height,
                canvasWidth = width,
                canvasHeight = height,
                hasTransparency = true,
            )
        } else {
            null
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
