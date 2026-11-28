package com.xmankevin.lightspot.util.image
import android.graphics.Bitmap
import android.graphics.Color

/** 抽样检测位图是否「实质空白」（全透明或近白），用于 SVG 光栅化/Coil 解码结果校验。 */
object BitmapContentAnalyzer {
    private const val SAMPLE_GRID = 8
    private const val MIN_ALPHA = 24
    private const val NEAR_WHITE = 250

    fun isEffectivelyBlank(bitmap: Bitmap): Boolean {
        if (bitmap.isRecycled) return true
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return true
        val stepX = (w / SAMPLE_GRID).coerceAtLeast(1)
        val stepY = (h / SAMPLE_GRID).coerceAtLeast(1)
        var contentPixels = 0
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val alpha = Color.alpha(bitmap.getPixel(x, y))
                if (alpha >= MIN_ALPHA) {
                    val r = Color.red(bitmap.getPixel(x, y))
                    val g = Color.green(bitmap.getPixel(x, y))
                    val b = Color.blue(bitmap.getPixel(x, y))
                    if (r < NEAR_WHITE || g < NEAR_WHITE || b < NEAR_WHITE) {
                        contentPixels++
                    }
                }
                x += stepX
            }
            y += stepY
        }
        return contentPixels == 0
    }

    /**
     * androidsvg / Coil 解码「外链 `<image>` 未加载」时常见的灰白棋盘占位图。
     * 仅用于拒绝明显占位，避免误伤正常高对比插图。
     */
    fun isLikelyCheckerboardPlaceholder(bitmap: Bitmap): Boolean {
        if (bitmap.isRecycled) return false
        val w = bitmap.width
        val h = bitmap.height
        if (w < 16 || h < 16) return false
        val stepX = (w / SAMPLE_GRID).coerceAtLeast(1)
        val stepY = (h / SAMPLE_GRID).coerceAtLeast(1)
        var nearWhite = 0
        var lightGray = 0
        var other = 0
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val px = bitmap.getPixel(x, y)
                if (Color.alpha(px) >= MIN_ALPHA) {
                    val r = Color.red(px)
                    val g = Color.green(px)
                    val b = Color.blue(px)
                    val avg = (r + g + b) / 3
                    when {
                        r >= 220 && g >= 220 && b >= 220 -> nearWhite++
                        avg in 160..219 -> lightGray++
                        else -> other++
                    }
                }
                x += stepX
            }
            y += stepY
        }
        val sampled = nearWhite + lightGray + other
        if (sampled == 0) return false
        return other == 0 && nearWhite > 0 && lightGray > 0 &&
            (nearWhite + lightGray).toFloat() / sampled >= 0.9f
    }
}
