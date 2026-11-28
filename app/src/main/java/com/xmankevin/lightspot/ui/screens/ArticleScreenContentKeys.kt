package com.xmankevin.lightspot.ui.screens

import android.os.Build
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.model.ListItem
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.data.image.ArticleImageCacheKeys
import com.xmankevin.lightspot.data.image.ArticleImageUrls
import com.xmankevin.lightspot.ui.article.FULLSCREEN_DOUBLE_TAP_ZOOM
import com.xmankevin.lightspot.ui.article.FULLSCREEN_ZOOM_THRESHOLD
import android.view.View
import android.widget.ImageView
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.material3.Text
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import com.xmankevin.lightspot.data.image.HdrStillBitmapDecoder
import androidx.compose.foundation.layout.size
import coil3.SingletonImageLoader
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.DrawableImage
import coil3.asDrawable
import coil3.toBitmap
import com.xmankevin.lightspot.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.github.chrisbanes.photoview.PhotoView
import org.jsoup.Jsoup



internal const val ARTICLE_DEBUG_TAG = "ArticleDebug"
internal const val ARTICLE_WINDOW_DEBUG_TAG = "ArticleWindowDebug"
/** 全屏静态图与正文 HD 一致：优先 ORIGINAL，避免长图在全屏同尺寸下比正文更糊。 */
/** 统计正文块列表中的总文本长度，用于比较「全文抓取解析结果」是否优于当前展示，避免用更差的结果覆盖已正确显示的内容。 */
internal fun List<ArticleBlock>.totalTextLength(): Int {
    fun textFromSpans(spans: List<SpanSegment>): Int =
        spans.filterIsInstance<SpanSegment.TextSpan>().sumOf { it.text.length }
    fun walkListItems(items: List<ListItem>): Int =
        items.sumOf { textFromSpans(it.spans) + (it.children?.let { walkListItems(it) } ?: 0) }
    fun walk(blocks: List<ArticleBlock>): Int = blocks.sumOf { block ->
        when (block) {
            is ArticleBlock.HeadingBlock -> textFromSpans(block.spans)
            is ArticleBlock.ParagraphBlock -> textFromSpans(block.spans)
            is ArticleBlock.QuoteBlock -> textFromSpans(block.spans) + walk(block.children)
            is ArticleBlock.ListBlock -> walkListItems(block.items)
            is ArticleBlock.DefinitionListBlock -> block.items.sumOf { item -> textFromSpans(item.term) + item.definitions.sumOf { textFromSpans(it) } }
            is ArticleBlock.CodeBlock -> block.code.length
            is ArticleBlock.TableBlock -> (block.caption?.let { textFromSpans(it) } ?: 0) + block.rows.sumOf { row -> row.cells.sumOf { textFromSpans(it.spans) } }
            else -> 0
        }
    }
    return walk(this)
}
internal fun fallbackTranslationSourceFromFeed(article: FeedItem): Pair<String, String> {
    val bodyPlain = if (article.description.isNotBlank()) article.description
    else Jsoup.parse(
        article.descriptionHtml?.takeIf { it.isNotBlank() }
            ?: "<p>${article.description}</p>"
    ).text()
    val bodyHtml = article.descriptionHtml?.takeIf { it.isNotBlank() }
        ?: "<p>${article.description.ifBlank { "暂无更多内容，可点击右上角「更多」分享链接。" }.replace("\n", "<br>")}</p>"
    return bodyPlain to bodyHtml
}
internal data class ArticleImageStats(
    val imageBlockCount: Int,
    val inlineImageSpanCount: Int
)
internal fun buildArticleContentKey(
    articleLink: String,
    nativeArticleEnabled: Boolean,
    translationPending: Boolean,
    blocks: List<ArticleBlock>?,
    /** 当前是否展示译文正文（与原文切换时用于区分 key，避免错误复用过渡） */
    usingTranslatedBody: Boolean,
    /** openArticle 磁盘译文尚未并入状态：首帧不得用原文 blocks 冒充，占位 loading。 */
    translationDiskHydrationPending: Boolean = false,
    /** openArticle 的完整 IO 路径（缓存+HTML解析+全文抓取）已全部完成；
     *  仅在 settled=true 时才允许显示「暂无正文内容」，防止 emptyList() 在加载中途误触空态。 */
    settled: Boolean = false,
    /**
     * 正文是否为「全文」版本（预览/摘要 vs 抓取全文）。
     * blocks.size 仍不参与 key；仅在 partial→full  flip 时变更后缀，驱动 AnimatedContent 走短时 fade，
     * 避免同 blocks_* key 下列表整体替换时的硬切闪烁。
     */
    isFullTextBody: Boolean = false,
): String = when {
    translationDiskHydrationPending -> "loading_${articleLink.hashCode()}"
    nativeArticleEnabled && translationPending -> "translation_pending_${articleLink.hashCode()}"
    nativeArticleEnabled && blocks.isNullOrEmpty() && !settled -> "loading_${articleLink.hashCode()}"
    nativeArticleEnabled && !blocks.isNullOrEmpty() -> {
        // blocks.size / 全文与否均不参与 key：预览→全文仅原地更新 LazyColumn 项，避免 AnimatedContent 整页 crossfade。
        "blocks_${articleLink.hashCode()}_${usingTranslatedBody}"
    }
    else -> "empty_${articleLink.hashCode()}"
}
/**
 * 文章页展示标题唯一解析入口：顶栏、正文头、loading 占位、overlay hold 全部走这里。
 * 规则：显示原文态或无译文标题 → 原文标题；否则译文标题（含 openArticle 首帧的列表同源标题）。
 * 禁止任何渲染点自行二选一（loading 占位曾硬编码原文标题，造成「先原文标题后译文」闪跳）。
 */
internal fun resolveArticleDisplayTitle(
    showOriginal: Boolean,
    translatedTitle: String,
    originalTitle: String,
): String = if (showOriginal || translatedTitle.isBlank()) originalTitle else translatedTitle
/** 正文区 AnimatedContent：占位 → 首帧真实 blocks 时用淡入，避免「晚一点出来」时硬切闪现。 */
internal fun isArticleBodyPlaceholderContentKey(key: String): Boolean =
    key.startsWith("loading_") ||
        key.startsWith("overlay_enter_hold") ||
        key.startsWith("translation_pending") ||
        key.startsWith("empty_")
internal const val ARTICLE_BODY_PLACEHOLDER_TO_BLOCKS_FADE_IN_MS = 90
internal const val ARTICLE_BODY_PLACEHOLDER_TO_BLOCKS_FADE_OUT_MS = 70
/** 错峰占位 overlay_enter_hold → LazyColumn：标题已与正文同源，缩短叠帧淡化窗口减轻「闪一下」。 */
internal const val ARTICLE_OVERLAY_HOLD_TO_BLOCKS_FADE_IN_MS = 48
internal const val ARTICLE_OVERLAY_HOLD_TO_BLOCKS_FADE_OUT_MS = 36

/** 预览正文 ↔ 抓取全文：缩短时长，减少全文就绪时的“尾段拖滞”体感。 */
internal const val ARTICLE_PREVIEW_FULL_FADE_IN_MS = 120
internal const val ARTICLE_PREVIEW_FULL_FADE_OUT_MS = 90

internal fun articleBlocksBodyStem(key: String): String? = when {
    key.endsWith("_pv") -> key.removeSuffix("_pv")
    key.endsWith("_ft") -> key.removeSuffix("_ft")
    else -> null
}

/** 是否为同一 blocks_* 桶仅在预览/全文质检后缀间切换（非译文 toggle 等其它 blocks_* 变化）。 */
internal fun isArticlePreviewFullBodyKeySwap(initialKey: String, targetKey: String): Boolean {
    if (!initialKey.startsWith("blocks_") || !targetKey.startsWith("blocks_")) return false
    val a = articleBlocksBodyStem(initialKey) ?: return false
    val b = articleBlocksBodyStem(targetKey) ?: return false
    if (a != b) return false
    return (initialKey.endsWith("_pv") && targetKey.endsWith("_ft")) ||
        (initialKey.endsWith("_ft") && targetKey.endsWith("_pv"))
}

internal fun isImagePagerSwipeEnabled(scale: Float, minimumScale: Float = 1f): Boolean =
    scale <= minimumScale * FULLSCREEN_ZOOM_THRESHOLD

/** 全屏 [PhotoView] 统一手势配置：未放大时允许父级 HorizontalPager 在边缘接管水平滑动（1.4.7.09 修复画廊混杂无法左右滑动）；放大后由 PhotoView 消费拖拽。 */
internal fun configureFullscreenPhotoView(
    photoView: com.github.chrisbanes.photoview.PhotoView,
    onScaleChanged: (Float) -> Unit,
) {
    photoView.apply {
        scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
        setAllowParentInterceptOnEdge(true)
        setOnMatrixChangeListener { onScaleChanged(scale) }
    }
}

internal fun applyFullscreenPhotoViewZoomLimits(
    photoView: com.github.chrisbanes.photoview.PhotoView,
    imageWidthPx: Int,
    imageHeightPx: Int,
    resetToFit: Boolean = false,
) {
    val applyLimits: () -> Unit = applyLimits@{
        val vw = photoView.width
        val vh = photoView.height
        if (vw <= 0 || vh <= 0) return@applyLimits
        val (minScale, midScale, maxScale) = computeFullscreenPhotoZoomLimits(
            imageWidthPx = imageWidthPx,
            imageHeightPx = imageHeightPx,
            viewportWidthPx = vw,
            viewportHeightPx = vh,
            doubleTapZoomFactor = FULLSCREEN_DOUBLE_TAP_ZOOM,
        )
        photoView.setMaximumScale(FULLSCREEN_PHOTO_MAX_SCALE_CAP)
        photoView.setMinimumScale(minScale)
        photoView.setMediumScale(midScale)
        photoView.setMaximumScale(maxScale)
        if (resetToFit) {
            photoView.setScale(minScale, 0f, 0f, false)
        }
    }
    if (photoView.width > 0 && photoView.height > 0) {
        applyLimits()
    } else {
        photoView.post { applyLimits() }
    }
}

/** hero 过渡期间：附加缩放固定 1，由容器尺寸 + FIT_CENTER 对齐正文图。 */
internal fun applyHeroPhasePhotoViewFit(photoView: com.github.chrisbanes.photoview.PhotoView) {
    val applyFit: () -> Unit = {
        photoView.setMaximumScale(FULLSCREEN_PHOTO_MAX_SCALE_CAP)
        photoView.setMinimumScale(1f)
        photoView.setMediumScale(2f)
        if (photoView.scale != 1f) {
            photoView.setScale(1f, false)
        }
    }
    if (photoView.width > 0 && photoView.height > 0) {
        applyFit()
    } else {
        photoView.post { applyFit() }
    }
}

internal fun computeDoubleTapZoomOffset(
    tapOffset: Offset,
    containerSize: IntSize,
    targetScale: Float
): Offset {
    if (containerSize.width <= 0 || containerSize.height <= 0) return Offset.Zero
    val centerX = containerSize.width / 2f
    val centerY = containerSize.height / 2f
    return Offset(
        x = (centerX - tapOffset.x) * targetScale,
        y = (centerY - tapOffset.y) * targetScale
    )
}

internal suspend fun decodeBitmapForFullscreen(
    context: Context,
    url: String,
    preferredReferer: String?,
    media: com.xmankevin.lightspot.ui.business.media.ArticleMediaFacade,
    bypassMemoryCache: Boolean = false
): Bitmap? = withContext(Dispatchers.IO) {
    if (url.startsWith("file:///android_asset/")) {
        val path = url.removePrefix("file:///android_asset/")
        val bytes = runCatching { context.assets.open(path).use { it.readBytes() } }.getOrNull()
        if (bytes != null) {
            val cap = context.resources.displayMetrics.widthPixels.coerceIn(720, 2048)
            HdrStillBitmapDecoder.decodePreservingGainmap(bytes, cap)?.let { return@withContext it }
        }
    }
    val fullKey = ArticleImageCacheKeys.full(url)
    if (!ArticleImageUrls.isLikelyGifUrl(url)) {
        val repoModel = media.resolveNetworkModelSync(url)
        if (repoModel != null && repoModel != url) {
            runCatching {
                SingletonImageLoader.get(context).execute(
                    ImageRequest.Builder(context)
                        .data(repoModel)
                        .allowHardware(false)
                        .size(coil3.size.Size.ORIGINAL)
                        .build(),
                ).image?.toBitmap()
            }.getOrNull()?.let { decoded ->
                copyBitmapPreservingGainmap(decoded)?.let { return@withContext it } ?: decoded
            }
        }
    }
    val cachedBuilder = ImageRequest.Builder(context)
        .data(url)
        .allowHardware(false)
        .memoryCacheKey(fullKey)
        .diskCacheKey(fullKey)
        .size(coil3.size.Size.ORIGINAL)
    if (!preferredReferer.isNullOrBlank() && url.startsWith("http", ignoreCase = true)) {
        cachedBuilder.httpHeaders(
            NetworkHeaders.Builder()
                .set("Referer", preferredReferer)
                .set("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
                .build()
        )
    }
    val cachedResult = SingletonImageLoader.get(context).execute(cachedBuilder.build())
    cachedResult.image?.toBitmap()?.let { decoded ->
        copyBitmapPreservingGainmap(decoded)?.let { return@withContext it } ?: decoded
    }
    val requestBuilder = ImageRequest.Builder(context)
        .data(url)
        .allowHardware(false)
        .size(coil3.size.Size.ORIGINAL)
        .memoryCacheKey(fullKey)
        .diskCacheKey(fullKey)
        .memoryCachePolicy(if (bypassMemoryCache) CachePolicy.DISABLED else CachePolicy.ENABLED)
        .diskCachePolicy(CachePolicy.ENABLED)
    if (!preferredReferer.isNullOrBlank() && url.startsWith("http", ignoreCase = true)) {
        requestBuilder.httpHeaders(
            NetworkHeaders.Builder()
                .set("Referer", preferredReferer)
                .set("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
                .build()
        )
    }
    val result = SingletonImageLoader.get(context).execute(requestBuilder.build())
    val image = result.image ?: return@withContext null
    media.persistFromCoilDisk(context, url, fullKey)
    val decoded = image.toBitmap()
    copyBitmapPreservingGainmap(decoded)?.let { return@withContext it } ?: decoded
}

internal suspend fun decodeDrawableForFullscreen(
    context: Context,
    url: String,
    preferredReferer: String?,
    media: com.xmankevin.lightspot.ui.business.media.ArticleMediaFacade,
    bypassMemoryCache: Boolean = false,
): Drawable? = withContext(Dispatchers.IO) {
    val fullKey = ArticleImageCacheKeys.full(url)
    val dataModel = if (ArticleImageUrls.isLikelyGifUrl(url)) {
        url
    } else {
        media.resolveNetworkModelSync(url) ?: url
    }
    val requestBuilder = ImageRequest.Builder(context)
        .data(dataModel)
        .allowHardware(false)
        .size(coil3.size.Size.ORIGINAL)
        .memoryCacheKey(fullKey)
        .diskCacheKey(fullKey)
        .memoryCachePolicy(if (bypassMemoryCache) CachePolicy.DISABLED else CachePolicy.ENABLED)
        .diskCachePolicy(CachePolicy.ENABLED)
    if (!preferredReferer.isNullOrBlank() && url.startsWith("http", ignoreCase = true)) {
        requestBuilder.httpHeaders(
            NetworkHeaders.Builder()
                .set("Referer", preferredReferer)
                .set("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
                .build(),
        )
    }
    val result = SingletonImageLoader.get(context).execute(requestBuilder.build())
    val image = result.image ?: return@withContext null
    if (dataModel == url) {
        media.persistFromCoilDisk(context, url, fullKey)
    }
    when (image) {
        is DrawableImage -> image.drawable
        else -> image.asDrawable(context.resources)
    }
}

internal sealed class FullscreenPageImage {
    /** [provisional]：正文预览种的首帧，原图解码成功后替换。 */
    data class StaticBitmap(val bitmap: Bitmap, val provisional: Boolean = false) : FullscreenPageImage()
    data class AnimatedDrawable(val drawable: Drawable) : FullscreenPageImage()
    data class LongTiles(val tiles: List<Bitmap>) : FullscreenPageImage()
}

