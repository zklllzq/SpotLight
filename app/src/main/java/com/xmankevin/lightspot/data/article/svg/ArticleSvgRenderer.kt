package com.xmankevin.lightspot.data.article.svg

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.util.Log
import com.caverock.androidsvg.SVG
import com.caverock.androidsvg.RenderOptions
import com.xmankevin.lightspot.data.cache.SvgBlockBitmapCache
import com.xmankevin.lightspot.data.cache.SvgRasterCache
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.image.ArticleImageUrls
import com.xmankevin.lightspot.util.image.BitmapContentAnalyzer
object ArticleSvgRenderer {
    private const val TAG = "ArticleSvgRenderer"
    const val MAX_RASTER_EDGE_PX = 4096
    const val MAX_RASTER_PIXELS = 4096L * 4096L
    const val FULLSCREEN_MAX_LONG_EDGE_PX = 4096

    private fun acceptRasterBitmap(bitmap: Bitmap?): Bitmap? {
        if (bitmap == null || bitmap.isRecycled) return null
        if (BitmapContentAnalyzer.isEffectivelyBlank(bitmap) ||
            BitmapContentAnalyzer.isLikelyCheckerboardPlaceholder(bitmap)
        ) {
            Log.w(TAG, "SVG raster rejected as blank/placeholder ${bitmap.width}x${bitmap.height}")
            bitmap.recycle()
            return null
        }
        return bitmap
    }

    /** 远程 `.svg` 包装图：先解析 markup 内嵌光栅 URL，再降级为 androidsvg 光栅化。 */
    fun loadRemoteSvgUrlAsBitmap(
        svgUrl: String,
        targetWidthPx: Int,
        preferredReferer: String? = null,
    ): Bitmap? {
        if (!ArticleImageUrls.isRemoteSvgUrl(svgUrl)) return null
        val markup = ArticleSvgImageFetch.fetchText(svgUrl, preferredReferer) ?: return null
        SvgEmbeddedImageUrls.preferredRasterUrl(markup)?.let { rasterUrl ->
            ArticleSvgImageFetch.fetchBitmap(rasterUrl, preferredReferer)?.let { bmp ->
                acceptRasterBitmap(bmp)?.let { return it }
            }
        }
        return acceptRasterBitmap(
            rasterize(markup, targetWidthPx, preferredReferer = preferredReferer),
        )
    }

    /** 正文 SVG 光栅目标宽度：视口宽 2×，与预取/展示共用，保证磁盘缓存 key 一致。 */
    fun articleSvgTargetWidthPx(viewportWidthPx: Int): Int =
        (viewportWidthPx.coerceAtLeast(1) * 2).coerceAtMost(MAX_RASTER_EDGE_PX)

    fun peekMemoryCached(link: String, blockIndex: Int, targetWidthPx: Int): Bitmap? {
        val width = targetWidthPx.coerceAtMost(MAX_RASTER_EDGE_PX)
        val memKey = SvgBlockBitmapCache.memoryKey(link, blockIndex, width)
        return SvgBlockBitmapCache.get(memKey)
    }

    fun invalidateMemoryCacheForBlock(link: String, blockIndex: Int) {
        SvgBlockBitmapCache.removeBlock(link, blockIndex)
    }

    /** 全屏预览等独立生命周期场景使用，避免 recycle 污染正文内存缓存中的同一 Bitmap 引用。 */
    fun copyForIndependentLifecycle(source: Bitmap): Bitmap? {
        if (source.isRecycled) return null
        return source.copy(source.config ?: Bitmap.Config.ARGB_8888, false)
    }

    /** 将 inline SVG markup 包装为 WebView 可渲染的 HTML（androidsvg 空白时的降级路径）。 */
    fun buildInlineSvgHtml(markup: String, isDark: Boolean): String {
        val svgFilter = if (isDark) "filter:invert(0.9) hue-rotate(180deg);" else ""
        return """
            <!DOCTYPE html>
            <html><head>
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0">
            <style>
            html,body{margin:0;padding:0;background:transparent;overflow:hidden;}
            body{display:flex;justify-content:center;align-items:center;}
            svg,svg *{max-width:100%;height:auto;$svgFilter}
            </style>
            </head><body>$markup</body></html>
        """.trimIndent()
    }

    fun rasterize(
        markup: String,
        targetWidthPx: Int,
        maxLongEdgePx: Int = MAX_RASTER_EDGE_PX,
        preferredReferer: String? = null,
    ): Bitmap? {
        if (markup.isBlank()) return null
        if (!SvgDrawableContentPolicy.hasDrawableContent(markup)) {
            Log.i(TAG, "SVG has nothing to draw, skip raster markupLen=${markup.length}")
            return null
        }
        var bitmap: Bitmap? = null
        return try {
            SVG.registerExternalFileResolver(ArticleSvgExternalImageResolver(preferredReferer))
            val svg = SVG.getFromString(markup)
            val aspect = resolveAspectRatio(svg)
            val width = targetWidthPx.coerceIn(1, maxLongEdgePx)
            val height = (width / aspect).toInt().coerceIn(1, maxLongEdgePx)
            if (width.toLong() * height > MAX_RASTER_PIXELS) {
                Log.w(TAG, "SVG raster exceeds pixel cap: ${width}x$height")
                return null
            }
            svg.setDocumentWidth(width.toFloat())
            svg.setDocumentHeight(height.toFloat())
            bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val opts = RenderOptions.create().viewPort(0f, 0f, width.toFloat(), height.toFloat())
            svg.renderToCanvas(canvas, opts)
            bitmap = cropToDrawnContent(bitmap) ?: bitmap
            if (BitmapContentAnalyzer.isEffectivelyBlank(bitmap)) {
                Log.w(TAG, "SVG raster produced blank output ${width}x$height markupLen=${markup.length}")
                bitmap.recycle()
                bitmap = null
            }
            bitmap
        } catch (e: Exception) {
            Log.w(TAG, "SVG raster failed", e)
            bitmap?.recycle()
            null
        } finally {
            SVG.deregisterExternalFileResolver()
        }
    }

    fun loadRasterBitmap(
        link: String,
        blockIndex: Int,
        block: ArticleBlock.SvgBlock,
        markup: String,
        targetWidthPx: Int,
        rasterCache: SvgRasterCache,
        fullscreen: Boolean = false,
        preferredReferer: String? = null,
    ): Bitmap? {
        val longEdge = if (fullscreen) FULLSCREEN_MAX_LONG_EDGE_PX else MAX_RASTER_EDGE_PX
        val width = targetWidthPx.coerceAtMost(longEdge)
        val memKey = SvgBlockBitmapCache.memoryKey(link, blockIndex, width)
        SvgBlockBitmapCache.get(memKey)?.let { cached ->
            if (!BitmapContentAnalyzer.isEffectivelyBlank(cached) &&
                !BitmapContentAnalyzer.isLikelyCheckerboardPlaceholder(cached)
            ) {
                return cached
            }
            SvgBlockBitmapCache.removeBlock(link, blockIndex)
        }

        val diskKey = rasterCache.cacheKey(link, blockIndex, width)
        rasterCache.read(diskKey)?.let { cached ->
            if (!BitmapContentAnalyzer.isEffectivelyBlank(cached) &&
                !BitmapContentAnalyzer.isLikelyCheckerboardPlaceholder(cached)
            ) {
                SvgBlockBitmapCache.put(memKey, cached)
                return cached
            }
            Log.w(TAG, "SVG disk cache blank/placeholder, re-raster link=$link idx=$blockIndex w=$width")
        }

        SvgEmbeddedImageUrls.preferredRasterUrl(markup)?.let { rasterUrl ->
            ArticleSvgImageFetch.fetchBitmap(rasterUrl, preferredReferer)?.let { embedded ->
                acceptRasterBitmap(embedded)?.let { bmp ->
                    rasterCache.write(diskKey, bmp)
                    SvgBlockBitmapCache.put(memKey, bmp)
                    return bmp
                }
            }
        }

        val bmp = acceptRasterBitmap(
            rasterize(markup, width, longEdge, preferredReferer = preferredReferer),
        ) ?: return null
        rasterCache.write(diskKey, bmp)
        SvgBlockBitmapCache.put(memKey, bmp)
        return bmp
    }

    fun cropToDrawnContent(bitmap: Bitmap): Bitmap? {
        if (bitmap.isRecycled || bitmap.width <= 1 || bitmap.height <= 1) return null
        val soft = if (bitmap.config == Bitmap.Config.HARDWARE) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return null
        } else {
            bitmap
        }
        val pixels = IntArray(soft.width * soft.height)
        if (runCatching {
                soft.getPixels(pixels, 0, soft.width, 0, 0, soft.width, soft.height)
            }.isFailure
        ) {
            if (soft !== bitmap) soft.recycle()
            return null
        }
        val box = com.xmankevin.lightspot.data.article.ArticleImageBlockLayout
            .contentBoxIgnoringCornerColor(pixels, soft.width, soft.height)
        if (box == null) {
            if (soft !== bitmap) soft.recycle()
            return null
        }
        val width = box[2]
        val height = box[3]
        if (width <= 0 || height <= 0 || (width >= soft.width && height >= soft.height)) {
            if (soft !== bitmap) soft.recycle()
            return null
        }
        val cropped = Bitmap.createBitmap(soft, box[0], box[1], width, height)
        if (soft !== bitmap) soft.recycle()
        return cropped
    }

    private fun resolveAspectRatio(svg: SVG): Float {
        val docW = svg.documentWidth
        val docH = svg.documentHeight
        if (docW > 0f && docH > 0f) return docW / docH
        val viewBox = svg.documentViewBox
        if (viewBox != null && viewBox.width() > 0f && viewBox.height() > 0f) {
            return viewBox.width() / viewBox.height()
        }
        return 16f / 9f
    }
}
