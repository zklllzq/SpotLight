package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.data.article.ArticleFullscreenGalleryAnchorKeys
import com.xmankevin.lightspot.data.article.ArticleImageRatioCache
import com.xmankevin.lightspot.data.article.ArticleFullscreenGalleryAnchorRegistry
import com.xmankevin.lightspot.data.article.peekArticleImageHdBitmap
import com.xmankevin.lightspot.data.article.putArticleImageHdBitmap
import com.xmankevin.lightspot.data.article.livephoto.LivePhotoSourceCache
import com.xmankevin.lightspot.cli.cliHit
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import com.xmankevin.lightspot.data.image.HdrImageDetector
import com.xmankevin.lightspot.data.image.scheduleImageCachePersist
import com.xmankevin.lightspot.ui.business.ImageLoadingPlaceholder
import com.xmankevin.lightspot.ui.business.TableInlineImageDisplayWidth
import com.xmankevin.lightspot.ui.business.UnifiedImage
import com.xmankevin.lightspot.ui.business.clampTableInlineImageAspectRatio
import com.xmankevin.lightspot.ui.business.media.ArticleImagePipeline
import com.xmankevin.lightspot.ui.business.media.LocalArticleMedia
import com.xmankevin.lightspot.ui.business.resolveTableInlineImageAspectRatio
import com.xmankevin.lightspot.ui.unified.LocalHdrDisplayEnabled
import com.xmankevin.lightspot.ui.unified.MediaCapabilityBadgeFlags
import com.xmankevin.lightspot.ui.unified.MediaCapabilityBadgeRow
import com.xmankevin.lightspot.ui.business.UnifiedAnimatedImage
import com.xmankevin.lightspot.ui.unified.shouldRenderHdr
import com.xmankevin.lightspot.data.image.ArticleImageCacheKeys
import com.xmankevin.lightspot.data.image.ArticleImageUrls
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 表内静图轻量路径（滚动性能铁律）。
 *
 * - 像素：仅 [UnifiedImage] / GIF [UnifiedAnimatedImage]（SDR）
 * - 框高：按解码宽高比自适应（禁止锁死正方形导致修长图缩得很小）
 * - **禁止**挂正文完整图管线、HDR Surface、Live 宿主（表内多图 × AndroidView + gainmap 软解 + Live 原件 IO → GC/掉帧）
 * - 角标：只读已有 HD 缓存 / Live 源缓存；不主动拉原件做 Live 检测
 * - 容器 chrome：与正文 ImageBlock 同 [ArticleImageShape] + 阴影（mem-053 hero 同源）
 * - 点击仍进全屏 gallery，全屏路径保留完整 HDR/Live
 */
@Composable
internal fun ArticleTableCellLightweightStillImage(
    url: String,
    modifier: Modifier = Modifier,
    preferredReferer: String? = null,
    onImageClick: ((String, IntRect) -> Unit)? = null,
) {
    val imageBoundsHolder = remember(url) { ArticleImageWindowBoundsHolder() }
    val density = LocalDensity.current
    val paneWidthPx = remember(density) {
        with(density) { TableInlineImageDisplayWidth.roundToPx() }
    }
    val previewCacheKey = remember(url, paneWidthPx) {
        ArticleImageCacheKeys.preview(url, paneWidthPx)
    }
    val context = LocalContext.current
    val media = LocalArticleMedia.current
    val repositoryCached = ArticleImagePipeline.exists(media, url)
    var offlineCoilWarmReady by remember(url) { mutableStateOf(!repositoryCached) }
    var displayAspect by remember(url) {
        mutableFloatStateOf(
            clampTableInlineImageAspectRatio(ArticleImageRatioCache.get(url) ?: 1f),
        )
    }
    val onSizeResolved: (Int, Int) -> Unit = { width, height ->
        val natural = resolveTableInlineImageAspectRatio(width, height)
        ArticleImageRatioCache.set(url, natural)
        displayAspect = clampTableInlineImageAspectRatio(natural)
    }
    LaunchedEffect(url) {
        ArticleImagePipeline.warmIfCached(media, context, url)
        offlineCoilWarmReady = true
    }
    val imageShape = ArticleImageShape
    val imageModifier = modifier
        .fillMaxWidth()
        .aspectRatio(displayAspect)
        .onGloballyPositioned { coords ->
            val bounds = coords.boundsInWindow().roundToIntRect()
            imageBoundsHolder.bounds = bounds
            ArticleFullscreenGalleryAnchorRegistry.update(ArticleFullscreenGalleryAnchorKeys.remoteImage(url), bounds.toRectPx(),
                displayAspect,
            )
        }
        .shadow(6.dp, imageShape, spotColor = Color.Black.copy(alpha = 0.2f))
        .clip(imageShape)
        .then(
            if (onImageClick != null) {
                Modifier
                    .cliHit("article.gallery.open.$url")
                    .clickable { onImageClick(url, imageBoundsHolder.bounds) }
            } else {
                Modifier
            },
        )

    Box(imageModifier) {
        if (!offlineCoilWarmReady) {
            ImageLoadingPlaceholder(useShimmer = true)
        } else if (ArticleImageUrls.isLikelyGifUrl(url)) {
            UnifiedAnimatedImage(
                model = url,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
                loadingContent = { ImageLoadingPlaceholder(useShimmer = true) },
                preferredReferer = preferredReferer,
                maxDecodeWidthPx = paneWidthPx,
                memoryCacheKeyOverride = previewCacheKey,
                diskCacheKeyOverride = ArticleImageCacheKeys.full(url),
                onImageSizeResolved = onSizeResolved,
            )
        } else {
            UnifiedImage(
                model = url,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
                loadingBackgroundColor = MaterialTheme.colorScheme.surfaceVariant,
                loadingContent = { ImageLoadingPlaceholder(useShimmer = true) },
                preferredReferer = preferredReferer,
                maxDecodeWidthPx = paneWidthPx,
                memoryCacheKeyOverride = previewCacheKey,
                diskCacheKeyOverride = ArticleImageCacheKeys.full(url),
                enableDataUriCache = false,
                onImageSizeResolved = onSizeResolved,
                onImageCached = { cachedUrl, base64 ->
                    scheduleImageCachePersist(cachedUrl, base64)
                },
            )
        }
        TableCellMediaCapabilityBadges(
            url = url,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(4.dp),
        )
    }
}

@Composable
private fun TableCellMediaCapabilityBadges(
    url: String,
    modifier: Modifier = Modifier,
) {
    val hdrDisplayEnabled = LocalHdrDisplayEnabled.current
    val media = LocalArticleMedia.current
    val isHdrCapable = ArticleImagePipeline.isHdrCapable(media)
    val shouldHdr = shouldRenderHdr(hdrDisplayEnabled, isHdrCapable) &&
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE
    var hasGainmap by remember(url) {
        mutableStateOf(HdrImageDetector.hasGainmap(peekArticleImageHdBitmap(url)))
    }
    val liveCached = remember(url) { LivePhotoSourceCache.peek(url) }
    val isLive = liveCached?.detection?.isLive == true
    LaunchedEffect(url, shouldHdr) {
        if (!shouldHdr || hasGainmap) return@LaunchedEffect
        val peeked = peekArticleImageHdBitmap(url)
        if (HdrImageDetector.hasGainmap(peeked)) {
            hasGainmap = true
            return@LaunchedEffect
        }
        // 仅当仓库已有原图缓存时做一次小图 soft 探测；禁止网络拉原件
        val detected = withContext(Dispatchers.IO) {
            val b64 = media.get(url) ?: return@withContext false
            val bytes = runCatching {
                android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
            }.getOrNull() ?: return@withContext false
            val bmp = com.xmankevin.lightspot.data.image.HdrStillBitmapDecoder
                .decodePreservingGainmap(bytes, maxWidthPx = 256)
            if (bmp != null && HdrImageDetector.hasGainmap(bmp)) {
                putArticleImageHdBitmap(url, bmp)
                true
            } else {
                false
            }
        }
        if (detected) hasGainmap = true
    }
    val flags = MediaCapabilityBadgeFlags.resolve(
        isVideoComponent = false,
        willRenderHdr = MediaCapabilityBadgeFlags.willRenderHdrStill(shouldHdr, hasGainmap),
        isLivePhoto = isLive,
    )
    if (!flags.showHdr && !flags.showLive) return
    MediaCapabilityBadgeRow(
        flags = flags,
        modifier = modifier,
    )
}
