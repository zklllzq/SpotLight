package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.data.article.peekArticleImageHdBitmap
import com.xmankevin.lightspot.data.article.putArticleImageHdBitmap

import com.xmankevin.lightspot.data.article.livephoto.LivePhotoArticleDetectCache
import com.xmankevin.lightspot.data.article.livephoto.LivePhotoSourceCache
import android.graphics.Bitmap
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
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
import com.xmankevin.lightspot.ui.unified.UnifiedContentFadeDurationMs
import com.xmankevin.lightspot.ui.unified.hdr.HdrImageSurfaceView
import com.xmankevin.lightspot.ui.unified.shouldRenderHdr
import com.xmankevin.lightspot.data.image.ArticleImageNoGainmapStore
import com.xmankevin.lightspot.data.image.ArticleImageCacheKeys
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** 列表/回顶动画进行中禁止抢跑 Live 探测与 HDR soft-decode，避免 GC 打断弹簧。 */
internal const val ArticleImageHeavyWorkQuietMs = 320L

private val ArticleImageHdrSoftDecodeSlots = Semaphore(permits = 1)

/** 正文实况探测全局限 1：ifanr 多图同时读原件会打爆 young GC。 */
private val ArticleImageLiveDetectSlots = Semaphore(permits = 1)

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
 * 正文 [ImageBlock] 加载阶段。
 *
 * - [Cached]：已成功解码过 → AsyncImage 直出，无 placeholder / loading / crossfade
 * - [FirstLoadReliableHtml]：HTML 有可信块级宽高 → 首次加载 + loading，无 crossfade
 * - [FirstLoad]：完整首次路径 → placeholder + loading + crossfade
 */
internal enum class ArticleImageLoadPhase {
    Cached,
    FirstLoadReliableHtml,
    FirstLoad,
}

internal fun resolveArticleImageLoadPhase(
    cachedRatio: Float?,
    hasReliableHtmlRatio: Boolean,
    repositoryCached: Boolean = false,
): ArticleImageLoadPhase = when {
    cachedRatio != null || repositoryCached -> ArticleImageLoadPhase.Cached
    hasReliableHtmlRatio -> ArticleImageLoadPhase.FirstLoadReliableHtml
    else -> ArticleImageLoadPhase.FirstLoad
}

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
    var loadFailed by remember(url) { mutableStateOf(false) }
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
            loadFailed = false
            onImageSizeResolved(tiles.maxOf { it.width }, tiles.sumOf { it.height })
        },
        onFailed = { loadFailed = true },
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
    LaunchedEffect(url, mediaLoaded, isAnimated, listScrollBusy) {
        if (isAnimated || !mediaLoaded) return@LaunchedEffect
        // 先等磁盘记录 / 文件头核对完：同帧并行时普通静图会白读一次原件做实况检测。
        ArticleImageNoGainmapStore.rememberPlainStillIfKnown(liveDetectContext, url, paneWidthPx, storeDisplay = false)
        if (ArticleImageNoGainmapStore.isPlainStill(url)) return@LaunchedEffect
        val sourceCached = LivePhotoSourceCache.peek(url)
        if (sourceCached != null) {
            liveBytes = sourceCached.stillBytes
            liveDetection = sourceCached.detection
            return@LaunchedEffect
        }
        LivePhotoArticleDetectCache.peek(url)?.let { cached ->
            liveDetection = cached
            // 非实况/非 HEIF：仅有检测结果，无原字节（刻意不常驻）
            if (!cached.isLive && !cached.isHeifStill) {
                liveBytes = null
                return@LaunchedEffect
            }
        }
        // 滑动 / 回顶动画期间禁止读原件+探测；等空闲再 quiet，避免 GC 打断弹簧
        if (listScrollBusy) return@LaunchedEffect
        delay(ArticleImageHeavyWorkQuietMs)
        ArticleImageLiveDetectSlots.withPermit {
            var loaded: ByteArray? = null
            var detected: LivePhotoDetectResult? = null
            val sidecarEntry = ArticleImagePipeline.sidecarEntry(media, preferredReferer, url)
            val originalRequest = LivePhotoOriginalBytes.LoadRequest(
                displayUrl = url,
                fetchUrl = sidecarEntry?.fetchUrl,
                preferredReferer = preferredReferer,
            )
            withContext(Dispatchers.IO) {
                // 磁盘原件可能略晚于 Coil 首帧；最多 2 次短等，禁止 8×150ms 放大进页抖动
                repeat(2) { attempt ->
                    loaded = LivePhotoOriginalBytes.load(liveDetectContext, originalRequest)
                    if (loaded != null) {
                        detected = LivePhotoDetector.detect(loaded!!, url)
                        return@withContext
                    }
                    if (attempt < 1) delay(200)
                }
            }
            val still = loaded
            val result = detected
            if (still == null || result == null) return@withPermit
            LivePhotoArticleDetectCache.put(url, result)
            liveDetection = result
            if (result.isLive || result.isHeifStill) {
                val pairedVideo = preferredReferer?.let { link ->
                    LivePhotoPairedAssetResolver.resolveVideoBytes(
                        context = liveDetectContext,
                        articleLink = link,
                        displayImageUrl = url,
                        preferredReferer = preferredReferer,
                    )
                }
                LivePhotoSourceCache.put(
                    url,
                    LivePhotoSourceCache.Snapshot(
                        stillBytes = still,
                        videoBytes = pairedVideo,
                        detection = result,
                        cover = null,
                        hdrVideo = false,
                        coverHasGainmap = false,
                    ),
                )
                liveBytes = still
            } else {
                // 普通静图：丢弃原件引用，让 GC 回收；角标只靠 DetectCache
                liveBytes = null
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
    var decodedHasGainmap by remember(url) { mutableStateOf(false) }
    // 实况封面未就绪时必须保持 Coil 可见，否则 Host 空窗 + Coil alpha=0 → 滚动空白
    var liveCoverReady by remember(url) {
        mutableStateOf(
            cachedLive?.cover != null && !cachedLive.cover.isRecycled,
        )
    }
    val flags = MediaCapabilityBadgeFlags.resolve(
        isVideoComponent = false,
        willRenderHdr = MediaCapabilityBadgeFlags.willRenderHdrStill(shouldHdr, decodedHasGainmap),
        isLivePhoto = isLivePhoto,
    )

    Box(modifier.fillMaxSize()) {
        val liveHostActive =
            (isLivePhoto || isHeifStill) && liveBytes != null && liveDetection != null
        val hideSdrCoil = liveHostActive && liveCoverReady
        // 仅当 Live 宿主已有封面像素时才藏 Coil；禁止「宿主已挂但 cover=null」整图空白
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (hideSdrCoil || (sharpLongPass && regionTiles == null)) 0f else 1f },
        ) {
        if (showPlaceholder && !mediaLoaded && regionTiles == null) {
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
                onImageLoadFailed = { loadFailed = true },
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
                onImageLoadFailed = { loadFailed = true },
                detectTransparentPadding = true,
            )
        }
        }
        }
        if (shouldHdr && mediaLoaded && regionTiles == null && !isLivePhoto && !isHeifStill && !listScrollBusy) {
            ArticleImageBlockHdrImage(
                url = url,
                contentDescription = contentDescription,
                previewCacheKey = previewCacheKey,
                paneWidthPx = paneWidthPx,
                preferredReferer = preferredReferer,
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
                maxDecodeWidthPx = paneWidthPx,
                sourceId = url,
                videoBytes = cachedLive?.videoBytes,
                onCoverReady = { bmp ->
                    liveCoverReady = !bmp.isRecycled
                    if (HdrImageDetector.hasGainmap(bmp)) {
                        decodedHasGainmap = true
                    }
                },
            )
        } else {
            MediaCapabilityBadgeRow(
                flags = flags,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp),
            )
        }
    }
}

/**
 * 1.4.7.09 正文 HDR 叠层（不是像素主路径）。
 *
 * painter 始终负责 SDR 像素。本层只做：
 * 1. 软 bitmap 解码（Coil allowHardware=false；禁止 Repository Base64 整图）
 * 2. [HdrImageDetector.hasGainmap] → 仅有 gainmap 才进 HD 缓存并叠 Surface
 * 3. 无 gainmap 记入负缓存，禁止反复 soft-decode
 *
 * 禁止在无 bitmap / 无 gainmap 时画占位盖住 painter（否则 Coil 失败正文会一直空白）。
 * HTTP 由 UnifiedImage 独占；本层只读仓库原图或同一 [ArticleImageCacheKeys.full] 磁盘条目。
 */
@Composable
private fun ArticleImageBlockHdrImage(
    url: String,
    contentDescription: String?,
    previewCacheKey: String,
    paneWidthPx: Int,
    preferredReferer: String?,
    modifier: Modifier = Modifier,
    onDecodedBitmap: (Bitmap?) -> Unit = {},
    io: CoroutineDispatcher = Dispatchers.IO,
) {
    val context = LocalContext.current
    // 跨横竖 remount：先吃 HD 缓存，避免 bitmap 清空导致 HDR Surface 重挂闪一下
    var bitmap by remember(url) {
        mutableStateOf(peekArticleImageHdBitmap(url))
    }
    var retried by remember(url) { mutableStateOf(false) }
    LaunchedEffect(bitmap) {
        onDecodedBitmap(bitmap)
    }

    val media = LocalArticleMedia.current
    LaunchedEffect(url, previewCacheKey, paneWidthPx, retried, preferredReferer) {
        if (ArticleImageNoGainmapStore.contains(url)) return@LaunchedEffect
        val sidecarFetch = ArticleImagePipeline.sidecarFetchUrl(media, preferredReferer, url)
        val fetchUrl = articleImageFetchUrl(url, preferredReferer, sidecarFetch)
        val cached = peekArticleImageHdBitmap(url)
        if (cached != null && HdrImageDetector.hasGainmap(cached)) {
            bitmap = cached
            return@LaunchedEffect
        }
        ArticleInlineDecodeGate.withVisibleHdrPriority {
            ArticleInlineDecodeGate.awaitQuiet(ArticleImageHeavyWorkQuietMs)
            try {
                ArticleImageHdrSoftDecodeSlots.withPermit {
                    // 禁止 Repository Base64 整图 soft-decode（多图 × 数 MB → young GC 数百 MB）。
                    // 与 Main 一致：Coil http/磁盘 + allowHardware=false，限并发 1。
                    if (bitmap != null && HdrImageDetector.hasGainmap(bitmap)) {
                        return@LaunchedEffect
                    }
                    if (ArticleImageNoGainmapStore.contains(url)) return@LaunchedEffect
                    val heifBmp = withContext(io) {
                        val originalBytes = LivePhotoOriginalBytes.load(
                            context,
                            LivePhotoOriginalBytes.LoadRequest(
                                displayUrl = url,
                                fetchUrl = sidecarFetch,
                                preferredReferer = preferredReferer,
                            ),
                        )
                        if (originalBytes != null && HdrStillBitmapDecoder.looksLikeHeif(originalBytes)) {
                            HdrStillBitmapDecoder.decodePreservingGainmap(
                                originalBytes,
                                paneWidthPx.coerceAtLeast(720),
                            )
                        } else {
                            null
                        }
                    }
                    if (heifBmp != null && HdrImageDetector.hasGainmap(heifBmp)) {
                        bitmap = heifBmp
                        putArticleImageHdBitmap(url, heifBmp)
                        return@withPermit
                    }
                    val request = ImageRequest.Builder(context)
                        .data(fetchUrl)
                        .memoryCacheKey("$previewCacheKey-hdr-soft")
                        .diskCacheKey(ArticleImageCacheKeys.full(url))
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .networkCachePolicy(CachePolicy.ENABLED)
                        .allowHardware(false)
                        .size(Size.ORIGINAL)
                        .apply {
                            if (!retried && preferredReferer != null && fetchUrl.startsWith("http", ignoreCase = true)) {
                                httpHeaders(
                                    NetworkHeaders.Builder()
                                        .set("Referer", preferredReferer)
                                        .set(
                                            "User-Agent",
                                            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36",
                                        )
                                        .build(),
                                )
                            }
                        }
                        .build()
                    val result = withContext(io) { SingletonImageLoader.get(context).execute(request) }
                    val bmp = result.image?.toBitmap()
                    val hasGainmap = HdrImageDetector.hasGainmap(bmp)
                    android.util.Log.i(
                        "HdrGateDebug",
                        "hdrOverlay coil url=$fetchUrl ok=${bmp != null} gainmap=$hasGainmap",
                    )
                    if (bmp != null && hasGainmap) {
                        bitmap = bmp
                        putArticleImageHdBitmap(url, bmp)
                    } else if (bmp != null) {
                        // 无 gainmap：禁止把 soft SDR 塞进 HD 缓存；下次跳过 soft-decode。
                        // 实况 / HEIF 不记小图，避免盖住实况和增益图。
                        ArticleImageNoGainmapStore.addDecoded(url)
                        ArticleImageNoGainmapStore.rememberPlainStill(context, url, paneWidthPx, storeDisplay = false)
                        if (bitmap == null || !HdrImageDetector.hasGainmap(bitmap)) {
                            bitmap = null
                        }
                    } else if (!retried && preferredReferer != null && url.startsWith("http", ignoreCase = true)) {
                        retried = true
                    }
                }
            } catch (e: Throwable) {
                android.util.Log.w("HdrGateDebug", "hdrOverlay decode failed url=$url ${e.message}")
                if (!retried && preferredReferer != null && url.startsWith("http", ignoreCase = true)) {
                    retried = true
                }
            }
        }
    }

    val bmp = bitmap
    if (bmp != null && HdrImageDetector.hasGainmap(bmp)) {
        HdrImageSurfaceView(
            bitmap = bmp,
            surfaceKey = url,
            modifier = modifier,
        )
    }
}
