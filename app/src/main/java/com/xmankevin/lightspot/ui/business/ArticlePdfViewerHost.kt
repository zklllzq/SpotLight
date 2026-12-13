@file:OptIn(ExperimentalPdfApi::class)

package com.xmankevin.lightspot.ui.business

import android.net.Uri
import android.view.Window
import android.widget.OverScroller
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.pdf.ExperimentalPdfApi
import androidx.pdf.PdfDocument
import androidx.pdf.compose.FastScrollConfiguration
import androidx.pdf.compose.PdfViewer
import androidx.pdf.compose.PdfViewerState
import androidx.pdf.view.PdfView
import com.xmankevin.lightspot.R
import com.xmankevin.lightspot.data.article.pdf.ArticlePdfDocumentStore
import com.xmankevin.lightspot.data.article.pdf.BundledChineseLatinOcrEngine
import com.xmankevin.lightspot.ui.adaptive.LocalPaneActive
import com.xmankevin.lightspot.ui.unified.BackToTopScrollDurationMs
import com.xmankevin.lightspot.ui.unified.UnifiedBackToTop
import com.xmankevin.lightspot.ui.unified.UnifiedScrollIndicator
import com.xmankevin.lightspot.ui.unified.UnifiedScrollIndicatorAutoHideMs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.coroutines.resume
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * PDF 阅读面的滚动状态：由文章页按文章持有，同时交给阅读面、回到顶部和快速定位。
 * 已滚动距离 = 顶部内边距 − 第 1 页顶边在视图中的位置；翻过第 1 页按已滚过一整屏算。
 */
@Stable
@OptIn(ExperimentalPdfApi::class)
class ArticlePdfScrollStore internal constructor(private val link: String) {
    private var translatedStore: ArticlePdfScrollStore? = null
    internal var showingTranslation by mutableStateOf(false)
    internal fun edition(translated: Boolean): ArticlePdfScrollStore {
        if (!translated) return this
        return translatedStore ?: ArticlePdfScrollStore(link).also { translatedStore = it }
    }

    internal val activeEdition get() = edition(showingTranslation)
    internal val viewer = PdfViewerState()
    internal var viewportHeightPx by mutableIntStateOf(0)
    internal var topInsetPx by mutableIntStateOf(0)
    internal var bottomInsetPx by mutableIntStateOf(0)
    internal var pageCount by mutableIntStateOf(0)
    internal var dragging by mutableStateOf(false)
        private set
    internal var dragFraction by mutableFloatStateOf(0f)
        private set
    private var lastStridePx = 0f
    private var pageIndex by mutableStateOf<ArticlePdfPageIndexStore?>(null)
    private var pageGap by mutableFloatStateOf(0f)
    private var dragBase: ArticlePdfScrollGeometry? = null
    private var dragAppliedPx = 0f
    internal var anchor: ArticlePdfScrollAnchor = ArticlePdfScrollAnchor(0, 0f)
    internal var editionBookmark: ArticlePdfEditionBookmark? = null
    private var openedDocument: PdfDocument? = null
    private var openedDocumentUri: Uri? = null
    /** 与文档同寿命，横竖屏换宿主不再播一次加载过渡。 */
    internal var firstContentDrawn by mutableStateOf(false)
        private set

    internal fun noteFirstContent(document: PdfDocument) {
        if (openedDocument !== document) return
        pageGap = boundPdfView()?.verticalPageSpacing?.toFloat() ?: 0f
        firstContentDrawn = true
    }

    /** 已生成的译本和相应原件无须再查沙箱。其它原件首屏后分批读取，不阻塞打开。 */
    internal suspend fun indexPages(document: PdfDocument, heights: List<Int>) {
        if (openedDocument !== document || pageIndex != null) return
        val count = document.pageCount
        if (count <= 0) return
        val actual = if (heights.size == count) heights else {
            if (!firstContentDrawn) return
            val values = ArrayList<Int>()
            for (start in 0 until count step 64) {
                val end = minOf(start + 64, count)
                val infos = com.xmankevin.lightspot.util.coroutines.runCatchingCancellable {
                    document.getPageInfos(start until end)
                }.onFailure {
                    android.util.Log.w("ArticleContentEngine", "pdf page metrics unavailable: ${it.javaClass.simpleName}")
                }.getOrNull() ?: return
                if (openedDocument !== document || infos.size != end - start) return
                for (info in infos) {
                    if (info.pageNum != values.size || info.height <= 0) return
                    values += info.height
                }
                kotlinx.coroutines.yield()
            }
            values
        }
        if (openedDocument === document) pageIndex = ArticlePdfPageIndexStore(actual)
    }
    private var attachedHosts = 0
    private var sessionClosed = false

    internal val scrolledPx: Int
        get() = if (viewer.firstVisiblePage > 0) {
            viewportHeightPx
        } else {
            (topInsetPx - viewer.firstVisiblePageOffset.y).roundToInt().coerceAtLeast(0)
        }

    internal fun geometry(): ArticlePdfScrollGeometry? {
        val first = viewer.firstVisiblePage
        return articlePdfScrollGeometry(
            firstVisiblePage = first,
            firstPageTopPx = viewer.firstVisiblePageOffset.y,
            nextPageTopPx = viewer.getVisiblePageOffset(first + 1)?.y,
            fallbackStridePx = lastStridePx,
            pageCount = pageCount,
            viewportHeightPx = viewportHeightPx,
            topInsetPx = topInsetPx,
            bottomInsetPx = bottomInsetPx,
            index = pageIndex,
            gap = pageGap,
            zoom = viewer.zoom,
        )?.also { lastStridePx = it.stridePx }
    }

    /** 同一篇在横竖屏之间换阅读器时沿用已打开的文档，避免再闪一帧标题页。 */
    internal fun openedDocument(uri: Uri): PdfDocument? =
        openedDocument?.takeIf { openedDocumentUri == uri }

    internal fun holdDocument(uri: Uri, document: PdfDocument) {
        if (openedDocumentUri == uri && openedDocument != null) {
            if (openedDocument !== document) document.close()
            return
        }
        openedDocument?.close()
        firstContentDrawn = false
        lastStridePx = 0f
        pageIndex = null
        pageGap = 0f
        openedDocument = document
        openedDocumentUri = uri
    }

    internal fun attachHost() {
        attachedHosts++
    }

    internal fun detachHost() {
        attachedHosts = (attachedHosts - 1).coerceAtLeast(0)
        if (sessionClosed && attachedHosts == 0) retire()
    }

    /** 文章从所有入口关掉：位置清零；退场动画还在画阅读器时，等它拆掉再关文档、移出会话表。 */
    internal fun closeSession() {
        sessionClosed = true
        translatedStore?.closeSession()
        anchor = ArticlePdfScrollAnchor(0, 0f)
        editionBookmark = null
        if (attachedHosts == 0) retire()
    }

    /** 退场还没拆完又打开同一篇：沿用这一份，旋转时新入口拿到的还是它。 */
    internal fun reopenSession() {
        sessionClosed = false
        translatedStore?.reopenSession()
    }

    private fun retire() {
        releaseDocument()
        articlePdfScrollStores.remove(link, this)
    }

    private fun releaseDocument() {
        openedDocument?.close()
        firstContentDrawn = false
        pageIndex = null
        openedDocument = null
        openedDocumentUri = null
    }

    /** 记下阅读线所在页，以及它在这一页里的比例。横竖屏拆掉阅读器后按这个位置回来。 */
    internal fun notePosition(sample: ArticlePdfScrollAnchor) {
        if (sessionClosed) return
        anchor = if (dragging || viewer.gestureState == PdfViewerState.GESTURE_STATE_INTERACTING) sample
        else articlePdfNextAnchor(current = anchor, sample = sample)
    }

    /**
     * 回到第 1 页顶，不改缩放。库的 [PdfViewerState.scrollToPage] 会把整页缩进屏幕再居中。
     * 点按走 [animateScrollToTop]，时长和缓动与正文列表的回到顶部相同。
     */
    internal suspend fun scrollToTop() {
        val view = boundPdfView()
        if (view == null) {
            viewer.scrollToPage(0)
        } else {
            stopPdfFling(view)
            view.scrollTo(view.scrollX, Int.MIN_VALUE)
        }
        anchor = ArticlePdfScrollAnchor(0, 0f)
    }

    /** 与正文 [com.xmankevin.lightspot.ui.unified.animateScrollToTopUnified] 同一段滚动：固定时长，FastOutSlowIn。 */
    internal suspend fun animateScrollToTop() {
        val view = boundPdfView()
        if (view == null) {
            scrollToTop()
            return
        }
        stopPdfFling(view)
        val start = view.scrollY
        if (start > 0) {
            Animatable(start.toFloat()).animateTo(
                0f,
                tween(durationMillis = BackToTopScrollDurationMs, easing = FastOutSlowInEasing),
            ) {
                val current = boundPdfView() ?: return@animateTo
                stopPdfFling(current)
                current.scrollTo(current.scrollX, value.roundToInt())
            }
        }
        scrollToTop()
    }

    /**
     * 新阅读器首屏画出来之后，用它自己的跳页回到 [target]。
     * 阅读器还没排版时去调内部跳页会被丢掉，所以必须等这一页已经能看见，再按页内位置补一次。
     * 跳页会把整页缩进屏幕，补位移前把缩放收回到跳页前的适应页宽。
     */
    internal suspend fun restoreAnchor(target: ArticlePdfScrollAnchor) {
        if (!articlePdfAnchorWorthRestoring(target)) return
        val fitZoom = viewer.zoom
        val arrived = withTimeoutOrNull(2_500) {
            while (boundPdfView() == null) delay(16)
            var held = 0
            while (held < 3) {
                if (viewer.firstVisiblePage < target.page && viewer.getVisiblePageOffset(target.page) == null) {
                    held = 0
                    try {
                        viewer.scrollToPage(target.page)
                    } catch (_: IllegalStateException) {
                        // 排版器还没建好时跳页会失败，下一轮再试。
                    }
                } else {
                    held++
                }
                delay(50)
            }
            true
        } == true
        boundPdfView()?.let {
            it.requestLayout()
            it.invalidate()
        }
        if (!arrived && geometry() == null) return
        val view = boundPdfView()
        if (view != null && fitZoom > 0f && abs(view.zoom - fitZoom) > 0.01f) {
            view.zoom = fitZoom
            delay(16)
        }
        repeat(6) {
            val placed = geometry() ?: return
            val deltaPx = placed.deltaToAnchor(target)
            if (abs(deltaPx) <= 2f) return
            viewer.zoomScroll { scrollBy(Offset(0f, deltaPx)) }
            delay(16)
        }
    }

    /** 滑块显示的比例：拖动中跟手指，其余时候跟阅读位置。 */
    internal fun thumbFraction(): Float = if (dragging) dragFraction else geometry()?.fraction ?: 0f

    internal fun beginDrag() {
        dragBase = geometry()
        dragAppliedPx = 0f
        dragFraction = dragBase?.fraction ?: 0f
        dragging = true
    }

    internal fun endDrag() {
        dragging = false
        dragBase = null
    }

    /** 以拖动起点为基准求目标位移，减去已滚过的量补差；不依赖滚动后当帧的可见页位置。 */
    internal suspend fun dragToFraction(fraction: Float) {
        val base = dragBase ?: return
        dragFraction = fraction
        val delta = base.scrollDeltaPx(fraction) - dragAppliedPx
        if (abs(delta) < 0.5f) return
        viewer.zoomScroll { dragAppliedPx += scrollBy(Offset(0f, delta)).y }
    }
}

private const val ArticlePdfRestoreFallbackMs = 3_000L

private val articlePdfScrollStores = HashMap<String, ArticlePdfScrollStore>()
private val articlePdfScrollSurfaceLinks = HashMap<String, String?>()

internal fun articlePdfScrollStore(link: String): ArticlePdfScrollStore =
    articlePdfScrollStores.getOrPut(link) { ArticlePdfScrollStore(link) }

/**
 * 文章还开着时（含横竖屏来回）保留阅读位置与已打开的文档；这篇从所有入口都关掉时位置清零，
 * 阅读器全部拆掉后移出会话表，再打开从顶部开始。同一帧里从竖屏入口换到横屏入口不算关掉。
 */
internal fun syncArticlePdfScrollSessions(surfaces: Map<String, String?>) {
    val before = articlePdfScrollSurfaceLinks.values.filterNotNull().toSet()
    for ((surface, link) in surfaces) articlePdfScrollSurfaceLinks[surface] = link
    val stillOpen = articlePdfScrollSurfaceLinks.values.filterNotNull().toSet()
    for (link in before - stillOpen) articlePdfScrollStores[link]?.closeSession()
    for (link in stillOpen - before) articlePdfScrollStores[link]?.reopenSession()
}

@Composable
fun rememberArticlePdfScrollStore(key: Any): ArticlePdfScrollStore {
    val link = key.toString()
    return remember(link) { articlePdfScrollStore(link) }
}

/**
 * 文章页 PDF 阅读面：Jetpack [PdfViewer] + bundled 中文/拉丁 OCR。
 * 阅读面铺满正文区，[contentPadding] 交给阅读器内部：内容上滑从顶栏底板下穿过、被顶栏玻璃采到，
 * 下沿穿过系统导航条。阅读器自带的快速滚动不画：滑块与页码底换透明图，页码字号在资源里归零
 * （库显示/收起时会重设文字透明度，颜色透明藏不住）；滑块与页码由 [ArticlePdfFastScroller] 画在页面浮层。
 * 打开文档期间与失败时的画面由调用方给，与下载中 / 下载失败同一套。
 */
@OptIn(ExperimentalPdfApi::class)
@Composable
internal fun ArticlePdfViewerHost(
    pdfUri: Uri,
    scrollStore: ArticlePdfScrollStore,
    contentPadding: PaddingValues,
    onFailure: () -> Unit,
    modifier: Modifier = Modifier,
    initialAnchor: ArticlePdfScrollAnchor,
    pageHeights: List<Int>,
    awaitingEdition: Boolean,
    onPositionReady: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val ocrEngine = remember { BundledChineseLatinOcrEngine() }
    var document by remember(pdfUri) { mutableStateOf(scrollStore.openedDocument(pdfUri)) }
    val density = LocalDensity.current
    val topInsetPx = with(density) { contentPadding.calculateTopPadding().roundToPx() }
    val bottomInsetPx = with(density) { contentPadding.calculateBottomPadding().roundToPx() }
    val fastScrollConfig = remember {
        FastScrollConfiguration.withDrawableIdsAndDp(
            fastScrollPageIndicatorBackgroundDrawableRes = R.drawable.pdf_fast_scroll_hidden,
            fastScrollVerticalThumbDrawableRes = R.drawable.pdf_fast_scroll_hidden,
        )
    }

    DisposableEffect(Unit) {
        onDispose { ocrEngine.close() }
    }
    DisposableEffect(scrollStore) {
        scrollStore.attachHost()
        onDispose { scrollStore.detachHost() }
    }
    LaunchedEffect(pdfUri) {
        if (scrollStore.openedDocument(pdfUri) != null) {
            document = scrollStore.openedDocument(pdfUri)
            return@LaunchedEffect
        }
        val opened = ArticlePdfDocumentStore.openDocument(context, pdfUri)
        if (opened == null) {
            onFailure()
        } else {
            scrollStore.holdDocument(pdfUri, opened)
            document = scrollStore.openedDocument(pdfUri)
        }
    }
    LaunchedEffect(topInsetPx, bottomInsetPx) {
        scrollStore.topInsetPx = topInsetPx
        scrollStore.bottomInsetPx = bottomInsetPx
    }
    LaunchedEffect(document, pageHeights, scrollStore.firstContentDrawn) {
        scrollStore.pageCount = document?.pageCount ?: 0
        document?.let { scrollStore.indexPages(it, pageHeights) }
    }
    // 进页面时抓一份位置。恢复完成前不覆盖，否则新阅读器停在顶上会把旧位置冲掉。
    val pendingAnchor = remember(pdfUri) { initialAnchor }
    val restorePending = articlePdfAnchorWorthRestoring(pendingAnchor)
    var anchorSettled by remember(pdfUri) { mutableStateOf(!restorePending) }
    // 连续快速旋转时，新阅读器可能还没画出首屏就被换掉，首屏回调不来；到点照常开始记位置。
    LaunchedEffect(restorePending, pdfUri) {
        if (!restorePending) return@LaunchedEffect
        delay(ArticlePdfRestoreFallbackMs)
        anchorSettled = true
    }
    // 阅读器滚动不会让本页重组，位置只能从阅读器状态流里收。
    LaunchedEffect(anchorSettled) {
        if (!anchorSettled) return@LaunchedEffect
        snapshotFlow {
            if (scrollStore.viewer.firstVisiblePage < 0) null else scrollStore.geometry()?.anchor
        }.collect { sample -> if (sample != null) scrollStore.notePosition(sample) }
    }

    val opened = document
    val restoreScope = rememberCoroutineScope()
    if (opened != null) {
        // 窗格被遮挡或应用切后台时可能没有绘制回调，不能把这段时间算成打开失败。
        // 切回已读过的版本仍要等这一次挂载的定位回调，不能沿用上一次的首帧标志。
        if (LocalPaneActive.current && (!scrollStore.firstContentDrawn || awaitingEdition)) {
            val lifecycle = LocalLifecycleOwner.current.lifecycle
            LaunchedEffect(opened, lifecycle, awaitingEdition) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    delay(ArticlePdfDocumentStore.FirstContentTimeoutMs)
                    if (!scrollStore.firstContentDrawn || awaitingEdition) onFailure()
                }
            }
        }
        PdfViewer(
            pdfDocument = opened,
            state = scrollStore.viewer,
            modifier = modifier
                .fillMaxSize()
                .onSizeChanged { scrollStore.viewportHeightPx = it.height },
            ocrProvider = ocrEngine,
            fastScrollConfig = fastScrollConfig,
            // 库默认把短页垂直居中。横屏一页比屏幕矮，回顶就会停在中间。
            verticalAlignment = PdfView.VERTICAL_ALIGNMENT_TOP,
            contentPadding = contentPadding,
            onFirstContentLoad = {
                scrollStore.noteFirstContent(opened)
                ArticlePdfDocumentStore.logFirstContentDrawn(pdfUri)
                // 首屏已经画出来，阅读器才接得住跳页。在这之前跳，会被初始排版盖回第 1 页。
                restoreScope.launch {
                    scrollStore.restoreAnchor(pendingAnchor)
                    anchorSettled = true
                    onPositionReady()
                }
            },
        )
    }
}

/** PDF 阅读面的回到顶部：与正文列表同一个统一组件，按已滚动距离显隐，点按回到第 1 页顶。 */
@Composable
fun ArticlePdfBackToTop(
    scrollStore: ArticlePdfScrollStore,
    modifier: Modifier = Modifier,
    cliId: String? = null,
) {
    val scope = rememberCoroutineScope()
    UnifiedBackToTop(
        scrolledPx = scrollStore.scrolledPx,
        viewportHeight = scrollStore.viewportHeightPx,
        modifier = modifier,
        cliId = cliId,
        onClick = { scope.launch { scrollStore.animateScrollToTop() } },
    )
}

/**
 * PDF 快速定位：页码胶囊 + 竖向滑块，滚动或拖动时出现，停下 [UnifiedScrollIndicatorAutoHideMs] 后收起。
 * 须放在页面浮层（与回到顶部同层），胶囊玻璃才能采到下方 PDF。
 */
@OptIn(ExperimentalPdfApi::class)
@Composable
internal fun BoxScope.ArticlePdfFastScroller(
    scrollStore: ArticlePdfScrollStore,
    chrome: ArticlePdfChromeStore,
    cliId: String? = null,
    trackCliId: String? = null,
) {
    val scope = rememberCoroutineScope()
    val pageCount = scrollStore.pageCount
    val page by remember(scrollStore) {
        derivedStateOf { scrollStore.geometry()?.currentPage(scrollStore.pageCount) }
    }
    val active = scrollStore.dragging || scrollStore.viewer.gestureState != PdfViewerState.GESTURE_STATE_IDLE
    var visible by remember(scrollStore) { mutableStateOf(false) }
    LaunchedEffect(scrollStore, active, page != null) {
        if (page == null) {
            visible = false
        } else if (active) {
            visible = true
        } else {
            delay(UnifiedScrollIndicatorAutoHideMs)
            visible = false
        }
    }
    UnifiedScrollIndicator(
        visible = visible,
        label = "第 ${page ?: 1} 页，共 $pageCount 页",
        thumbFraction = scrollStore::thumbFraction,
        trackTopPx = scrollStore.topInsetPx,
        trackBottomPx = scrollStore.viewportHeightPx - scrollStore.bottomInsetPx,
        onDragStart = scrollStore::beginDrag,
        onDrag = { fraction -> scope.launch { scrollStore.dragToFraction(fraction) } },
        onDragEnd = scrollStore::endDrag,
        cliId = cliId,
        trackCliId = trackCliId,
        chromeColor = chrome.foreground.value,
        onIndicatorWidthChanged = chrome::setIndicatorWidth,
    )
}

internal suspend fun ArticlePdfScrollStore.samplePdfViewLuminance(
    window: Window,
    chrome: ArticlePdfChromeStore,
    rtl: Boolean,
): Float? {
    val view = boundPdfView()?.takeIf { it.isShown && it.isAttachedToWindow } ?: return null
    val handler = view.handler ?: return null
    val origin = IntArray(2)
    view.getLocationInWindow(origin)
    val area = pdfChromeSampleArea(
        width = view.width,
        height = view.height,
        top = maxOf(topInsetPx, chrome.favoriteBottomInWindow - origin[1]),
        bottomInset = bottomInsetPx,
        indicatorWidth = chrome.indicatorWidth,
        rtl = rtl,
    ) ?: return null
    val source = android.graphics.Rect(
        origin[0] + area.left, origin[1] + area.top,
        origin[0] + area.right, origin[1] + area.bottom,
    )
    return kotlinx.coroutines.suspendCancellableCoroutine { cont ->
        val bitmap = android.graphics.Bitmap.createBitmap(area.width, area.height, android.graphics.Bitmap.Config.ARGB_8888)
        try {
            android.view.PixelCopy.request(
                window, source, bitmap,
                { result ->
                    val value = if (cont.isActive && result == android.view.PixelCopy.SUCCESS) {
                        averageLuminance(bitmap, area.width)
                    } else null
                    bitmap.recycle()
                    if (cont.isActive) cont.resume(value)
                },
                handler,
            )
        } catch (_: IllegalArgumentException) {
            // 切窗时 Surface 可能已经失效；保留上一份前景。
            bitmap.recycle()
            cont.resume(null)
        }
    }
}

private fun averageLuminance(bitmap: android.graphics.Bitmap, stride: Int): Float {
    var sum = 0.0
    val count = bitmap.width * bitmap.height
    val pixels = IntArray(count)
    bitmap.getPixels(pixels, 0, stride, 0, 0, bitmap.width, bitmap.height)
    for (pixel in pixels) {
        val red = (pixel shr 16) and 0xFF
        val green = (pixel shr 8) and 0xFF
        val blue = pixel and 0xFF
        sum += (0.2126 * red + 0.7152 * green + 0.0722 * blue) / 255.0
    }
    return if (count == 0) 0.5f else (sum / count).toFloat()
}

private fun ArticlePdfScrollStore.boundPdfView(): PdfView? = try {
    viewer.javaClass.getMethod("getPdfView\$pdf_compose").invoke(viewer) as? PdfView
} catch (_: ReflectiveOperationException) {
    null
}

/** 阅读器的惯性在私有 OverScroller 上，scrollTo 不会停它，松手后的一甩会把回顶盖掉。 */
private fun stopPdfFling(view: PdfView) {
    val scroller = try {
        PdfView::class.java.getDeclaredField("scroller").apply { isAccessible = true }.get(view)
    } catch (_: ReflectiveOperationException) {
        null
    }
    (scroller as? OverScroller)?.forceFinished(true)
}

