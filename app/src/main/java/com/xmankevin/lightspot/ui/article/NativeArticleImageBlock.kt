package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.data.article.ArticleFullscreenGalleryAnchorKeys
import com.xmankevin.lightspot.debugpack.rememberDebugForceArticleImageFailure
import com.xmankevin.lightspot.data.article.ArticleImageRatioCache
import com.xmankevin.lightspot.data.article.ArticleFullscreenGalleryAnchorRegistry
import com.xmankevin.lightspot.data.article.ArticleImageBlockLayout
import com.xmankevin.lightspot.data.article.ArticleOpaqueCropCache
import com.xmankevin.lightspot.data.article.ImageBlockHdBitmapCache
import com.xmankevin.lightspot.data.image.ArticleImageNoGainmapStore
import com.xmankevin.lightspot.cli.cliHit
import android.util.Log
import coil3.SingletonImageLoader
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.xmankevin.lightspot.data.image.ArticleImageCacheKeys
import com.xmankevin.lightspot.ui.unified.UnifiedContentFadeDurationMs
import com.xmankevin.lightspot.ui.unified.LocalListScrollInProgress
import com.xmankevin.lightspot.ui.unified.LocalProgrammaticScrollInProgress
import com.xmankevin.lightspot.util.network.UrlOriginUtil
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.data.image.scheduleImageCachePersist
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.xmankevin.lightspot.ui.article.video.launchFullscreenActivity
import com.xmankevin.lightspot.util.video.VideoSource
import com.xmankevin.lightspot.util.video.VideoSourceResolver
import androidx.compose.ui.platform.LocalDensity
import com.xmankevin.lightspot.ui.business.UnifiedImage
import com.xmankevin.lightspot.data.image.ArticleImageUrls
import com.xmankevin.lightspot.ui.unified.DisplayText
import com.xmankevin.lightspot.ui.unified.UnifiedCircleButton
import com.xmankevin.lightspot.ui.unified.icon.AppIconStore as Icons
import com.xmankevin.lightspot.data.article.svg.ArticleSvgRenderer
import com.xmankevin.lightspot.util.image.BitmapContentAnalyzer
import com.xmankevin.lightspot.util.display.DisplayTextKind
import com.xmankevin.lightspot.ui.business.media.ArticleImagePipeline
import com.xmankevin.lightspot.ui.business.media.LocalArticleMedia
import androidx.compose.material3.Surface
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt



/** PNG 在解码出不透明区域之前必须占一块高度，否则 fillMaxSize 在无限高列表里会变成 0，图块直接消失。 */
private val PngPendingSlotHeight = 160.dp

/** 首屏图片/视频渲染分帧：基础 2 帧 + 块序号，上限 6 帧；已有宽高比/位图缓存则不再 defer，避免 merge 后二次闪占位。 */
internal fun mediaRenderDeferFrames(blockIndexInList: Int?): Int {
    // 视频组件即时渲染：defer 会导致 DeferPlaceholder→实际内容切换，滚动时抽搐。
    @Suppress("UNUSED_PARAMETER")
    return 0
}

internal fun imageBlockDecodeDeferFrames(
    block: ArticleBlock.ImageBlock,
    blockIndexInList: Int?,
    suppressMergeMotion: Boolean = false,
): Int {
    // 正文图统一即时解码：defer 只会多出一帧占位→加载切换，加重 merge 后闪变。
    @Suppress("UNUSED_PARAMETER")
    return 0
}


internal fun updateImageAspectRatioIfNeeded(
    block: ArticleBlock.ImageBlock,
    current: Float,
    candidate: Float?,
    apply: (Float) -> Unit,
) {
    val ratio = candidate ?: return
    // 解码成功即写入缓存，供二次进入 AsyncImage 快路径；与布局是否更新解耦。
    ArticleImageRatioCache.set(block.url, ratio)
    if (!ArticleImageBlockLayout.shouldApplyDecodedAspectRatio(current, ratio)) return
    apply(ratio)
}

/** 窗口锚点非 Snapshot；[onGloballyPositioned] 禁止写 mutableState 以免栏宽每帧重组正文图。 */
internal class ArticleImageWindowBoundsHolder {
    var bounds: IntRect = IntRect.Zero
    var anchorRatio: Float? = null
}

@Composable
internal fun ImageBlockView(
    block: ArticleBlock.ImageBlock,
    modifier: Modifier = Modifier,
    onImageClick: ((String, IntRect) -> Unit)? = null,
    onLinkClick: ((String) -> Unit)? = null,
    articleLink: String? = null,
    currentArticle: FeedItem? = null,
    onImageDecoded: (() -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") deferDecodeFrames: Int = 0,
    mediaDecodeAllowed: Boolean = true,
    @Suppress("UNUSED_PARAMETER") listState: LazyListState? = null,
    blockId: String? = null,
) {
    val isLikelyGif = ArticleImageUrls.isLikelyGifUrl(block.url)
    var blockVisible by remember(block.url, blockId) { mutableStateOf(true) }
    val listScrollBusy =
        LocalListScrollInProgress.current || LocalProgrammaticScrollInProgress.current
    // 滑动只停 GIF 动效，禁止拆 SDR Coil（对齐视频封面 keep chrome）
    val animationPlaying = mediaDecodeAllowed && blockVisible && !listScrollBusy
    var imageChromeMounted by remember(block.url) { mutableStateOf(false) }
    val cachedRatio = ArticleImageRatioCache.get(block.url)
    val fallbackAspectRatio = ArticleImageBlockLayout.initialAspectRatio(block, cachedRatio)
    var resolvedAspectRatio by remember(block.url) {
        mutableFloatStateOf(
            cachedRatio
                ?: fallbackAspectRatio.takeIf { it.isFinite() && it > 0f }
                ?: Float.NaN,
        )
    }
    // 网页宽高经常是缩略图比例。在解码比例写回之前不画出照片，避免先小图再撑成大图。
    var pixelsReady by remember(block.url) {
        mutableStateOf(cachedRatio != null && cachedRatio > 0f)
    }
    var decodeReported by remember(block.url) { mutableStateOf(false) }
    var hidePngShadow by remember(block.url) {
        mutableStateOf(ArticleOpaqueCropCache.get(block.url)?.hasTransparency == true)
    }
    val safeAspectRatio = resolvedAspectRatio.takeIf { it.isFinite() && it > 0f }
        ?: fallbackAspectRatio.takeIf { it.isFinite() && it > 0f }
    var lastImageRatioLog by remember(block.url) { mutableStateOf<String?>(null) }
    // 这份缓存同时存 HDR 增益图位图。只有远程 SVG 的光栅图能盖在正文图上；
    // 拿 HDR 位图当覆盖层会把 HDR 表面和角标整层淡成 0，转屏重挂、再进页都会这样。
    var hdBitmap by remember(block.url) {
        mutableStateOf(
            if (ArticleImageUrls.isRemoteSvgUrl(block.url)) ImageBlockHdBitmapCache.get(block.url) else null,
        )
    }
    var reportedWidth by remember(block.url) { mutableIntStateOf(0) }
    var reportedHeight by remember(block.url) { mutableIntStateOf(0) }
    LaunchedEffect(block.url, hdBitmap) {
        hdBitmap?.takeIf { !it.isRecycled }?.let { bmp ->
            updateImageAspectRatioIfNeeded(
                block,
                resolvedAspectRatio,
                ArticleImageBlockLayout.aspectRatioFromDecoded(block, bmp.width, bmp.height),
            ) { resolvedAspectRatio = it }
        }
    }
    var remoteSvgDecodeFailed by remember(block.url) { mutableStateOf(false) }
    val imageFailures = LocalArticleImageFailures.current
    val debugForceFailure = rememberDebugForceArticleImageFailure()
    var imageFailed by remember(block.url, imageFailures, debugForceFailure) {
        mutableStateOf(debugForceFailure || imageFailures?.isFailed(block.url) == true)
    }
    // 整篇是一个选区项，块级图不会被 Lazy 卸掉。视口外不挂解码和 HDR 表面。
    val bandOrientation = LocalConfiguration.current.orientation
    val bandArticleLink = currentArticle?.link ?: articleLink
    val initialBand = remember(block.url) {
        ArticleImageViewportBandStore.recallOnMount(bandArticleLink, block.url, bandOrientation)
    }
    var nearViewport by remember(block.url) { mutableStateOf(initialBand.first) }
    var inViewport by remember(block.url) { mutableStateOf(initialBand.second) }
    val imageContext = LocalContext.current
    val isRemoteSvg = ArticleImageUrls.isRemoteSvgUrl(block.url)

    val decodeWidth = rememberArticleImageDecodeWidth()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .then(decodeWidth.modifier)
            .then(
                if (isLikelyGif && mediaDecodeAllowed) {
                    Modifier.articleBlockViewportVisibility { blockVisible = it }
                } else {
                    Modifier
                }
            ),
    ) {
        val paneWidthPx = decodeWidth.widthPx
        val svgSlotPx = ArticleImageBlockLayout.svgRasterSidePx(
            ArticleImageBlockLayout.slotWidthPx(paneWidthPx, block.width, block.height, 0, 0),
        )
        val previewCacheKey = remember(block.url, paneWidthPx) {
            ArticleImageCacheKeys.preview(block.url, paneWidthPx)
        }
        val hasReliableHtmlRatio = ArticleImageBlockLayout.hasReliableHtmlAspectRatio(block)
        // 原图已在磁盘缓存时，解码前先按文件头定尺寸；还没下载的等解码回调，比例口径与解码一致。
        LaunchedEffect(block.url, hasReliableHtmlRatio, debugForceFailure) {
            if (debugForceFailure || hasReliableHtmlRatio || ArticleImageUrls.isLikelyGifUrl(block.url)) return@LaunchedEffect
            if (resolvedAspectRatio.isFinite() && ArticleImageNoGainmapStore.isPlainStill(block.url)) {
                return@LaunchedEffect
            }
            val size = ArticleImageNoGainmapStore.sniffInlineHeader(imageContext, block.url)
                ?: return@LaunchedEffect
            updateImageAspectRatioIfNeeded(
                block,
                resolvedAspectRatio,
                ArticleImageBlockLayout.aspectRatioFromDecoded(block, size.first, size.second),
            ) { resolvedAspectRatio = it }
        }
        val preferredReferer = UrlOriginUtil.urlOrigin(currentArticle?.link)
        val media = LocalArticleMedia.current
        val repositoryCached = ArticleImagePipeline.exists(media, block.url)
        // Repository 命中时先 warm Coil full 再挂 UnifiedImage，避免离线竞态空白
        var offlineCoilWarmReady by remember(block.url) {
            mutableStateOf(!repositoryCached)
        }
        val loadPhase = resolveArticleImageLoadPhase(
            cachedRatio = cachedRatio,
            hasReliableHtmlRatio = hasReliableHtmlRatio,
            repositoryCached = repositoryCached,
        )
        val canRenderImage =
            mediaDecodeAllowed ||
                loadPhase == ArticleImageLoadPhase.Cached ||
                imageChromeMounted
        if (canRenderImage) {
            SideEffect { imageChromeMounted = true }
        }
        LaunchedEffect(block.url, debugForceFailure) {
            if (debugForceFailure) return@LaunchedEffect
            ArticleImagePipeline.warmIfCached(media, imageContext, block.url)
            offlineCoilWarmReady = true
        }
        LaunchedEffect(block.url, loadPhase, cachedRatio) {
            if (!BuildConfig.DEBUG || loadPhase != ArticleImageLoadPhase.Cached) return@LaunchedEffect
            Log.d(
                ARTICLE_DEBUG_TAG,
                "image_skip_flash url=${block.url} ratioCached=${cachedRatio != null}",
            )
        }
        LaunchedEffect(block.url, mediaDecodeAllowed, paneWidthPx, currentArticle?.link, debugForceFailure) {
            if (debugForceFailure || !mediaDecodeAllowed || isLikelyGif || !isRemoteSvg) return@LaunchedEffect
            remoteSvgDecodeFailed = false
            hdBitmap?.takeIf { !it.isRecycled }?.let { existing ->
                if (!isRemoteSvg || (
                        !BitmapContentAnalyzer.isEffectivelyBlank(existing) &&
                            !BitmapContentAnalyzer.isLikelyCheckerboardPlaceholder(existing)
                        )
                ) {
                    return@LaunchedEffect
                }
            }
            ImageBlockHdBitmapCache.get(block.url)?.takeIf { !it.isRecycled }?.let { cached ->
                if (!isRemoteSvg || (
                        !BitmapContentAnalyzer.isEffectivelyBlank(cached) &&
                            !BitmapContentAnalyzer.isLikelyCheckerboardPlaceholder(cached)
                        )
                ) {
                    hdBitmap = cached
                    return@LaunchedEffect
                }
            }
            val svgTargetWidthPx = ArticleSvgRenderer.articleSvgTargetWidthPx(svgSlotPx)
            if (isRemoteSvg) {
                val referer = UrlOriginUtil.urlOrigin(currentArticle?.link)
                val targetWidthPx = svgTargetWidthPx
                val svgLoaded = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    ArticleSvgRenderer.loadRemoteSvgUrlAsBitmap(
                        svgUrl = block.url,
                        targetWidthPx = targetWidthPx,
                        preferredReferer = referer,
                    )
                }
                if (svgLoaded != null) {
                    ImageBlockHdBitmapCache.put(block.url, svgLoaded)
                    hdBitmap = svgLoaded
                    return@LaunchedEffect
                }
            }
            val requestBuilder = ImageRequest.Builder(imageContext)
                .data(block.url)
                .memoryCacheKey(ArticleImageCacheKeys.full(block.url))
                .diskCacheKey(ArticleImageCacheKeys.full(block.url))
                .size(coil3.size.Size(svgTargetWidthPx, svgTargetWidthPx))
                .allowHardware(false)
            UrlOriginUtil.urlOrigin(currentArticle?.link)?.let { referer ->
                if (block.url.startsWith("http", ignoreCase = true)) {
                    requestBuilder.httpHeaders(
                        NetworkHeaders.Builder()
                            .set("Referer", referer)
                            .set(
                                "User-Agent",
                                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36 LightSpot/1.0",
                            )
                            .build(),
                    )
                }
            }
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                SingletonImageLoader.get(imageContext).execute(requestBuilder.build())
            }
            val rawBmp = result.image?.toBitmap()
            val validated = rawBmp?.takeUnless { bmp ->
                isRemoteSvg && (
                    BitmapContentAnalyzer.isEffectivelyBlank(bmp) ||
                        BitmapContentAnalyzer.isLikelyCheckerboardPlaceholder(bmp)
                    )
            }
            if (validated != null) {
                ImageBlockHdBitmapCache.put(block.url, validated)
                hdBitmap = validated
                updateImageAspectRatioIfNeeded(
                    block,
                    resolvedAspectRatio,
                    ArticleImageBlockLayout.aspectRatioFromDecoded(block, validated.width, validated.height),
                ) { resolvedAspectRatio = it }
            } else {
                if (isRemoteSvg && rawBmp != null) {
                    Log.w(ARTICLE_DEBUG_TAG, "remote SVG HD decode blank url=${block.url}")
                    rawBmp.recycle()
                    remoteSvgDecodeFailed = true
                }
                hdBitmap = null
            }
        }

        LaunchedEffect(
            block.url,
            fallbackAspectRatio,
            resolvedAspectRatio,
            safeAspectRatio
        ) {
            if (!BuildConfig.DEBUG) return@LaunchedEffect
            val logLine = buildString {
                append("image_ratio ")
                append("url=").append(block.url)
                append(" fallback=").append(
                    if (fallbackAspectRatio.isFinite()) {
                        String.format(java.util.Locale.ROOT, "%.3f", fallbackAspectRatio)
                    } else {
                        "png-wait"
                    },
                )
                append(" final=").append(
                    safeAspectRatio?.let { String.format(java.util.Locale.ROOT, "%.3f", it) } ?: "pending",
                )
            }
            if (logLine != lastImageRatioLog) {
                Log.d(ARTICLE_DEBUG_TAG, logLine)
                lastImageRatioLog = logLine
            }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            val imageBoundsHolder = remember(block.url) { ArticleImageWindowBoundsHolder() }
            var livePlaying by remember(block.url) { mutableStateOf(false) }
            val density = LocalDensity.current
            val liveBitmap = hdBitmap?.takeIf { !it.isRecycled }
            // SVG 按显示宽的倍数光栅，折回显示像素；位图图块已是后台裁好的实图。
            val svgRasterScale = if (isRemoteSvg) {
                ArticleSvgRenderer.articleSvgTargetWidthPx(svgSlotPx).toFloat() / svgSlotPx
            } else {
                1f
            }
            val declaredPx = ArticleImageBlockLayout.declaredContentWidthPx(block.url)
            val declaredSmall = declaredPx in 1..ArticleImageBlockLayout.INLINE_HTML_MAX_DIMENSION_PX
            val declaredContent = declaredPx > ArticleImageBlockLayout.INLINE_HTML_MAX_DIMENSION_PX
            val measuredWidth = liveBitmap?.let { (it.width / svgRasterScale).toInt() } ?: reportedWidth
            val measuredHeight = liveBitmap?.let { (it.height / svgRasterScale).toInt() } ?: reportedHeight
            val slotPx = if (
                declaredContent &&
                measuredWidth <= ArticleImageBlockLayout.INLINE_HTML_MAX_DIMENSION_PX
            ) {
                paneWidthPx.coerceAtLeast(1)
            } else {
                ArticleImageBlockLayout.slotWidthPx(
                    paneWidthPx,
                    block.width,
                    block.height,
                    measuredWidth,
                    measuredHeight,
                )
            }.let { width ->
                if (declaredSmall) minOf(width, declaredPx).coerceAtLeast(1) else width
            }
            val pendingSvg = isRemoteSvg && liveBitmap == null
            val plainImage = imageFailed || pendingSvg || isRemoteSvg || hidePngShadow ||
                declaredSmall ||
                slotPx <= ArticleImageBlockLayout.INLINE_HTML_MAX_DIMENSION_PX
            val imageShape = if (plainImage) {
                androidx.compose.ui.graphics.RectangleShape
            } else {
                articleImageShapeForSlot(slotPx, density)
            }
            val slotWidthModifier = if (pendingSvg) {
                Modifier.width(120.dp)
            } else if (paneWidthPx > 0 && slotPx in 1 until paneWidthPx) {
                with(density) { Modifier.width(slotPx.toDp()) }
            } else {
                Modifier.fillMaxWidth()
            }
            val failedAsVideo = remember(block.url, imageFailed) {
                if (imageFailed) {
                    VideoSourceResolver.resolve(block.url)
                        .takeUnless { it is VideoSource.Unsupported }
                } else {
                    null
                }
            }
            if (failedAsVideo != null) {
                ArticleImageExternalOpen(
                    label = "播放",
                    detail = "这段媒体在应用内播放",
                    icon = Icons.Default.PlayArrow,
                    cliId = "article.video.play.${block.url}",
                    onClick = {
                        launchFullscreenActivity(
                            context = imageContext,
                            blockId = blockId ?: block.url,
                            source = failedAsVideo,
                            coverUrl = null,
                            articlePageUrl = articleLink ?: currentArticle?.link,
                        )
                    },
                )
            } else if (imageFailed) {
                ArticleImageExternalOpen(
                    onClick = { onLinkClick?.invoke(block.url) },
                )
            } else DisableSelection {
            Box(
                modifier = slotWidthModifier
                    .then(
                        if (safeAspectRatio != null) {
                            Modifier.aspectRatio(safeAspectRatio)
                        } else {
                            Modifier.height(PngPendingSlotHeight)
                        },
                    )
                    .cliHit("article.gallery.open.${block.url}")
                    .onGloballyPositioned { coordinates ->
                        val bounds = coordinates.boundsInWindow().roundToIntRect()
                        // 位置没变但比例刚定下来时也要登记落点，所以位置和比例一起比。
                        if (imageBoundsHolder.bounds == bounds && imageBoundsHolder.anchorRatio == safeAspectRatio) {
                            return@onGloballyPositioned
                        }
                        imageBoundsHolder.bounds = bounds
                        imageBoundsHolder.anchorRatio = safeAspectRatio
                        val ratioForAnchor = safeAspectRatio ?: return@onGloballyPositioned
                        ArticleFullscreenGalleryAnchorRegistry.update(
                            ArticleFullscreenGalleryAnchorKeys.remoteImage(block.url),
                            bounds.toRectPx(),
                            ratioForAnchor,
                        )
                    }
                    .articleBlockViewportBand(
                        initialBand.first,
                        initialBand.second,
                        suspended = { ArticleImageViewportBandStore.isHeld(bandArticleLink) },
                    ) { near, inside ->
                        if (near != nearViewport) nearViewport = near
                        if (inside != inViewport) inViewport = inside
                        ArticleImageViewportBandStore.record(
                            bandArticleLink,
                            block.url,
                            imageContext.resources.configuration.orientation,
                            near,
                            inside,
                        )
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (plainImage) {
                                Modifier
                            } else {
                                // shadow 默认会把子级裁进形状层。HDR SurfaceView 在这层里会把同层角标打穿。
                                Modifier.shadow(
                                    6.dp,
                                    imageShape,
                                    clip = false,
                                    spotColor = Color.Black.copy(alpha = 0.2f),
                                )
                            },
                        ),
                ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (!canRenderImage || !offlineCoilWarmReady || !nearViewport) {
                        ArticleImageBlockPlaceholder()
                    } else {
                        val svgHdReady = !isLikelyGif &&
                            hdBitmap?.takeIf { !it.isRecycled } != null
                        val svgRevealAlpha by animateFloatAsState(
                            targetValue = if (svgHdReady) 1f else 0f,
                            animationSpec = tween(UnifiedContentFadeDurationMs, easing = FastOutSlowInEasing),
                            label = "articleSvgHdAlpha",
                        )
                        ArticleImageBlockContent(
                            url = block.url,
                            contentDescription = block.caption,
                            isAnimated = isLikelyGif,
                            loadPhase = loadPhase,
                            previewCacheKey = previewCacheKey,
                            paneWidthPx = paneWidthPx,
                            preferredReferer = preferredReferer,
                            allowLowMemoryDecode = !isRemoteSvg,
                            animationPlaying = animationPlaying,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val reveal = if (pixelsReady || isLikelyGif) 1f else 0f
                                    alpha = (if (svgHdReady) 1f - svgRevealAlpha else 1f) * reveal
                                },
                            onImageSizeResolved = { width, height ->
                                reportedWidth = width
                                reportedHeight = height
                                ArticleOpaqueCropCache.bitmap(block.url)?.let { hdBitmap = it }
                                hidePngShadow = ArticleOpaqueCropCache.get(block.url)?.hasTransparency == true ||
                                    ArticleOpaqueCropCache.bitmap(block.url) != null
                                updateImageAspectRatioIfNeeded(
                                    block,
                                    resolvedAspectRatio,
                                    ArticleImageBlockLayout.aspectRatioFromDecoded(block, width, height),
                                ) { resolvedAspectRatio = it }
                                pixelsReady = true
                                if (!decodeReported) {
                                    decodeReported = true
                                    onImageDecoded?.invoke()
                                }
                            },
                            onImageCached = if (isLikelyGif) null else ::scheduleImageCachePersist,
                            onImageLoadFailed = {
                                pixelsReady = true
                                imageFailed = true
                            },
                            livePlaying = livePlaying,
                            inViewport = inViewport,
                            pixelClip = if (plainImage) null else imageShape,
                        )
                        if (!isLikelyGif) {
                            hdBitmap?.takeIf { !it.isRecycled }?.let { bmp ->
                                androidx.compose.foundation.Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = block.caption,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer { alpha = svgRevealAlpha },
                                    contentScale = ContentScale.Fit,
                                )
                            }
                        }
                    }
                    if (remoteSvgDecodeFailed && hdBitmap == null && !isLikelyGif) {
                        Text(
                            text = "SVG 无法显示",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(16.dp),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(block.url) {
                            detectTapGestures(
                                // 单击进全屏、长按播实况，改尺寸时不得对调。
                                onTap = {
                                    onImageClick?.invoke(block.url, imageBoundsHolder.bounds)
                                },
                                onLongPress = { livePlaying = true },
                                onPress = {
                                    tryAwaitRelease()
                                    livePlaying = false
                                },
                            )
                        },
                )
            }
            }
            }
            block.captionSpans?.takeIf { it.isNotEmpty() }?.let { spans ->
                ArticleRichText(
                    spans = spans,
                    kind = DisplayTextKind.Description,
                    baseStyle = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                    onLinkClick = onLinkClick,
                    articleLink = articleLink,
                )
            } ?: block.caption?.takeIf { it.isNotBlank() }?.let { cap ->
                DisplayText(
                    text = cap,
                    kind = DisplayTextKind.Description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun ArticleImageExternalOpen(
    onClick: () -> Unit,
    label: String = "外部打开",
    detail: String = "此图片无法在应用内显示",
    icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.AutoMirrored.Filled.OpenInNew,
    cliId: String? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        com.xmankevin.lightspot.ui.article.ArticleListChromePortal(
            modifier = Modifier.size(com.xmankevin.lightspot.ui.unified.UnifiedCircleButtonHitSize),
        ) {
            UnifiedCircleButton(
                onClick = onClick,
                icon = icon,
                contentDescription = label,
                cliId = cliId,
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        DisplayText(
            text = label,
            kind = DisplayTextKind.Title,
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(4.dp))
        DisplayText(
            text = detail,
            kind = DisplayTextKind.Description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

internal fun articleImageShapeForSlot(
    slotPx: Int,
    density: androidx.compose.ui.unit.Density,
): androidx.compose.ui.graphics.Shape {
    val side = with(density) { slotPx.toDp() }
    val radius = minOf(com.xmankevin.lightspot.ui.unified.UnifiedCardCornerRadius, side / 2)
    return androidx.compose.foundation.shape.RoundedCornerShape(radius)
}

