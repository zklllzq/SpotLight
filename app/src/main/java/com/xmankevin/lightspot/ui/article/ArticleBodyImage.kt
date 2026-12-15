package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.data.article.peekArticleImageHdBitmap
import com.xmankevin.lightspot.data.article.putArticleImageHdBitmap

import com.xmankevin.lightspot.data.article.livephoto.LivePhotoArticleDetectCache
import com.xmankevin.lightspot.data.article.livephoto.LivePhotoSourceCache
import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.xmankevin.lightspot.data.image.HdrImageDetector
import com.xmankevin.lightspot.data.image.LongImageDisplayPolicy
import com.xmankevin.lightspot.data.image.HdrStillBitmapDecoder
import com.xmankevin.lightspot.data.media.LivePhotoDetectResult
import com.xmankevin.lightspot.data.media.LivePhotoDetector
import com.xmankevin.lightspot.data.media.LivePhotoOriginalBytes
import com.xmankevin.lightspot.data.media.LivePhotoPairedAssetResolver
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.ui.adaptive.LocalAdaptivePaneDrag
import com.xmankevin.lightspot.ui.business.UnifiedAnimatedImage
import com.xmankevin.lightspot.ui.business.UnifiedImage
import com.xmankevin.lightspot.ui.business.media.ArticleImagePipeline
import com.xmankevin.lightspot.ui.business.media.LocalArticleMedia
import com.xmankevin.lightspot.ui.unified.LocalHdrDisplayEnabled
import com.xmankevin.lightspot.ui.unified.LocalListScrollInProgress
import com.xmankevin.lightspot.ui.unified.LocalProgrammaticScrollInProgress
import com.xmankevin.lightspot.ui.unified.MediaCapabilityBadgeFlags
import com.xmankevin.lightspot.ui.unified.MediaCapabilityBadgeRow
import com.xmankevin.lightspot.ui.unified.ListItemFadeOutSpec
import com.xmankevin.lightspot.ui.unified.UnifiedContentFadeDurationMs
import com.xmankevin.lightspot.ui.unified.hdr.HdrImageSurfaceView
import com.xmankevin.lightspot.ui.unified.shouldRenderHdr
import com.xmankevin.lightspot.data.image.ArticleImageNoGainmapStore
import com.xmankevin.lightspot.data.image.ArticleImageCacheKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * 视口内原件解码最多两张同时进行。
 * 和首页封面预热不是同一条队列。滑动只挡住还没开始的视口外预取。
 */
private val ArticleImageOriginalPassSlots = Semaphore(permits = 2)

/**
 * 正文 [ArticleBlock.ImageBlock] 专用图片管线（静态 / GIF 共用三阶段策略）。
 *
 * 分层：
 * - [ArticleImageBlockLayout]：HTML / 解码宽高比数学
 * - 本文件：ratio 进程缓存、[ArticleImageLoadPhase]、占位 / loading、Coil preview 键、[ArticleImageBlockContent] 统一入口
 * - [NativeArticleRenderer] `ImageBlockView`：布局、SVG HD 叠层、错峰 decode 门控，只调用 [ArticleImageBlockContent]
 * - `UnifiedImage` / `UnifiedAnimatedImage`：正文 SDR 像素唯一入口（Cached / FirstLoad 都走它）。
 * - [LivePhotoStillHost]：实况 / HEIF 字节解码差异。HDR 只叠 Surface，禁止另开一套网络。
 */

// ---------------------------------------------------------------------------
// 加载阶段（静态图 / GIF 共用）
// ---------------------------------------------------------------------------

/**
 * 分割线拖动时冻结 Coil / HDR 解码宽：布局仍跟栏宽连续缩放，解码键不每像素重建。
 * [frozenWidthPx] ≤ 1 视为尚未首帧 layout，即使 dragging 也采用 live。
 */
internal fun resolveArticleImageDecodeWidthPx(
    liveWidthPx: Int,
    dragging: Boolean,
    frozenWidthPx: Int,
): Int {
    val live = liveWidthPx.coerceAtLeast(1)
    if (dragging && frozenWidthPx > 1) return frozenWidthPx
    return live
}

/** 跨栏宽 / 横竖 remount 仍展示上一帧图：hold 键用 URL，不用带宽度的 previewCacheKey。 */
internal fun articleImageStableHoldKey(url: String): String = url

internal data class ArticleImageDecodeWidth(
    val modifier: Modifier,
    val widthPx: Int,
)

/**
 * 用 [onSizeChanged] 发布解码宽。分割线拖动中冻结（不跟 live 栏宽换 Coil 键）；
 * 未拖动时跟 live，避免竖屏正文/返回动画被永远冻在首帧宽上再 scale。
 */
@Composable
internal fun rememberArticleImageDecodeWidth(): ArticleImageDecodeWidth {
    val published = remember { mutableIntStateOf(1) }
    val paneDrag = LocalAdaptivePaneDrag.current
    val modifier = Modifier.onSizeChanged { size ->
        val next = resolveArticleImageDecodeWidthPx(
            liveWidthPx = size.width,
            dragging = paneDrag.inProgress(),
            frozenWidthPx = published.intValue,
        )
        if (published.intValue != next) published.intValue = next
    }
    return ArticleImageDecodeWidth(modifier, published.intValue.coerceAtLeast(1))
}

// ---------------------------------------------------------------------------
// 统一入口：静态 / GIF × 三阶段。SDR 像素只走 UnifiedImage / UnifiedAnimatedImage。
// ---------------------------------------------------------------------------

@Composable
internal fun ArticleImageBlockContent(
    url: String,
    contentDescription: String?,
    isAnimated: Boolean,
    loadPhase: ArticleImageLoadPhase,
    previewCacheKey: String,
    paneWidthPx: Int,
    preferredReferer: String?,
    @Suppress("UNUSED_PARAMETER")
    allowLowMemoryDecode: Boolean,
    animationPlaying: Boolean,
    modifier: Modifier = Modifier,
    onImageSizeResolved: (Int, Int) -> Unit,
    onImageCached: ((String, String) -> Unit)? = null,
    livePlaying: Boolean = false,
    sdrModelOverride: String? = null,
    sdrDiskCacheKey: String? = null,
    onImageLoadFailed: () -> Unit = {},
    /** 与列表视口相交。视口外的一屏预取要等滑动停下再开始。 */
    inViewport: Boolean = true,
    /**
     * 圆角只裁像素层。角标必须留在这一层外面：
     * 裁切层里的 HDR SurfaceView 会把同层角标打穿，横屏右栏和转屏后都看不见。
     */
    pixelClip: Shape? = null,
) {
    val media = LocalArticleMedia.current
    val sidecarFetch = ArticleImagePipeline.sidecarFetchUrl(media, preferredReferer, url)
    val fetchUrl = remember(url, preferredReferer, sidecarFetch) {
        articleImageFetchUrl(url, preferredReferer, sidecarFetch)
    }
    val rememberedTiles = remember(url) { LongImageTileCache.peek(url) }
    var regionTiles by remember(url) { mutableStateOf(rememberedTiles) }
    var mediaLoaded by remember(url) {
        mutableStateOf(
            rememberedTiles != null ||
                (loadPhase == ArticleImageLoadPhase.Cached && !LongImageTileCache.isLong(url)),
        )
    }
    val imageFailures = LocalArticleImageFailures.current
    var loadFailed by remember(url, imageFailures) {
        mutableStateOf(imageFailures?.isFailed(url) == true)
    }
    val markLoadFailed = {
        imageFailures?.mark(url)
        loadFailed = true
    }
    var sharpLongPass by remember(url) {
        mutableStateOf(rememberedTiles != null || LongImageTileCache.isLong(url))
    }
    val diskCacheKey = remember(url) { ArticleImageCacheKeys.full(url) }
    val displayMemoryKey = previewCacheKey
    val reportDecoded: (Int, Int) -> Unit = { width, height ->
        if (width > 0 && height > 0) {
            val blurryLong = LongImageDisplayPolicy.frame(width, height, paneWidthPx) ==
                LongImageDisplayPolicy.Frame.Loading
            if (blurryLong) {
                sharpLongPass = true
                LongImageTileCache.markLong(url)
                if (regionTiles == null) mediaLoaded = false
            } else if (regionTiles == null) {
                mediaLoaded = true
                imageFailures?.clear(url)
                loadFailed = false
                com.xmankevin.lightspot.data.article.ArticleOpaqueCropCache.adopt(fetchUrl, url)
                onImageSizeResolved(width, height)
            }
        }
    }
    val showPlaceholder = loadPhase != ArticleImageLoadPhase.Cached
    val showLoadingIndicator = loadPhase != ArticleImageLoadPhase.Cached
    val crossfadeMs = if (loadPhase == ArticleImageLoadPhase.FirstLoad) {
        UnifiedContentFadeDurationMs
    } else {
        0
    }

    // 1.4.7.09 局部 HDR 门控：开关开 + 设备 capable + 非动图 + API 34+ 时走 per-layer HDR 路径
    val hdrDisplayEnabled = LocalHdrDisplayEnabled.current
    val isHdrCapable = ArticleImagePipeline.isHdrCapable(media)
    val shouldHdr = !isAnimated && shouldRenderHdr(hdrDisplayEnabled, isHdrCapable) &&
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE
    LaunchedEffect(url, shouldHdr) {
        android.util.Log.d("HdrGateDebug", "ArticleImageBlockContent url=$url hdrDisplayEnabled=$hdrDisplayEnabled isHdrCapable=$isHdrCapable isAnimated=$isAnimated shouldHdr=$shouldHdr")
    }
    LaunchedEffect(url, loadFailed) { if (loadFailed) onImageLoadFailed() }

    val liveDetectContext = LocalContext.current
    ArticleLongImageLoad(
        url = url,
        paneWidthPx = paneWidthPx,
        isAnimated = isAnimated,
        sidecarFetch = sidecarFetch,
        preferredReferer = preferredReferer,
        sharp = sharpLongPass,
        tilesReady = { regionTiles != null },
        failed = { loadFailed },
        onTiles = { tiles ->
            regionTiles = tiles
            sharpLongPass = true
            mediaLoaded = true
            imageFailures?.clear(url)
            loadFailed = false
            onImageSizeResolved(tiles.maxOf { it.width }, tiles.sumOf { it.height })
        },
        onFailed = { sharpLongPass = false },
        onMarkedLong = { sharpLongPass = true },
    )
    val listScrollBusy =
        LocalListScrollInProgress.current || LocalProgrammaticScrollInProgress.current
    var liveBytes by remember(url) { mutableStateOf(LivePhotoSourceCache.peek(url)?.stillBytes) }
    var liveDetection by remember(url) {
        mutableStateOf(LivePhotoSourceCache.peek(url)?.detection ?: LivePhotoArticleDetectCache.peek(url))
    }
    LaunchedEffect(url, liveDetection, paneWidthPx, mediaLoaded, isAnimated) {
        if (isAnimated || !mediaLoaded) return@LaunchedEffect
        ArticleImageNoGainmapStore.rememberPlainStillIfKnown(liveDetectContext, url, paneWidthPx, storeDisplay = false)
    }
    val inViewportNow = rememberUpdatedState(inViewport)
    val listScrollBusyNow = rememberUpdatedState(listScrollBusy)
    // 成对视频只登记在 sidecar 里，静图本身看不出来：有成对视频的不能凭普通静图记录跳过原件检测。
    val pairedVideoListed = remember(url, preferredReferer) {
        ArticleImagePipeline.sidecarPairedVideoUrl(media, preferredReferer, url) != null
    }
    var hdrBitmap by remember(url) {
        mutableStateOf(
            peekArticleImageHdBitmap(url)?.takeIf { HdrImageDetector.hasGainmap(it) && !it.isRecycled },
        )
    }
    var pairedVideoBytes by remember(url) {
        mutableStateOf(LivePhotoSourceCache.peek(url)?.videoBytes)
    }
    var decodedHasGainmap by remember(url) { mutableStateOf(hdrBitmap != null) }
    // 实况封面未就绪时必须保持 Coil 可见，否则 Host 空窗 + Coil alpha=0 → 滚动空白
    var liveCoverReady by remember(url) {
        mutableStateOf(
            LivePhotoSourceCache.peek(url)?.cover?.let { !it.isRecycled } == true,
        )
    }
    LaunchedEffect(url, isAnimated) {
        if (isAnimated) return@LaunchedEffect
        peekArticleImageHdBitmap(url)?.takeIf { HdrImageDetector.hasGainmap(it) && !it.isRecycled }?.let { cached ->
            hdrBitmap = cached
            decodedHasGainmap = true
            ArticleImageNoGainmapStore.confirmGainmap(url)
            LivePhotoSourceCache.peek(url)?.let { snap ->
                val cover = snap.cover
                if (cover == null || cover.isRecycled || !HdrImageDetector.hasGainmap(cover)) {
                    LivePhotoSourceCache.put(
                        url,
                        snap.copy(cover = cached, coverHasGainmap = true),
                    )
                }
                liveBytes = snap.stillBytes
                liveDetection = snap.detection
                pairedVideoBytes = snap.videoBytes
            }
            return@LaunchedEffect
        }
        ArticleImageNoGainmapStore.rememberPlainStillIfKnown(
            liveDetectContext,
            url,
            paneWidthPx,
            storeDisplay = false,
        )
        peekArticleImageHdBitmap(url)?.takeIf { HdrImageDetector.hasGainmap(it) && !it.isRecycled }?.let {
            hdrBitmap = it
            decodedHasGainmap = true
        }
        if (!pairedVideoListed && ArticleImageNoGainmapStore.isPlainStill(url)) return@LaunchedEffect
        LivePhotoSourceCache.peek(url)?.let { cached ->
            cached.cover?.takeIf { HdrImageDetector.hasGainmap(it) && !it.isRecycled }?.let {
                hdrBitmap = it
                decodedHasGainmap = true
            }
            // 封面还没好就挂宿主，会用截断后的 JPEG 再解一遍，把已有 gainmap 盖成普通静图。
            if (cached.cover != null) {
                liveBytes = cached.stillBytes
                liveDetection = cached.detection
                pairedVideoBytes = cached.videoBytes
                return@LaunchedEffect
            }
        }
        val known = LivePhotoArticleDetectCache.peek(url)
        val knownPlain = !pairedVideoListed && known != null && !known.isLive && !known.isHeifStill &&
            ArticleImageNoGainmapStore.contains(url)
        if (knownPlain) {
            liveDetection = known
            liveBytes = null
            return@LaunchedEffect
        }
        peekArticleImageHdBitmap(url)?.takeIf { HdrImageDetector.hasGainmap(it) && !it.isRecycled }?.let { cachedBmp ->
            if (known != null) {
                hdrBitmap = cachedBmp
                decodedHasGainmap = true
                liveDetection = known
                return@LaunchedEffect
            }
        }
        // 只有停在屏幕里的图才读原件。滑动中途不开始，滑停后也不把已经挂上、但在屏幕外的图一起读进来。
        snapshotFlow { inViewportNow.value to listScrollBusyNow.value }
            .first { (visible, busy) -> visible && !busy }
        // 视口里的这张从排队到解完都占着优先权，正文内嵌图的屏外预取在此期间不开新任务。
        ArticleInlineDecodeGate.withVisibleHdrPriority {
        ArticleImageOriginalPassSlots.withPermit {
            if (!pairedVideoListed && ArticleImageNoGainmapStore.isPlainStill(url)) return@withPermit
            val sidecarEntry = ArticleImagePipeline.sidecarEntry(media, preferredReferer, url)
            val originalRequest = LivePhotoOriginalBytes.LoadRequest(
                displayUrl = url,
                fetchUrl = sidecarEntry?.fetchUrl,
                preferredReferer = preferredReferer,
            )
            val pass = withContext(Dispatchers.IO) {
                val still = LivePhotoOriginalBytes.load(liveDetectContext, originalRequest) ?: return@withContext null
                val detected = LivePhotoDetector.detect(still, url)
                val decoded = HdrStillBitmapDecoder.decodePreservingGainmap(
                    still,
                    paneWidthPx.coerceAtLeast(1),
                )
                val hasGainmap = HdrImageDetector.hasGainmap(decoded)
                val embedded = detected.embeddedMp4Offset?.let { offset ->
                    if (offset in 1 until still.size - 32) still.copyOfRange(offset, still.size) else null
                }
                val paired = preferredReferer?.let { link ->
                    LivePhotoPairedAssetResolver.resolveVideoBytes(
                        context = liveDetectContext,
                        articleLink = link,
                        displayImageUrl = url,
                        preferredReferer = preferredReferer,
                    )
                }
                val video = paired ?: embedded
                val hdrVideo = video?.let { LivePhotoDetector.looksLikeHdrVideo(it, 0) } == true
                val keepCover = decoded?.takeIf { !it.isRecycled }
                if (hasGainmap && keepCover != null) {
                    putArticleImageHdBitmap(url, keepCover)
                    ArticleImageNoGainmapStore.confirmGainmap(url)
                }
                if (detected.isLive || detected.isHeifStill) {
                    val ratio = keepCover?.takeIf { it.height > 0 }?.let { it.width.toFloat() / it.height }
                    LivePhotoSourceCache.put(
                        url,
                        LivePhotoSourceCache.Snapshot(
                            stillBytes = still,
                            videoBytes = video,
                            detection = detected,
                            cover = keepCover,
                            hdrVideo = hdrVideo,
                            coverHasGainmap = hasGainmap,
                            stillAspectRatio = ratio,
                        ),
                    )
                } else if (!hasGainmap) {
                    if (keepCover != null && !keepCover.isRecycled) keepCover.recycle()
                    val kept = peekArticleImageHdBitmap(url)?.let {
                        HdrImageDetector.hasGainmap(it) && !it.isRecycled
                    } == true
                    if (!kept) ArticleImageNoGainmapStore.mark(url)
                }
                LivePhotoArticleDetectCache.put(url, detected)
                ArticleOriginalPass(detected, video, keepCover?.takeIf { hasGainmap || detected.isLive || detected.isHeifStill })
            } ?: return@withPermit
            liveDetection = pass.detection
            pairedVideoBytes = pass.videoBytes
            if (pass.detection.isLive || pass.detection.isHeifStill) {
                liveBytes = LivePhotoSourceCache.peek(url)?.stillBytes
                pass.bitmap?.let { frame ->
                    if (HdrImageDetector.hasGainmap(frame)) {
                        hdrBitmap = frame
                        decodedHasGainmap = true
                    }
                }
                if (LivePhotoSourceCache.peek(url)?.cover != null) liveCoverReady = true
            } else {
                liveBytes = null
                pass.bitmap?.let { frame ->
                    if (HdrImageDetector.hasGainmap(frame)) {
                        hdrBitmap = frame
                        decodedHasGainmap = true
                    }
                }
            }
        }
        }
    }
    val cachedLive = LivePhotoSourceCache.peek(url)
    val sidecarPairedVideoUrl = ArticleImagePipeline.sidecarPairedVideoUrl(media, preferredReferer, url)
    val isHeifStill = liveDetection?.isHeifStill == true
    val hasMotionAsset = liveDetection?.embeddedMp4Offset != null ||
        cachedLive?.videoBytes != null ||
        !sidecarPairedVideoUrl.isNullOrBlank()
    val isLivePhoto = (liveDetection?.isLive == true && (hasMotionAsset || isHeifStill)) ||
        (isHeifStill && hasMotionAsset)
    val flags = MediaCapabilityBadgeFlags.resolve(
        isVideoComponent = false,
        willRenderHdr = MediaCapabilityBadgeFlags.willRenderHdrStill(shouldHdr, decodedHasGainmap),
        isLivePhoto = isLivePhoto,
    )
    val liveHostActive =
        (isLivePhoto || isHeifStill) && liveBytes != null && liveDetection != null
    var hostFlags by remember(url) { mutableStateOf<MediaCapabilityBadgeFlags?>(null) }
    val reportedHostFlags = hostFlags
    val shownFlags = if (liveHostActive && reportedHostFlags != null) reportedHostFlags else flags
    // 已经有增益图就直接盖住普通图。第一次从普通图换成 HDR 时只淡这一层，不改尺寸、不改亮度爬升。
    val sdrCover = remember(url) { Animatable(if (hdrBitmap != null) 0f else 1f) }

    Box(modifier.fillMaxSize()) {
        val hideSdrCoil = liveHostActive && liveCoverReady
        val hideSdrForHdrStill = shouldHdr && hdrBitmap != null && !isLivePhoto && !isHeifStill
        LaunchedEffect(hideSdrForHdrStill) {
            if (hideSdrForHdrStill) {
                if (sdrCover.value > 0f) sdrCover.animateTo(0f, ListItemFadeOutSpec)
            } else {
                sdrCover.snapTo(1f)
            }
        }
        Box(
            Modifier
                .fillMaxSize()
                .then(if (pixelClip != null) Modifier.clip(pixelClip) else Modifier),
        ) {
        // 仅当实况封面或 HDR 表面已经有像素时才藏 Coil。宿主空窗时禁止藏。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = when {
                        hideSdrForHdrStill -> sdrCover.value
                        hideSdrCoil || (sharpLongPass && regionTiles == null) -> 0f
                        else -> 1f
                    }
                },
        ) {
        if (loadFailed && regionTiles == null && !mediaLoaded) {
            ArticleImageLoadFailedLabel()
        } else if (showPlaceholder && !mediaLoaded && regionTiles == null) {
            ArticleImageBlockPlaceholder()
        }
        val shownTiles = regionTiles
        if (shownTiles != null) {
            ArticleLongImageTiles(shownTiles, contentDescription, Modifier.fillMaxSize())
        } else if (!sharpLongPass) {
        val networkModel = resolveArticleImageBlockDataModel(fetchUrl)
        val sdrModel = sdrModelOverride ?: networkModel
        val sdrDiskKey = sdrDiskCacheKey ?: diskCacheKey
        if (isAnimated) {
            UnifiedAnimatedImage(
                model = networkModel,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
                animationPlaying = animationPlaying,
                loadingContent = {},
                onImageSizeResolved = reportDecoded,
                memoryCacheKeyOverride = displayMemoryKey,
                diskCacheKeyOverride = diskCacheKey,
                preferredReferer = preferredReferer,
                maxDecodeWidthPx = paneWidthPx,
                onImageCached = onImageCached,
                onImageLoadFailed = markLoadFailed,
            )
        } else {
            UnifiedImage(
                model = sdrModel,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
                loadingBackgroundColor = MaterialTheme.colorScheme.surfaceVariant,
                loadingContent = {},
                onImageSizeResolved = reportDecoded,
                memoryCacheKeyOverride = displayMemoryKey,
                diskCacheKeyOverride = sdrDiskKey,
                preferredReferer = preferredReferer,
                enableDataUriCache = false,
                maxDecodeWidthPx = paneWidthPx,
                allowLowMemoryDecode = false,
                crossfadeDurationMs = crossfadeMs,
                onImageCached = onImageCached,
                onImageLoadFailed = markLoadFailed,
                detectTransparentPadding = true,
            )
        }
        }
        }
        val hdrFrame = hdrBitmap
        if (shouldHdr && hdrFrame != null && regionTiles == null && !isLivePhoto && !isHeifStill) {
            ArticleImageBlockHdrImage(
                bitmap = hdrFrame,
                modifier = Modifier.fillMaxSize(),
                onDecodedBitmap = { bmp ->
                    decodedHasGainmap = HdrImageDetector.hasGainmap(bmp)
                },
            )
        }
        if (showLoadingIndicator || sharpLongPass) {
            ArticleImageBlockLoadingIndicator(visible = !mediaLoaded && !loadFailed)
        }
        val liveBytesNow = liveBytes
        val liveDetectionNow = liveDetection
        if ((isLivePhoto || isHeifStill) && liveBytesNow != null && liveDetectionNow != null) {
            LivePhotoStillHost(
                bytes = liveBytesNow,
                detection = liveDetectionNow,
                playing = livePlaying,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
                contentDescription = contentDescription,
                showLongPressHint = false,
                showCapabilityBadges = false,
                maxDecodeWidthPx = paneWidthPx,
                sourceId = url,
                videoBytes = pairedVideoBytes ?: cachedLive?.videoBytes,
                onCoverReady = { bmp ->
                    liveCoverReady = !bmp.isRecycled
                    if (HdrImageDetector.hasGainmap(bmp)) {
                        decodedHasGainmap = true
                    }
                },
                onCapabilityFlags = { hostFlags = it },
            )
        }
        }
        MediaCapabilityBadgeRow(
            flags = shownFlags,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
                .zIndex(2f),
        )
    }
}

private data class ArticleOriginalPass(
    val detection: LivePhotoDetectResult,
    val videoBytes: ByteArray?,
    val bitmap: Bitmap?,
)

/**
 * 正文 HDR 叠层只挂已经保过 gainmap 的那一张位图。
 * 不在这里再解码，也不在没有位图时盖住 Coil。
 */
@Composable
private fun ArticleImageBlockHdrImage(
    bitmap: Bitmap,
    modifier: Modifier = Modifier,
    onDecodedBitmap: (Bitmap?) -> Unit = {},
) {
    LaunchedEffect(bitmap) {
        onDecodedBitmap(bitmap)
    }
    if (HdrImageDetector.hasGainmap(bitmap)) {
        HdrImageSurfaceView(
            bitmap = bitmap,
            surfaceKey = bitmap,
            modifier = modifier,
        )
    }
}
