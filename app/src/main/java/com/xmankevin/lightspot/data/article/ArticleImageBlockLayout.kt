package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.model.ArticleBlock

/**
 * 正文 [ImageBlock] 布局：HTML width/height 常为行内缩略图尺寸，解码后须以真实像素兜底宽高比。
 */
internal object ArticleImageBlockLayout {

    /** 低于此阈值的 HTML 宽高视为行内小图属性，不可信为块级展示比例。 */
    const val INLINE_HTML_MAX_DIMENSION_PX = 160

    fun htmlDimensionsLookInline(width: Int?, height: Int?): Boolean {
        if (width == null && height == null) return false
        val w = width ?: Int.MAX_VALUE
        val h = height ?: Int.MAX_VALUE
        return w <= INLINE_HTML_MAX_DIMENSION_PX && h <= INLINE_HTML_MAX_DIMENSION_PX
    }

    fun looksLikePngUrl(url: String): Boolean {
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        return path.endsWith(".png") || path.contains(".png!")
    }

    fun initialAspectRatio(block: ArticleBlock.ImageBlock, cachedRatio: Float?): Float {
        cachedRatio?.takeIf { it.isFinite() && it > 0f }?.let { return it }
        val png = looksLikePngUrl(block.url)
        val w = block.width
        val h = block.height
        if (!png && w != null && h != null && w > 0 && h > 0 && !htmlDimensionsLookInline(w, h)) {
            return w.toFloat() / h.toFloat()
        }
        if (png) return Float.NaN
        return 16f / 9f
    }

    /** HTML 已给出可信块级宽高时，首帧可跳过 crossfade，减少 IT 之家等懒加载图闪变。PNG 一律等解码。 */
    fun hasReliableHtmlAspectRatio(block: ArticleBlock.ImageBlock): Boolean {
        if (looksLikePngUrl(block.url)) return false
        val w = block.width
        val h = block.height
        if (w == null || h == null || w <= 0 || h <= 0) return false
        return !htmlDimensionsLookInline(w, h)
    }

    /**
     * 解码完成后计算应采用的宽高比；HTML 小尺寸或与解码差异大时以解码为准。
     */
    fun aspectRatioFromDecoded(
        block: ArticleBlock.ImageBlock,
        decodedWidth: Int,
        decodedHeight: Int,
    ): Float? {
        if (decodedWidth <= 0 || decodedHeight <= 0) return null
        val decodedRatio = decodedWidth.toFloat() / decodedHeight.toFloat()
        if (!decodedRatio.isFinite() || decodedRatio <= 0f) return null
        if (looksLikePngUrl(block.url)) return decodedRatio

        val w = block.width
        val h = block.height
        if (w == null && h == null) return decodedRatio
        if (htmlDimensionsLookInline(w, h)) return decodedRatio

        val htmlMax = maxOf(w ?: 0, h ?: 0)
        val decodedMax = maxOf(decodedWidth, decodedHeight)
        if (htmlMax > 0 && decodedMax >= htmlMax * 1.5f) return decodedRatio

        if (w != null && h != null && w > 0 && h > 0) {
            val htmlRatio = w.toFloat() / h.toFloat()
            if (htmlRatio.isFinite() && htmlRatio > 0f) {
                val drift = kotlin.math.abs(htmlRatio - decodedRatio) / htmlRatio
                if (drift > 0.25f) return decodedRatio
            }
        }
        return decodedRatio
    }

    /**
     * 解码后是否更新容器宽高比。
     * 只要与当前容器有可感知差异即更新，消除 Fit letterboxing
     *（原 8% 门控会在 16:9 HTML/回退下把常见扁图/竖图锁死出空边）。
     * 仅滤浮点噪声（~0.5%）。
     */
    fun shouldApplyDecodedAspectRatio(currentRatio: Float, candidateRatio: Float): Boolean {
        if (!candidateRatio.isFinite() || candidateRatio <= 0f) return false
        if (!currentRatio.isFinite() || currentRatio <= 0f) return true
        val drift = kotlin.math.abs(currentRatio - candidateRatio) / currentRatio.coerceAtLeast(0.01f)
        return drift >= 0.005f
    }

    /**
     * 透明 PNG 画布四周常有空 alpha。布局盒跟不透明内容，而不是 HTML/16:9 或整张画布。
     */
    fun opaqueContentBox(
        pixels: IntArray,
        width: Int,
        height: Int,
        minAlpha: Int = 8,
    ): IntArray? {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return null
        var minX = width
        var minY = height
        var maxX = -1
        var maxY = -1
        var i = 0
        for (y in 0 until height) {
            for (x in 0 until width) {
                val alpha = (pixels[i] ushr 24) and 0xFF
                if (alpha >= minAlpha) {
                    if (x < minX) minX = x
                    if (y < minY) minY = y
                    if (x > maxX) maxX = x
                    if (y > maxY) maxY = y
                }
                i++
            }
        }
        if (maxX < minX || maxY < minY) return null
        return intArrayOf(minX, minY, maxX - minX + 1, maxY - minY + 1)
    }

    fun aspectRatioFromOpaqueBox(box: IntArray?): Float? {
        if (box == null || box.size < 4) return null
        val w = box[2]
        val h = box[3]
        if (w <= 0 || h <= 0) return null
        val ratio = w.toFloat() / h.toFloat()
        return ratio.takeIf { it.isFinite() && it > 0f }
    }

    fun layoutSizeFromDecoded(
        canvasWidth: Int,
        canvasHeight: Int,
        opaqueWidth: Int,
        opaqueHeight: Int,
    ): Pair<Int, Int> {
        if (opaqueWidth in 1 until canvasWidth || opaqueHeight in 1 until canvasHeight) {
            return opaqueWidth to opaqueHeight
        }
        return canvasWidth to canvasHeight
    }

    /**
     * 抽样里接近全透明的像素达到 2% 才去掉投影。
     * 边缘抗锯齿（alpha 仍较高）不算，避免不透明 PNG 丢掉阴影。
     */
    fun hidesImageElevationForTransparentSamples(transparentSamples: Int, sampled: Int): Boolean {
        if (sampled <= 0 || transparentSamples <= 0) return false
        return transparentSamples.toLong() * 100L >= sampled.toLong() * 2L
    }

    fun hidesImageElevation(
        opaqueWidth: Int,
        opaqueHeight: Int,
        canvasWidth: Int,
        canvasHeight: Int,
    ): Boolean {
        if (canvasWidth <= 0 || canvasHeight <= 0 || opaqueWidth <= 0 || opaqueHeight <= 0) return false
        val canvas = canvasWidth.toLong() * canvasHeight.toLong()
        val opaque = opaqueWidth.toLong() * opaqueHeight.toLong()
        val outside = (canvas - opaque).coerceAtLeast(0L)
        return hidesImageElevationForTransparentSamples(outside.toInt(), canvas.toInt())
    }
}

/**
 * 透明画布里真正有像素的那一块。布局跟这块走，绘制时也只露出这块。
 * [hasTransparency] 为真时正文不再给这块图加投影，避免透明像素后面露出两层大小不同的阴影矩形。
 */
internal data class ArticleOpaqueCrop(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
    val canvasWidth: Int,
    val canvasHeight: Int,
    val hasTransparency: Boolean = false,
) {
    val isInset: Boolean
        get() = width in 1 until canvasWidth || height in 1 until canvasHeight || left > 0 || top > 0

    companion object {
        fun fromBox(box: IntArray?, canvasWidth: Int, canvasHeight: Int): ArticleOpaqueCrop? {
            if (box == null || box.size < 4 || canvasWidth <= 0 || canvasHeight <= 0) return null
            val crop = ArticleOpaqueCrop(box[0], box[1], box[2], box[3], canvasWidth, canvasHeight)
            if (crop.width <= 0 || crop.height <= 0) return null
            return crop.copy(hasTransparency = crop.isInset)
        }
    }
}
