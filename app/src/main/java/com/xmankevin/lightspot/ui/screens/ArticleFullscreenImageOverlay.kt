package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.ui.article.toRectPx
import com.xmankevin.lightspot.ui.article.toIntRect

import android.os.Build
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.os.Handler
import android.graphics.Color
import android.util.Log
import android.view.GestureDetector
import com.xmankevin.lightspot.data.media.LivePhotoDetector
import com.xmankevin.lightspot.data.media.LivePhotoOriginalBytes
import com.xmankevin.lightspot.data.media.LivePhotoPairedAssetResolver
import com.xmankevin.lightspot.ui.article.LivePhotoStillHost
import com.xmankevin.lightspot.ui.unified.IconScaffolding
import com.xmankevin.lightspot.ui.unified.hdr.reportHdrSampleBackdropOrigin
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.util.network.UrlOriginUtil
import com.xmankevin.lightspot.util.article.setCoilAnimatablePlaying
import com.xmankevin.lightspot.data.model.ArticleMediaGalleryItem
import com.xmankevin.lightspot.data.article.ArticleFullscreenGalleryAnchorRegistry
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import com.xmankevin.lightspot.ui.unified.showDisplayToast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.appcompat.R as AppCompatR
import androidx.appcompat.view.ContextThemeWrapper
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.core.view.WindowCompat
import androidx.compose.ui.window.Dialog
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.CompositionLocalProvider
import com.xmankevin.lightspot.data.image.HdrImageDetector
import com.xmankevin.lightspot.ui.unified.LocalHdrDisplayEnabled
import com.xmankevin.lightspot.ui.unified.UnifiedBackHandler
import androidx.compose.ui.viewinterop.AndroidView
import android.graphics.drawable.BitmapDrawable
import com.xmankevin.lightspot.ui.business.UnifiedImageGallerySaver
import com.xmankevin.lightspot.ui.unified.glass.LocalInsidePageBackdropSource
import com.xmankevin.lightspot.ui.unified.glass.LocalInsidePageHazeSource
import com.xmankevin.lightspot.ui.unified.glass.LocalPageContentBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import com.xmankevin.lightspot.ui.unified.UnifiedCircleButton
import com.xmankevin.lightspot.R
import androidx.compose.material3.CircularProgressIndicator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.core.view.doOnDetach
import com.github.chrisbanes.photoview.PhotoView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue



@Suppress("DEPRECATION")
@Composable
internal fun FullscreenImageOverlay(
    galleryItems: List<ArticleMediaGalleryItem>,
    initialIndex: Int,
    sourceBlocks: List<ArticleBlock>?,
    articleLink: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    sourceBoundsInWindow: IntRect? = null,
    imageAspectRatio: Float = 1f,
    sourcePaneWidthPx: Int = 0,
    heroProgress: Float = 1f,
    imageCornerRadiusDp: Dp = 20.dp,
) {
    if (galleryItems.isEmpty()) return
    val context = LocalContext.current
    val hdrDisplayEnabled = LocalHdrDisplayEnabled.current
    val isHdrCapable = com.xmankevin.lightspot.ui.unified.LocalHdrCapabilities.current
    val articleMedia = com.xmankevin.lightspot.ui.business.media.LocalArticleMedia.current
    val preferredReferer = UrlOriginUtil.urlOrigin(articleLink)
    // 打开时快照：正文 reload / 预览→全文会改 galleryBlocks，禁止全屏期间跟跑 sourceBlocks（e32b9900 后回归）。
    val pages = remember { galleryItems.toList() }
    val snapshotSourceBlocks = remember { sourceBlocks }
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0)),
        pageCount = { pages.size },
    )
    val pagerSwipeEnabledState = remember { mutableStateOf(true) }
    var pagerSwipeEnabled by pagerSwipeEnabledState
    val livePlayingState = remember { mutableStateOf(false) }
    var livePlaying by livePlayingState
    /** 长按按住播放：松手必停；按钮点按切换不走此标志，避免 UP 与 onClick 互相打架。 */
    val livePlayHoldActiveState = remember { mutableStateOf(false) }
    var livePlayHoldActive by livePlayHoldActiveState
    val liveVideoHasFirstFrameState = remember { mutableStateOf(false) }
    var liveVideoHasFirstFrame by liveVideoHasFirstFrameState
    val currentPageState = rememberUpdatedState(pagerState.currentPage)
    // 首帧同步种入当前页：HD + Coil preview/full（正文图无 HD 时也能无缝 hero）
    val decodedByPage = remember {
        val map = mutableStateMapOf<Int, FullscreenPageImage>()
        val seedIndex = initialIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
        val seedItem = pages.getOrNull(seedIndex)
        if (seedItem is ArticleMediaGalleryItem.RemoteImage) {
            peekFullscreenRemoteImageSeed(
                context = context,
                url = seedItem.url,
                layoutWidthPx = sourcePaneWidthPx,
            )?.let { map[seedIndex] = it }
        }
        map
    }
    val scope = rememberCoroutineScope()
    var windowRestore by remember {
        mutableStateOf<Pair<android.view.Window?, Pair<Int, Int>?>>(null to null)
    }
    // 1.4.7.09 局部 HDR：全屏画廊 per-image 切窗口 HDR（D13）；退出切回；首帧有图后再切
    var prevColorMode by remember { mutableStateOf<Int?>(null) }
    val liveBytesState = remember { mutableStateOf<ByteArray?>(null) }
    val liveDetectionState = remember {
        mutableStateOf<com.xmankevin.lightspot.data.media.LivePhotoDetectResult?>(null)
    }
    val isLivePhotoState = remember { mutableStateOf(false) }
    var liveBytes by liveBytesState
    var liveDetection by liveDetectionState
    var isLivePhoto by isLivePhotoState
    LaunchedEffect(pagerState.currentPage) {
        pagerSwipeEnabled = true
        livePlaying = false
        livePlayHoldActive = false
        liveVideoHasFirstFrame = false
        liveBytes = null
        liveDetection = null
        isLivePhoto = false
    }
    LaunchedEffect(livePlaying) {
        if (!livePlaying) liveVideoHasFirstFrame = false
    }
    // v14810 QA 优化2：解码代际——cleanup 逐出后 bump，使仍在组合内的页面 LaunchedEffect 重启重载，
    // 修「横滑几张后始终加载中（实际已加载）」
    var fullscreenDecodeGeneration by remember { mutableIntStateOf(0) }
    // 滑动稳定后释放远页位图，避免多图常驻导致 GC 抖动/输入阻塞。
    LaunchedEffect(pagerState.currentPage, pagerState.isScrollInProgress, pages.size) {
        if (pagerState.isScrollInProgress) return@LaunchedEffect
        delay(400)
        if (pagerState.isScrollInProgress) return@LaunchedEffect
        val c = pagerState.currentPage
        // 1.4.7.09：keep 范围与 beyondViewportPageCount=1 对齐并留 1 页缓冲，
        // 避免刚预解码完的相邻页被清掉后 LaunchedEffect key 未变不重新加载，导致 spinner 卡死
        val keep = (c - 2..c + 2).filter { it in pages.indices }.toSet()
        val victims = decodedByPage.keys.filter { it !in keep }
        if (victims.isEmpty()) return@LaunchedEffect
        val toRecycle = ArrayList<Bitmap>()
        for (k in victims) {
            decodedByPage.remove(k)?.let { pageImage ->
                if (pageImage is FullscreenPageImage.StaticBitmap) {
                    toRecycle.add(pageImage.bitmap)
                } else if (pageImage is FullscreenPageImage.AnimatedDrawable) {
                    setCoilAnimatablePlaying(pageImage.drawable, false)
                }
            }
        }
        // 逐出后 bump 代际：仍在组合内但条目被逐出的页面会重启解码 effect
        fullscreenDecodeGeneration++
        delay(48)
        for (b in toRecycle) {
            if (decodedByPage.values.any { it is FullscreenPageImage.StaticBitmap && it.bitmap === b }) continue
            if (!b.isRecycled) runCatching { b.recycle() }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            val left = decodedByPage.values.toList()
            decodedByPage.clear()
            left.forEach { it.recycleIfBitmap() }
        }
    }
    LaunchedEffect(pagerState.currentPage) {
        decodedByPage.forEach { (index, pageImage) ->
            if (pageImage is FullscreenPageImage.AnimatedDrawable) {
                setCoilAnimatablePlaying(pageImage.drawable, index == pagerState.currentPage)
            }
        }
    }
    @Suppress("DEPRECATION")
    DisposableEffect(Unit) {
        val window = (context as? android.app.Activity)?.window
        val prevStatusBar = window?.statusBarColor ?: 0
        val prevNavBar = window?.navigationBarColor ?: 0
        prevColorMode = window?.colorMode ?: android.content.pm.ActivityInfo.COLOR_MODE_DEFAULT
        window?.let { WindowCompat.setDecorFitsSystemWindows(it, false) }
        windowRestore = (window to (window?.let { Pair(prevStatusBar, prevNavBar) }))
        onDispose {
            windowRestore.first?.let { w ->
                windowRestore.second?.let { (status, nav) ->
                    w.statusBarColor = status
                    w.navigationBarColor = nav
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val prev = prevColorMode
                    if (prev != null && w.colorMode != prev) {
                        w.colorMode = prev
                    }
                }
            }
            windowRestore = null to null
            prevColorMode = null
        }
    }
    // 首帧有图且 hero 落定后再切窗口 HDR。heroProgress 禁止当 LaunchedEffect key（每帧切窗掉帧）。
    // 退场动画期间禁止恢复 colorMode：由 overlay onDispose 一次性还原，避免正文 HDR 空白再出现。
    val currentPageImageReady = decodedByPage[pagerState.currentPage] != null
    val heroSettled = heroProgress >= 0.99f
    LaunchedEffect(pagerState.currentPage, currentPageImageReady, hdrDisplayEnabled, heroSettled) {
        if (!currentPageImageReady || !heroSettled) return@LaunchedEffect
        withFrameNanos { }
        val window = (context as? android.app.Activity)?.window ?: return@LaunchedEffect
        @Suppress("DEPRECATION")
        window.statusBarColor = android.graphics.Color.BLACK
        @Suppress("DEPRECATION")
        window.navigationBarColor = android.graphics.Color.BLACK
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return@LaunchedEffect
        val pageImage = decodedByPage[pagerState.currentPage]
        val bmp = (pageImage as? FullscreenPageImage.StaticBitmap)?.bitmap
        val wantHdr = hdrDisplayEnabled &&
            isHdrCapable &&
            HdrImageDetector.hasGainmap(bmp)
        val target = if (wantHdr) {
            android.content.pm.ActivityInfo.COLOR_MODE_HDR
        } else {
            prevColorMode ?: android.content.pm.ActivityInfo.COLOR_MODE_DEFAULT
        }
        if (window.colorMode != target) {
            window.colorMode = target
        }
    }
    UnifiedBackHandler(enabled = heroProgress >= 0.99f) { onDismiss() }
    val density = LocalDensity.current
    val currentPageHasImage = decodedByPage[pagerState.currentPage] != null
    // 进场无图时禁止拉黑遮罩（否则正文图变成「先黑幕再出图」）；有图或落定后再跟 heroProgress
    val scrimAlpha = when {
        currentPageHasImage -> heroProgress.coerceIn(0f, 1f)
        heroProgress >= 0.99f -> heroProgress.coerceIn(0f, 1f)
        else -> 0f
    }
    val cornerMorph = computeHeroCornerMorphProgress(heroProgress)
    val heroCornerRadius = imageCornerRadiusDp * (1f - cornerMorph).coerceIn(0f, 1f)
    val heroCornerRadiusPx = with(density) { heroCornerRadius.toPx() }
    var overlayOriginInWindow by remember { mutableStateOf(IntOffset.Zero) }
    // 仅全屏看图本次调用建源；[ArticleFullscreenGalleryHost] 无 session 时不进入本 Composable。
    val galleryChromeBackdrop = rememberLayerBackdrop()
    DisposableEffect(galleryChromeBackdrop) {
        com.xmankevin.lightspot.cli.CliHost.galleryAttached = true
        com.xmankevin.lightspot.cli.CliHost.dismissGallery = onDismiss
        onDispose {
            com.xmankevin.lightspot.cli.CliHost.galleryAttached = false
            if (com.xmankevin.lightspot.cli.CliHost.dismissGallery === onDismiss) {
                com.xmankevin.lightspot.cli.CliHost.dismissGallery = null
            }
        }
    }
    BoxWithConstraints(
        modifier = modifier
            .onGloballyPositioned { coordinates ->
                val bounds = coordinates.boundsInWindow()
                overlayOriginInWindow = IntOffset(bounds.left.toInt(), bounds.top.toInt())
            }
            .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = scrimAlpha))
            .windowInsetsPadding(WindowInsets(0, 0, 0, 0))
    ) {
        val overlayViewportWidthPx = constraints.maxWidth
        val overlayViewportHeightPx = constraints.maxHeight
        val localSourceBounds = sourceBoundsInWindow?.let { windowBounds ->
            val heroBounds = ArticleFullscreenGalleryAnchorRegistry.resolveHeroLayoutBounds(windowBounds.toRectPx()).toIntRect()
            IntRect(
                left = heroBounds.left - overlayOriginInWindow.x,
                top = heroBounds.top - overlayOriginInWindow.y,
                right = heroBounds.right - overlayOriginInWindow.x,
                bottom = heroBounds.bottom - overlayOriginInWindow.y,
            ).takeIf { it.width > 0 && it.height > 0 }
        }
        val heroRect = computeHeroDisplayRect(
            sourceBounds = localSourceBounds,
            screenWidth = constraints.maxWidth,
            screenHeight = constraints.maxHeight,
            progress = heroProgress,
            contentAspectRatio = imageAspectRatio,
        )
        // 须等 progress 到 1 再退出 hero 矩阵：0.99 时容器尚未铺满，resetToFit 会闪一帧
        val inHeroPhase = heroProgress < 1f
        // 源只包图像；chrome 是 layerBackdrop 兄弟（对齐 PortraitForegroundPageCaptureHost）。
        // 禁止再把采样按钮塞回源子树，否则 HWUI prepareTree 自采递归 SIGSEGV。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .reportHdrSampleBackdropOrigin(galleryChromeBackdrop)
                .layerBackdrop(galleryChromeBackdrop),
        ) {
            CompositionLocalProvider(
                LocalPageContentBackdrop provides galleryChromeBackdrop,
                LocalInsidePageBackdropSource provides true,
                LocalInsidePageHazeSource provides true,
            ) {
                Box(
                    modifier = Modifier
                        .heroGalleryPlacement(heroRect)
                        .graphicsLayer {
                            shape = RoundedCornerShape(heroCornerRadiusPx)
                            clip = true
                        },
                ) {
                    FullscreenGalleryForeground(
                        pagerState = pagerState,
                        pagerSwipeEnabled = pagerSwipeEnabledState,
                        heroProgress = heroProgress,
                        overlayViewportWidthPx = overlayViewportWidthPx,
                        overlayViewportHeightPx = overlayViewportHeightPx,
                        pages = pages,
                        snapshotSourceBlocks = snapshotSourceBlocks,
                        decodedByPage = decodedByPage,
                        fullscreenDecodeGeneration = fullscreenDecodeGeneration,
                        context = context,
                        preferredReferer = preferredReferer,
                        articleMedia = articleMedia,
                        inHeroPhase = inHeroPhase,
                        livePlayHoldActive = livePlayHoldActiveState,
                        livePlaying = livePlayingState,
                        liveVideoHasFirstFrame = liveVideoHasFirstFrameState,
                        liveBytes = liveBytesState,
                        liveDetection = liveDetectionState,
                        isLivePhoto = isLivePhotoState,
                        articleLink = articleLink,
                        hdrDisplayEnabled = hdrDisplayEnabled,
                    )
                }
            }
        }
        if (heroSettled) {
            FullscreenGalleryChromeBar(
                isLivePhoto = isLivePhoto,
                livePlaying = livePlaying,
                onToggleLivePlaying = {
                    livePlayHoldActive = false
                    livePlaying = !livePlaying
                },
                pages = pages,
                pagerState = pagerState,
                liveBytes = liveBytes,
                liveDetection = liveDetection,
                decodedByPage = decodedByPage,
                context = context,
                articleLink = articleLink,
                galleryChromeBackdrop = galleryChromeBackdrop,
            )
        }
    }
}
