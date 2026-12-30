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
        val path = block.url.substringBefore('?').substringBefore('#')
        if (path.endsWith(".svg", ignoreCase = true)) return Float.NaN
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

    /**
     * 画布四角是同一底色、图案缩在一角时，布局跟图案走。
     * 底色铺满整张画布时不裁，避免把正常配图的白边裁掉。
     * 角是透明的就没有底色可比：透明像素的 RGB 是黑色，按颜色比会把黑字黑线全当成底色裁掉。
     */
    fun contentBoxIgnoringCornerColor(
        pixels: IntArray,
        width: Int,
        height: Int,
        colorDistance: Int = 28,
    ): IntArray? {
        val alphaBox = opaqueContentBox(pixels, width, height) ?: return null
        if (alphaBox[2] < width || alphaBox[3] < height) return alphaBox
        if (width < 2 || height < 2 || pixels.isEmpty()) return null
        val corner = pixels[0]
        if (((corner ushr 24) and 0xFF) < 8) return null
        var minX = width
        var minY = height
        var maxX = -1
        var maxY = -1
        var i = 0
        for (y in 0 until height) {
            for (x in 0 until width) {
                val pixel = pixels[i]
                val alpha = (pixel ushr 24) and 0xFF
                if (alpha >= 8 && colorDistance(pixel, corner) >= colorDistance) {
                    if (x < minX) minX = x
                    if (y < minY) minY = y
                    if (x > maxX) maxX = x
                    if (y > maxY) maxY = y
                }
                i++
            }
        }
        if (maxX < minX || maxY < minY) return null
        val boxW = maxX - minX + 1
        val boxH = maxY - minY + 1
        if (boxW >= width && boxH >= height) return null
        return intArrayOf(minX, minY, boxW, boxH)
    }

    private fun colorDistance(a: Int, b: Int): Int {
        val dr = ((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)
        val dg = ((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)
        val db = (a and 0xFF) - (b and 0xFF)
        return kotlin.math.abs(dr) + kotlin.math.abs(dg) + kotlin.math.abs(db)
    }

    /** CDN 用 `w=` 指定的是成图宽度。大于小图标阈值时按栏宽排，不按这个缩略宽度排。 */
    fun declaredContentWidthPx(url: String): Int {
        val query = url.substringAfter('?', "")
        if (query.isEmpty()) return 0
        for (part in query.split('&')) {
            val key = part.substringBefore('=')
            if (key != "w" && key != "width") continue
            return part.substringAfter('=').toIntOrNull() ?: 0
        }
        return 0
    }

    fun aspectRatioFromOpaqueBox(box: IntArray?): Float? {
        if (box == null || box.size < 4) return null
        val w = box[2]
        val h = box[3]
        if (w <= 0 || h <= 0) return null
        val ratio = w.toFloat() / h.toFloat()
        return ratio.takeIf { it.isFinite() && it > 0f }
    }

    /**
     * 展示宽度不超过栏宽，也不放大超过解码像素。
     * 小图标因此保持固有宽度；比栏更宽的内容图只缩小到栏宽。
     */
    fun displayWidthPx(columnWidthPx: Int, decodedWidthPx: Int, decodedHeightPx: Int): Int {
        if (columnWidthPx <= 0) return decodedWidthPx.coerceAtLeast(1)
        if (decodedWidthPx <= 0 || decodedHeightPx <= 0) return columnWidthPx
        val longEdge = maxOf(decodedWidthPx, decodedHeightPx)
        if (longEdge <= INLINE_HTML_MAX_DIMENSION_PX) return minOf(columnWidthPx, decodedWidthPx)
        return columnWidthPx
    }

    fun svgRasterSidePx(displayWidthPx: Int): Int = displayWidthPx.coerceAtLeast(1)

    fun slotWidthPx(
        columnWidthPx: Int,
        htmlWidthPx: Int?,
        htmlHeightPx: Int?,
        decodedWidthPx: Int,
        decodedHeightPx: Int,
    ): Int {
        if (decodedWidthPx > 0 && decodedHeightPx > 0) {
            return displayWidthPx(columnWidthPx, decodedWidthPx, decodedHeightPx)
        }
        val htmlWidth = htmlWidthPx ?: 0
        val htmlHeight = htmlHeightPx ?: 0
        if (htmlWidth > 0 && htmlDimensionsLookInline(htmlWidth, htmlHeight)) {
            return if (columnWidthPx > 0) minOf(columnWidthPx, htmlWidth) else htmlWidth
        }
        return columnWidthPx.coerceAtLeast(1)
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
     * 接近全透明的像素达到 2% 才去掉圆角和投影。
     * 1px 透明边、边缘抗锯齿都不算，避免普通内容图丢掉图片组件外观。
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
 * [hasTransparency] 为真表示透明像素已达到去掉圆角和投影的比例，避免透明底后面露出阴影矩形。
 * 仅有细透明边时仍可裁切，但 [hasTransparency] 为假，正文继续走图片组件的圆角和阴影。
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
            return crop
        }
    }
}
