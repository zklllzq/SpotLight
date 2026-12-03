package com.xmankevin.lightspot.ui.business

import com.xmankevin.lightspot.data.article.ArticleImageBlockLayout
import com.xmankevin.lightspot.data.article.ArticleOpaqueCropCache
import com.xmankevin.lightspot.data.article.opaqueCropOf
import com.xmankevin.lightspot.data.article.svg.ArticleSvgRenderer
import coil3.toBitmap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 正文 PNG 解码后量透明留边：有留边就把裁好的实图放进缓存，回报实图尺寸；否则回报解码尺寸。
 * 整图像素读取在后台线程，不占解码回调所在的主线程。
 */
internal suspend fun reportDecodedImageSize(
    model: String?,
    img: coil3.Image,
    width: Int,
    height: Int,
    scanDispatcher: CoroutineDispatcher = Dispatchers.Default,
): Pair<Int, Int> {
    if (model.isNullOrBlank()) return width to height
    val png = ArticleImageBlockLayout.looksLikePngUrl(model)
    val webp = looksLikeWebpUrl(model)
    if (!png && !webp) return width to height
    return withContext(scanDispatcher) {
        val bmp = runCatching { img.toBitmap() }.getOrNull() ?: return@withContext width to height
        val result = opaqueCropOf(bmp) ?: return@withContext width to height
        if (webp) {
            if (result.crop.hasTransparency) ArticleOpaqueCropCache.set(model, result.crop)
            result.piece?.let { piece ->
                if (piece !== bmp && !piece.isRecycled) piece.recycle()
            }
            return@withContext width to height
        }
        ArticleOpaqueCropCache.set(model, result.crop)
        val tight = result.piece ?: return@withContext width to height
        // 透明裁完仍留同色底边时再按底色裁一次；正文直接画这张，布局也按它的尺寸。
        val piece = ArticleSvgRenderer.cropToDrawnContent(tight)?.also {
            if (tight !== bmp && !tight.isRecycled) tight.recycle()
        } ?: tight
        ArticleOpaqueCropCache.putBitmap(model, piece)
        piece.width to piece.height
    }
}

private fun looksLikeWebpUrl(url: String): Boolean {
    val path = url.substringBefore('?').substringBefore('#').lowercase()
    return path.endsWith(".webp")
}
