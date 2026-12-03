package com.xmankevin.lightspot.ui.screens

import android.content.Context
import android.view.GestureDetector
import com.xmankevin.lightspot.data.media.LivePhotoDetector
import com.xmankevin.lightspot.data.media.LivePhotoOriginalBytes
import com.xmankevin.lightspot.data.media.LivePhotoPairedAssetResolver
import com.xmankevin.lightspot.ui.article.FULLSCREEN_ZOOM_THRESHOLD
import com.xmankevin.lightspot.ui.article.LivePhotoStillHost
import com.xmankevin.lightspot.ui.article.LongImageFullscreenPage
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.util.article.setCoilAnimatablePlaying
import com.xmankevin.lightspot.data.model.ArticleMediaGalleryItem
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.appcompat.R as AppCompatR
import androidx.appcompat.view.ContextThemeWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.xmankevin.lightspot.ui.article.livePhotoPlayingPagerSwipe
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.viewinterop.AndroidView
import android.graphics.drawable.BitmapDrawable
import androidx.compose.material3.CircularProgressIndicator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.core.view.doOnDetach
import com.github.chrisbanes.photoview.PhotoView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

@Composable
internal fun FullscreenGalleryForeground(
    pagerState: PagerState,
    pagerSwipeEnabled: MutableState<Boolean>,
    heroProgress: Float,
    overlayViewportWidthPx: Int,
    overlayViewportHeightPx: Int,
    pages: List<ArticleMediaGalleryItem>,
    snapshotSourceBlocks: List<ArticleBlock>?,
    decodedByPage: SnapshotStateMap<Int, FullscreenPageImage>,
    fullscreenDecodeGeneration: Int,
    context: Context,
    preferredReferer: String?,
    articleMedia: com.xmankevin.lightspot.ui.business.media.ArticleMediaFacade,
    inHeroPhase: Boolean,
    livePlayHoldActive: MutableState<Boolean>,
    livePlaying: MutableState<Boolean>,
    liveVideoHasFirstFrame: MutableState<Boolean>,
    liveBytes: MutableState<ByteArray?>,
    liveDetection: MutableState<com.xmankevin.lightspot.data.media.LivePhotoDetectResult?>,
    isLivePhoto: MutableState<Boolean>,
    articleLink: String?,
    hdrDisplayEnabled: Boolean,
) {
    var livePlayHoldActive by livePlayHoldActive
    var livePlaying by livePlaying
    var liveVideoHasFirstFrame by liveVideoHasFirstFrame
    var pagerSwipeEnabled by pagerSwipeEnabled
    var liveBytes by liveBytes
    var liveDetection by liveDetection
    var isLivePhoto by isLivePhoto
    val currentPageState = rememberUpdatedState(pagerState.currentPage)
    var liveOffset by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    val livePlayingNow = rememberUpdatedState(livePlaying)
    val pagerSwipeNow = rememberUpdatedState(pagerSwipeEnabled)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .livePhotoPlayingPagerSwipe(
                pagerState = pagerState,
                pageCount = pages.size,
                scope = scope,
                active = { livePlayingNow.value && pagerSwipeNow.value },
                onHorizontalDragStart = {
                    livePlaying = false
                    livePlayHoldActive = false
                    liveVideoHasFirstFrame = false
                },
            ),
    ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                userScrollEnabled = pagerSwipeEnabled && heroProgress >= 0.99f,
                // 1.4.7.09：预加载相邻页，避免画廊混杂翻到下一页才异步解码导致 loading 等待（本地大图尤其明显）
                beyondViewportPageCount = 1
            ) { page ->
                val viewportWidthPx = overlayViewportWidthPx
                val viewportHeightPx = overlayViewportHeightPx
                val pageItem = pages[page]
                val sourceBlocksSize = snapshotSourceBlocks?.size ?: -1
                when (pageItem) {
                    is ArticleMediaGalleryItem.RemoteImage -> {
                        val (effectUrl, effectPage) = fullscreenRemoteImageLaunchedEffectKey(pageItem.url, page)
                        LaunchedEffect(effectUrl, effectPage, fullscreenDecodeGeneration) {
                            val existing = decodedByPage[page]
                            if (existing is FullscreenPageImage.LongTiles &&
                                existing.tiles.isNotEmpty() &&
                                existing.tiles.none { it.isRecycled }
                            ) {
                                return@LaunchedEffect
                            }
                            if (existing is FullscreenPageImage.StaticBitmap &&
                                !existing.provisional &&
                                !existing.bitmap.isRecycled &&
                                com.xmankevin.lightspot.data.image.LongImageDisplayPolicy.acceptsAsFinal(
                                    existing.bitmap.width,
                                    existing.bitmap.height,
                                    viewportWidthPx,
                                )
                            ) {
                                return@LaunchedEffect
                            }
                            if (existing is FullscreenPageImage.AnimatedDrawable) return@LaunchedEffect
                            // 预览种图留着当首帧，原图到了由 commit 替换并回收。
                            if (existing is FullscreenPageImage.StaticBitmap && !existing.provisional) {
                                existing.recycleIfBitmap()
                                decodedByPage.remove(page)
                            }
                            val loaded = withContext(Dispatchers.IO) {
                                loadFullscreenRemoteImage(
                                    context,
                                    pageItem.url,
                                    preferredReferer,
                                    articleMedia,
                                    viewportWidthPx,
                                    isFocused = { currentPageState.value == page },
                                )
                            }
                            commitFullscreenPageImage(decodedByPage, page, loaded)
                        }
                    }
                    is ArticleMediaGalleryItem.InlineSvg -> {
                        val svgEffectKey = fullscreenSvgImageLaunchedEffectKey(
                            pageItem.link,
                            pageItem.blockIndex,
                            page,
                            sourceBlocksSize,
                        )
                        LaunchedEffect(svgEffectKey, fullscreenDecodeGeneration) {
                            val existing = decodedByPage[page]
                            if (existing is FullscreenPageImage.StaticBitmap && !existing.bitmap.isRecycled) {
                                return@LaunchedEffect
                            }
                            if (existing is FullscreenPageImage.AnimatedDrawable) return@LaunchedEffect
                            if (existing is FullscreenPageImage.StaticBitmap) {
                                existing.recycleIfBitmap()
                                decodedByPage.remove(page)
                            }
                            val loaded = withContext(Dispatchers.IO) {
                                loadFullscreenInlineSvg(context, snapshotSourceBlocks, pageItem, articleMedia)
                            }
                            commitFullscreenPageImage(decodedByPage, page, loaded)
                        }
                    }
                }
                val pageImage = decodedByPage[page]
                    ?: (pageItem as? ArticleMediaGalleryItem.RemoteImage)?.url?.let { url ->
                        com.xmankevin.lightspot.ui.article.LongImageTileCache.peek(url)
                            ?.takeIf { tiles -> tiles.isNotEmpty() && tiles.none { it.isRecycled } }
                            ?.let { FullscreenPageImage.LongTiles(it) }
                    }
                // loading spinner 延迟 ~120ms 才显示：HD 缓存命中/快速解码时首帧即到位，避免闪一下 spinner。
                var showSpinner by remember(page) { mutableStateOf(false) }
                LaunchedEffect(page, pageImage) {
                    if (pageImage == null) {
                        delay(120)
                        if (decodedByPage[page] == null) showSpinner = true
                    } else {
                        showSpinner = false
                    }
                }
                if (pageImage == null) {
                    android.util.Log.i("LightSpot/FullscreenLoad", "page=$page spinner pageImage=null showSpinner=$showSpinner")
                    // hero / 解码前禁止铺黑底：否则会盖住正文原图，表现为「原图变黑再进全屏」
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        if (showSpinner && heroProgress >= 0.99f) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(40.dp),
                                strokeWidth = 3.dp,
                                color = androidx.compose.ui.graphics.Color.White
                            )
                        }
                    }
                } else if (pageImage is FullscreenPageImage.LongTiles) {
                    LongImageFullscreenPage(
                        tiles = pageImage.tiles,
                        onZoomedChange = { zoomed ->
                            if (page == currentPageState.value && pagerSwipeEnabled != !zoomed) {
                                pagerSwipeEnabled = !zoomed
                            }
                        },
                    )
                } else {
                    val pageIndex = page
                    AndroidView(
                        factory = { ctx ->
                            val themedCtx = ContextThemeWrapper(ctx, AppCompatR.style.Theme_AppCompat_Light_NoActionBar)
                            // 恢复 FrameLayout 触摸转发（e32b9900 前稳定方案）：避免 PhotoView 与 HorizontalPager/Dialog 抢触摸致卡死。
                            android.widget.FrameLayout(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                                val frame = this
                                val photoView = PhotoView(themedCtx).apply {
                                    layoutParams = android.widget.FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                    )
                                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                                    configureFullscreenPhotoView(this) { currentScale ->
                                        if (pageIndex == currentPageState.value) {
                                            val enabled = isImagePagerSwipeEnabled(
                                                currentScale,
                                                minimumScale,
                                            )
                                            if (pagerSwipeEnabled != enabled) {
                                                pagerSwipeEnabled = enabled
                                            }
                                            val img = decodedByPage[pageIndex]
                                            val bmp = (img as? FullscreenPageImage.StaticBitmap)?.bitmap
                                            syncFullscreenHdrStillUnderlay(
                                                container = frame,
                                                photoView = this,
                                                bitmap = bmp,
                                                livePlaying = livePlaying,
                                                hdrDisplayEnabled = hdrDisplayEnabled,
                                                inHeroPhase = inHeroPhase,
                                                videoHasFirstFrame = liveVideoHasFirstFrame,
                                            )
                                        }
                                    }
                                    setOnDoubleTapListener(
                                        object : GestureDetector.OnDoubleTapListener {
                                            override fun onSingleTapConfirmed(e: MotionEvent): Boolean = false
                                            override fun onDoubleTapEvent(e: MotionEvent): Boolean = false
                                            override fun onDoubleTap(e: MotionEvent): Boolean {
                                                val s = scale
                                                if (isImagePagerSwipeEnabled(s)) {
                                                    setScale(mediumScale.coerceAtLeast(minimumScale), e.x, e.y, true)
                                                } else {
                                                    setScale(minimumScale, e.x, e.y, true)
                                                }
                                                return true
                                            }
                                        },
                                    )
                                    doOnDetach { setImageDrawable(null) }
                                }
                                addView(photoView)
                                isClickable = true
                                setOnTouchListener { v, event ->
                                    photoView.onTouchEvent(event)
                                    if (event.actionMasked == android.view.MotionEvent.ACTION_UP ||
                                        event.actionMasked == android.view.MotionEvent.ACTION_CANCEL
                                    ) {
                                        if (livePlayHoldActive) {
                                            livePlayHoldActive = false
                                            livePlaying = false
                                        }
                                    }
                                    if (event.actionMasked == android.view.MotionEvent.ACTION_UP) {
                                        v.performClick()
                                    }
                                    // 1.4.7.09：未放大时返回 false 让父级 HorizontalPager 接管水平滑动（画廊混杂左右切换）；
                                    // 放大时返回 true 由 PhotoView 消费拖拽。PhotoView.onTouchEvent 始终调用保证双击缩放等响应。
                                    photoView.scale > photoView.minimumScale * FULLSCREEN_ZOOM_THRESHOLD
                                }
                                setTag(FULLSCREEN_PHOTO_VIEW_CONTAINER_TAG, photoView)
                            }
                        },
                        update = { container ->
                            val photoView = container.getTag(FULLSCREEN_PHOTO_VIEW_CONTAINER_TAG) as PhotoView
                            photoView.setOnLongClickListener {
                                livePlayHoldActive = true
                                livePlaying = true
                                true
                            }
                            val viewportKey = viewportWidthPx to viewportHeightPx
                            @Suppress("UNCHECKED_CAST")
                            val lastViewport = container.getTag(FULLSCREEN_VIEWPORT_SIZE_TAG) as? Pair<Int, Int>
                            val viewportChanged = lastViewport != viewportKey
                            container.setTag(FULLSCREEN_VIEWPORT_SIZE_TAG, viewportKey)
                            val img = decodedByPage[pageIndex]
                            android.util.Log.i("LightSpot/FullscreenLoad", "page=$pageIndex update img=${img?.javaClass?.simpleName}")
                            when (val image = img) {
                                is FullscreenPageImage.StaticBitmap -> {
                                    val bmp = image.bitmap
                                    if (bmp.isRecycled) {
                                        photoView.setImageDrawable(null)
                                        return@AndroidView
                                    }
                                    val current = (photoView.drawable as? BitmapDrawable)?.bitmap
                                    val bitmapChanged = current !== bmp
                                    if (bitmapChanged) {
                                        photoView.setImageBitmap(bmp)
                                    }
                                    if (inHeroPhase) {
                                        applyHeroPhasePhotoViewFit(photoView)
                                        container.setTag(FULLSCREEN_WAS_HERO_TAG, true)
                                    } else {
                                        val wasHero = container.getTag(FULLSCREEN_WAS_HERO_TAG) == true
                                        // hero 结束禁止 resetToFit：附加 scale 已是 1，强行 setScale 会闪一帧
                                        applyFullscreenPhotoViewZoomLimits(
                                            photoView = photoView,
                                            imageWidthPx = bmp.width,
                                            imageHeightPx = bmp.height,
                                            resetToFit = (!wasHero && bitmapChanged) || (!wasHero && viewportChanged),
                                        )
                                        container.setTag(FULLSCREEN_WAS_HERO_TAG, false)
                                    }
                                }
                                is FullscreenPageImage.AnimatedDrawable -> {
                                    val drawableChanged = photoView.drawable !== image.drawable
                                    if (drawableChanged) {
                                        photoView.setImageDrawable(image.drawable)
                                    }
                                    val iw = image.drawable.intrinsicWidth.coerceAtLeast(1)
                                    val ih = image.drawable.intrinsicHeight.coerceAtLeast(1)
                                    if (inHeroPhase) {
                                        applyHeroPhasePhotoViewFit(photoView)
                                        container.setTag(FULLSCREEN_WAS_HERO_TAG, true)
                                    } else {
                                        val wasHero = container.getTag(FULLSCREEN_WAS_HERO_TAG) == true
                                        applyFullscreenPhotoViewZoomLimits(
                                            photoView = photoView,
                                            imageWidthPx = iw,
                                            imageHeightPx = ih,
                                            resetToFit = (!wasHero && drawableChanged) || (!wasHero && viewportChanged),
                                        )
                                        container.setTag(FULLSCREEN_WAS_HERO_TAG, false)
                                    }
                                    setCoilAnimatablePlaying(
                                        image.drawable,
                                        pageIndex == pagerState.currentPage,
                                    )
                                }
                                null -> {
                                    photoView.setImageDrawable(null)
                                }
                                is FullscreenPageImage.LongTiles -> {
                                    photoView.setImageDrawable(null)
                                }
                            }
                            if (pageIndex == pagerState.currentPage) {
                                val enabled = isImagePagerSwipeEnabled(
                                    photoView.scale,
                                    photoView.minimumScale,
                                )
                                if (pagerSwipeEnabled != enabled) {
                                    pagerSwipeEnabled = enabled
                                }
                            }
                            val staticBmp = (img as? FullscreenPageImage.StaticBitmap)?.bitmap
                            syncFullscreenHdrStillUnderlay(
                                container = container,
                                photoView = photoView,
                                bitmap = staticBmp,
                                livePlaying = livePlaying,
                                hdrDisplayEnabled = hdrDisplayEnabled,
                                inHeroPhase = inHeroPhase,
                                videoHasFirstFrame = liveVideoHasFirstFrame,
                            )
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        if (heroProgress >= 0.99f) {
            LaunchedEffect(pagerState.currentPage) {
                livePlaying = false
                livePlayHoldActive = false
                liveVideoHasFirstFrame = false
                val url = (pages.getOrNull(pagerState.currentPage) as? ArticleMediaGalleryItem.RemoteImage)?.url
                if (url == null) {
                    liveBytes = null
                    liveOffset = null
                    liveDetection = null
                    isLivePhoto = false
                    return@LaunchedEffect
                }
                val cached = com.xmankevin.lightspot.data.article.livephoto.LivePhotoSourceCache.peek(url)
                if (cached != null) {
                    liveBytes = cached.stillBytes
                    liveDetection = cached.detection
                    liveOffset = cached.detection.embeddedMp4Offset
                    isLivePhoto = cached.detection.isLive || cached.videoBytes != null
                    return@LaunchedEffect
                }
                com.xmankevin.lightspot.data.article.livephoto.LivePhotoArticleDetectCache.peek(url)?.let { det ->
                    liveDetection = det
                    liveOffset = det.embeddedMp4Offset
                    isLivePhoto = det.isLive || det.isHeifStill
                    if (!det.isLive && !det.isHeifStill) {
                        liveBytes = null
                        return@LaunchedEffect
                    }
                }
                var loaded: ByteArray? = null
                var detected: com.xmankevin.lightspot.data.media.LivePhotoDetectResult? = null
                val sidecarEntry = com.xmankevin.lightspot.ui.business.media.ArticleImagePipeline.sidecarEntry(
                    articleMedia, articleLink, url,
                )
                val originalRequest = LivePhotoOriginalBytes.LoadRequest(
                    displayUrl = url,
                    fetchUrl = sidecarEntry?.fetchUrl,
                    preferredReferer = articleLink,
                )
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    repeat(2) { attempt ->
                        loaded = LivePhotoOriginalBytes.load(context, originalRequest)
                        if (loaded != null) {
                            detected = LivePhotoDetector.detect(loaded!!, url)
                            return@withContext
                        }
                        if (attempt < 1) delay(200)
                    }
                }
                liveBytes = loaded
                liveDetection = detected
                liveOffset = detected?.embeddedMp4Offset
                val result = detected
                val still = loaded
                if (result != null) {
                    com.xmankevin.lightspot.data.article.livephoto.LivePhotoArticleDetectCache.put(url, result)
                }
                isLivePhoto = result?.isLive == true ||
                    result?.isHeifStill == true ||
                    url.let { com.xmankevin.lightspot.data.article.livephoto.LivePhotoSourceCache.peek(it)?.videoBytes } != null
                if (still != null && result != null && (result.isLive || result.isHeifStill)) {
                    val pairedVideo = articleLink?.let { link ->
                        LivePhotoPairedAssetResolver.resolveVideoBytes(
                            context = context,
                            articleLink = link,
                            displayImageUrl = url,
                            preferredReferer = articleLink,
                        )
                    }
                    val existingLive = com.xmankevin.lightspot.data.article.livephoto.LivePhotoSourceCache.peek(url)
                    com.xmankevin.lightspot.data.article.livephoto.LivePhotoSourceCache.put(
                        url,
                        com.xmankevin.lightspot.data.article.livephoto.LivePhotoSourceCache.Snapshot(
                            stillBytes = still,
                            videoBytes = pairedVideo ?: existingLive?.videoBytes,
                            detection = result,
                            cover = existingLive?.cover,
                            hdrVideo = existingLive?.hdrVideo ?: false,
                            coverHasGainmap = existingLive?.coverHasGainmap ?: false,
                            stillAspectRatio = existingLive?.stillAspectRatio,
                        ),
                    )
                } else if (still != null && result != null && !result.isLive && !result.isHeifStill) {
                    liveBytes = null
                }
                // 预热封面，播放时 LivePhotoStillHost / 缓存直接命中
                val warmBytes = if (result?.isLive == true || result?.isHeifStill == true) loaded else null
                val warmDetect = detected
                if (warmBytes != null && warmDetect != null) {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                        runCatching {
                            com.xmankevin.lightspot.data.article.livephoto.decodeLiveCover(
                                warmBytes,
                                warmDetect.embeddedMp4Offset,
                                overlayViewportWidthPx,
                                url,
                            )
                        }
                    }
                }
            }
            val bytes = liveBytes
            val detectedLive = liveDetection
            // 未播放：仅 PhotoView（+ HDR 下层 Surface），禁止叠 LivePhotoStillHost 封面挡住捏合/长按
            // 播放中：只叠视频层（showStillLayer=false），松手由透明层/FrameLayout UP 停播
            if (livePlaying &&
                (isLivePhoto || detectedLive?.isHeifStill == true) &&
                bytes != null &&
                detectedLive != null
            ) {
                LivePhotoStillHost(
                    bytes = bytes,
                    detection = detectedLive,
                    playing = true,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                    showLongPressHint = false,
                    showCapabilityBadges = false,
                    showStillLayer = false,
                    maxDecodeWidthPx = overlayViewportWidthPx,
                    sourceId = (pages.getOrNull(pagerState.currentPage) as? ArticleMediaGalleryItem.RemoteImage)?.url,
                    videoBytes = (pages.getOrNull(pagerState.currentPage) as? ArticleMediaGalleryItem.RemoteImage)?.url
                        ?.let { com.xmankevin.lightspot.data.article.livephoto.LivePhotoSourceCache.peek(it)?.videoBytes },
                    onPlaybackEnded = {
                        livePlaying = false
                        liveVideoHasFirstFrame = false
                    },
                    onVideoFirstFrame = { liveVideoHasFirstFrame = true },
                )
                // 视频 Compose 层会挡住 PhotoView/FrameLayout 的 UP；仅长按按住路径经 window 收松手
                DisposableEffect(livePlaying, livePlayHoldActive) {
                    if (!livePlaying || !livePlayHoldActive) {
                        return@DisposableEffect onDispose { }
                    }
                    val activity = context as? android.app.Activity
                    val window = activity?.window
                    val prev = window?.callback
                    if (window == null || prev == null) {
                        return@DisposableEffect onDispose { }
                    }
                    window.callback = object : android.view.Window.Callback by prev {
                        override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean {
                            val action = event.actionMasked
                            if (action == android.view.MotionEvent.ACTION_UP ||
                                action == android.view.MotionEvent.ACTION_CANCEL
                            ) {
                                livePlayHoldActive = false
                                livePlaying = false
                            }
                            return prev.dispatchTouchEvent(event)
                        }
                    }
                    onDispose {
                        if (window.callback !== prev) {
                            window.callback = prev
                        }
                    }
                }
            }
        }
    }
}
