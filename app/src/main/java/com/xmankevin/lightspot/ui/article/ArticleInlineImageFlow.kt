package com.xmankevin.lightspot.ui.article

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Dimension
import coil3.size.Size
import com.xmankevin.lightspot.data.image.ArticleAvifHeaderPolicy
import com.xmankevin.lightspot.data.image.ArticleImageCacheKeys
import com.xmankevin.lightspot.data.image.ArticleImageNoGainmapStore
import com.xmankevin.lightspot.ui.unified.LocalFastScrolling
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import com.xmankevin.lightspot.cli.cliHit
import com.xmankevin.lightspot.data.image.scheduleImageCachePersist
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.util.network.UrlOriginUtil
import kotlin.math.abs
import kotlin.math.min

internal sealed class ArticleSpanChunk {
    data class Text(val spans: List<SpanSegment>) : ArticleSpanChunk()
    data class Image(val url: String) : ArticleSpanChunk()
}

/** 一段里连续的文字，或换到下一行的一组图。图不留在文字行内。 */
internal sealed class ArticleInlineRun {
    data class Text(val spans: List<SpanSegment>) : ArticleInlineRun()
    data class Images(val urls: List<String>) : ArticleInlineRun()
}

/** 行内图与前后文字拆开，供测试锁定「图不留在同一段文字里」的切分。 */
internal fun chunkSpansAroundImages(spans: List<SpanSegment>): List<ArticleSpanChunk> {
    val out = ArrayList<ArticleSpanChunk>()
    val buffer = ArrayList<SpanSegment>()
    fun flush() {
        if (buffer.isEmpty()) return
        out.add(ArticleSpanChunk.Text(buffer.toList()))
        buffer.clear()
    }
    for (span in spans) {
        if (span is SpanSegment.InlineImageSpan && span.url.isNotBlank()) {
            flush()
            out.add(ArticleSpanChunk.Image(span.url))
        } else {
            buffer.add(span)
        }
    }
    flush()
    return out
}

/** 连续图片收成一组，和前后文字各自占行。 */
internal fun inlineRuns(spans: List<SpanSegment>): List<ArticleInlineRun> {
    val out = ArrayList<ArticleInlineRun>()
    val images = ArrayList<String>()
    fun flushImages() {
        if (images.isEmpty()) return
        out.add(ArticleInlineRun.Images(images.toList()))
        images.clear()
    }
    for (chunk in chunkSpansAroundImages(spans)) {
        when (chunk) {
            is ArticleSpanChunk.Text -> {
                flushImages()
                out.add(ArticleInlineRun.Text(chunk.spans))
            }
            is ArticleSpanChunk.Image -> images.add(chunk.url)
        }
    }
    flushImages()
    return out
}

/**
 * 宽高还是 0 的槽不进预取窗。只比视口上下多出一小段，避免整篇图一起解码。
 */
internal fun inlineImageInPrefetchWindow(
    top: Float,
    bottom: Float,
    viewHeight: Float,
    aheadFraction: Float = 0.15f,
): Boolean {
    val height = bottom - top
    if (height <= 1f || viewHeight <= 1f) return false
    val prefetch = viewHeight * aheadFraction
    return bottom >= -prefetch && top <= viewHeight + prefetch
}

/**
 * 图按像素宽高显示，宽不超过正文栏。窄图保持原宽，不拉成页宽。
 * 还没解码时用待定尺寸，同样不超过栏宽。
 */
internal fun inlineImageDisplayPx(
    decodedW: Int,
    decodedH: Int,
    maxWidthPx: Int,
    pendingWPx: Int,
    pendingHPx: Int,
): Pair<Int, Int> {
    val cap = if (maxWidthPx <= 0 || maxWidthPx == Constraints.Infinity) {
        pendingWPx.coerceAtLeast(1)
    } else {
        maxWidthPx
    }
    if (decodedW <= 0 || decodedH <= 0) {
        val w = pendingWPx.coerceAtMost(cap).coerceAtLeast(1)
        val h = if (pendingWPx > 0) {
            (w.toLong() * pendingHPx / pendingWPx).toInt().coerceAtLeast(1)
        } else {
            pendingHPx.coerceAtLeast(1)
        }
        return w to h
    }
    val w = min(decodedW, cap).coerceAtLeast(1)
    val h = (w.toLong() * decodedH / decodedW).toInt().coerceAtLeast(1)
    return w to h
}

private val InlineImagePendingWidth = 160.dp
private val InlineImagePendingHeight = 96.dp

/** 屏幕上同时开几张还没解过的图。一次只开一张会让整屏转圈排队；开太多又会把解码器拖死。 */
private val ArticleInlineDecodePermits = Semaphore(permits = 4)

internal class ArticleInlineReachStore {
    private val furthest = mutableIntStateOf(-1)

    fun note(index: Int) {
        if (index > furthest.intValue) furthest.intValue = index
    }

    /** 快照状态：预取在 snapshotFlow 里读它，进到新图时被唤醒。 */
    fun furthest(): Int = furthest.intValue
}

/** 停着时提前 8 张。这次滑动越远，提前解开的张数越多。 */
internal fun inlineLookaheadAheadCount(scrollDistanceRows: Int): Int =
    8 + scrollDistanceRows.coerceAtLeast(0)

/**
 * 已经进过视口的图之后再提前解。
 * [includeLeading] 时把视口最前那张也算进去：快滑时它自己的解码还没开工。
 */
internal fun inlineLookaheadRange(
    furthest: Int,
    urlCount: Int,
    ahead: Int = 8,
    includeLeading: Boolean = false,
): IntRange {
    if (furthest < 0 || urlCount <= 0 || ahead <= 0) return IntRange.EMPTY
    val start = if (includeLeading) furthest.coerceAtLeast(0) else furthest + 1
    val endExclusive = minOf(urlCount, start + ahead)
    if (start >= endExclusive) return IntRange.EMPTY
    return start until endExclusive
}

/** 一张行内图占着解码名额的最长时间；成功和失败都会提前放开，这只兜没有任何回调的情况。 */
private const val InlineDecodeSettleTimeoutMs = 12_000L

/** 正文显示用的解码还在排队或进行时为 true。HDR 原图探测让路，不抢这几个解码名额。 */
internal object ArticleInlineDecodeGate {
    private val running = kotlinx.coroutines.flow.MutableStateFlow(0)
    @PublishedApi
    internal val visibleHdrPending = kotlinx.coroutines.flow.MutableStateFlow(0)

    suspend fun <T> occupy(block: suspend () -> T): T {
        running.update { it + 1 }
        try {
            return block()
        } finally {
            running.update { it - 1 }
        }
    }

    /** 等到没有正文解码在跑，且静候 [quietMs] 期间也没有新解码开始。 */
    suspend fun awaitQuiet(quietMs: Long) {
        while (true) {
            running.first { it == 0 }
            delay(quietMs)
            if (running.value == 0) return
        }
    }

    /** 屏外预取开下一张前等：没有解码在跑，且没有已组合的 HDR 图在排队。 */
    suspend fun awaitPrefetchTurn() {
        kotlinx.coroutines.flow.combine(running, visibleHdrPending) { busy, hdr -> busy == 0 && hdr == 0 }
            .first { it }
    }

    /**
     * 已组合的 HDR 图（含列表提前组合的视口邻近项）从排队到解完都占着优先权，屏外预取在此期间不开新任务。
     * 提前组合的项马上就进视口，按同一优先级算，不另分档。
     */
    inline fun <T> withVisibleHdrPriority(block: () -> T): T {
        visibleHdrPending.update { it + 1 }
        try {
            return block()
        } finally {
            visibleHdrPending.update { it - 1 }
        }
    }
}

private const val InlineImageMemoEntries = 1024

/** 进程级小表按最近使用淘汰：长时间读很多篇文章也不会无限长。 */
private fun <V> boundedMemo(): MutableMap<String, V> = java.util.Collections.synchronizedMap(
    object : LinkedHashMap<String, V>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, V>?): Boolean = size > InlineImageMemoEntries
    },
)

private object ArticleInlineImageCache {
    private val sizes = boundedMemo<Pair<Int, Int>>()
    /** 同一页可能有两张同网址的图：一个网址挂多个等待者，解完或失败一起放行。 */
    private val gates = java.util.concurrent.ConcurrentHashMap<String, MutableSet<CompletableDeferred<Unit>>>()
    private val decodeCaps = boundedMemo<Int>()

    fun size(url: String): Pair<Int, Int>? = sizes[url]

    fun put(url: String, width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        sizes[url] = width to height
        release(url)
    }

    /** 解码结束（成功或失败）：放开排队名额，HDR 与预取不再白等。 */
    fun release(url: String) {
        gates[url]?.forEach { it.complete(Unit) }
    }

    /** 解码上限跟着栏宽走：旋转屏幕、改窗格宽之后按新栏宽重算，同一栏宽下预取和显示用同一个值。 */
    fun decodeCap(url: String, columnPx: Int): Int? =
        if (columnPx > 0) decodeCaps[decodeCapKey(url, columnPx)] else null

    fun setDecodeCapIfAbsent(url: String, columnPx: Int, px: Int): Int {
        if (columnPx <= 0 || px <= 0) return px
        return decodeCaps.putIfAbsent(decodeCapKey(url, columnPx), px) ?: px
    }

    private fun decodeCapKey(url: String, columnPx: Int) = "$columnPx|$url"

    private val columnWidthPx = java.util.concurrent.atomic.AtomicInteger(0)

    fun noteColumn(px: Int) {
        if (px > 0 && px != androidx.compose.ui.unit.Constraints.Infinity) {
            columnWidthPx.set(px)
        }
    }

    fun columnPx(): Int = columnWidthPx.get()

    fun arm(url: String, gate: CompletableDeferred<Unit>) {
        gates.computeIfAbsent(url) { java.util.concurrent.ConcurrentHashMap.newKeySet() }.add(gate)
        if (sizes.containsKey(url)) gate.complete(Unit)
    }

    fun disarm(url: String, gate: CompletableDeferred<Unit>) {
        gates.computeIfPresent(url) { _, waiting -> waiting.apply { remove(gate) }.takeIf { it.isNotEmpty() } }
    }
}

internal fun inlineImageShowsCached(
    remembered: Boolean,
    chromeMounted: Boolean,
): Boolean = remembered || chromeMounted

/**
 * 正文里的图：自己占一行，宽为像素宽和栏宽里较小的那个。
 * 进入预取窗才挂 [ArticleInScopeStillImage]（HDR / 实况 / 长图与正文图同一条管线）。
 * 位置只写进非 Snapshot 的锚点，禁止每帧写状态。
 */
@Composable
internal fun ArticleInlinePipelineSlot(
    url: String,
    modifier: Modifier = Modifier,
    articleLink: String? = null,
    onImageClick: ((String, IntRect) -> Unit)? = null,
    mediaDecodeAllowed: Boolean = true,
    imageOrdinal: Int = -1,
    reach: ArticleInlineReachStore? = null,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val context = LocalContext.current
    val boundsHolder = remember(url) { ArticleImageWindowBoundsHolder() }
    val onClick = rememberUpdatedState(onImageClick)
    val rememberedSize = ArticleInlineImageCache.size(url)
    val savedCap = ArticleInlineImageCache.decodeCap(url, ArticleInlineImageCache.columnPx())
        ?: rememberedSize?.first
        ?: 0
    var inWindow by remember(url) { mutableStateOf(false) }
    var chromeMounted by remember(url) {
        mutableStateOf(savedCap > 0 && inlineImageShowsCached(rememberedSize != null, chromeMounted = false))
    }
    var livePlaying by remember(url) { mutableStateOf(false) }
    var columnPx by remember(url) { mutableIntStateOf(0) }
    var decodeCapPx by remember(url) { mutableIntStateOf(savedCap) }
    var displayFile by remember(url) { mutableStateOf(ArticleImageNoGainmapStore.knownDisplayFile(url, savedCap)) }
    val fastScrolling = LocalFastScrolling.current
    val fastScrollingState = rememberUpdatedState(fastScrolling)
    LaunchedEffect(url, mediaDecodeAllowed, columnPx) {
        if (!mediaDecodeAllowed) return@LaunchedEffect
        val column = columnPx
        if (column <= 0) return@LaunchedEffect
        val decodePx = ArticleInlineImageCache.decodeCap(url, column) ?: run {
            val sniffed = ArticleImageNoGainmapStore.sniffInlineHeader(context, url)
            val cap = ArticleAvifHeaderPolicy.decodeWidthPx(sniffed?.first ?: rememberedSize?.first ?: 0, column)
            ArticleInlineImageCache.setDecodeCapIfAbsent(url, column, cap)
        }
        decodeCapPx = decodePx
        val stored = ArticleImageNoGainmapStore.storedDisplayFile(context, url, decodePx)
        displayFile = stored
        if (stored != null) {
            ArticleImageNoGainmapStore.mark(url)
            chromeMounted = true
            return@LaunchedEffect
        }
        if (chromeMounted || ArticleInlineImageCache.size(url) != null) {
            chromeMounted = true
            return@LaunchedEffect
        }
        snapshotFlow { inWindow && !fastScrollingState.value }.filter { it }.first()
        if (ArticleInlineImageCache.size(url) != null) {
            chromeMounted = true
            return@LaunchedEffect
        }
        ArticleInlineDecodeGate.occupy {
            ArticleInlineDecodePermits.withPermit {
                val gate = CompletableDeferred<Unit>()
                ArticleInlineImageCache.arm(url, gate)
                chromeMounted = true
                try {
                    withTimeoutOrNull(InlineDecodeSettleTimeoutMs) { gate.await() }
                } finally {
                    ArticleInlineImageCache.disarm(url, gate)
                }
            }
        }
    }
    var previewDecoded by remember(url) { mutableStateOf(false) }
    // 只有这里会读回落盘小图，所以落盘也只在这里：预览解完、按同一宽度键存，证明不了无增益图就不存。
    LaunchedEffect(url, previewDecoded, decodeCapPx) {
        if (!previewDecoded || decodeCapPx <= 0 || displayFile != null) return@LaunchedEffect
        ArticleImageNoGainmapStore.rememberPlainStillIfKnown(context, url, decodeCapPx, storeDisplay = true)
    }
    var decodedW by remember(url) { mutableIntStateOf(rememberedSize?.first ?: 0) }
    var decodedH by remember(url) { mutableIntStateOf(rememberedSize?.second ?: 0) }
    val pendingWPx = with(density) { InlineImagePendingWidth.roundToPx() }
    val pendingHPx = with(density) { InlineImagePendingHeight.roundToPx() }
    DisableSelection {
        BoxWithConstraints(modifier.wrapContentWidth(Alignment.Start)) {
            val (wPx, hPx) = inlineImageDisplayPx(
                decodedW = decodedW,
                decodedH = decodedH,
                maxWidthPx = constraints.maxWidth,
                pendingWPx = pendingWPx,
                pendingHPx = pendingHPx,
            )
            val widthDp = with(density) { wPx.toDp() }
            val heightDp = with(density) { hPx.toDp() }
            val decodeWidthPx = run {
                val cap = if (decodeCapPx > 0) decodeCapPx else constraints.maxWidth
                if (cap <= 0 || cap == Constraints.Infinity) pendingWPx else cap
            }
            SideEffect {
                val measured = constraints.maxWidth
                if (measured > 0 && measured != columnPx) columnPx = measured
                ArticleInlineImageCache.noteColumn(measured)
            }
            Box(
                Modifier
                    .size(widthDp, heightDp)
                    .clip(ArticleImageShape)
                    .cliHit("article.gallery.open.$url")
                    .onGloballyPositioned { coords ->
                        val rect = coords.boundsInWindow()
                        boundsHolder.bounds = rect.roundToIntRect()
                        val ahead = if (fastScrollingState.value) 0.15f else 1f
                        val visible = inlineImageInPrefetchWindow(
                            top = rect.top,
                            bottom = rect.bottom,
                            viewHeight = view.height.toFloat(),
                            aheadFraction = ahead,
                        )
                        if (visible && imageOrdinal >= 0) reach?.note(imageOrdinal)
                        if (visible != inWindow) inWindow = visible
                    },
            ) {
                if (decodeCapPx > 0 && inlineImageShowsCached(
                        remembered = ArticleInlineImageCache.size(url) != null || decodedW > 0,
                        chromeMounted = chromeMounted,
                    )
                ) {
                    ArticleInScopeStillImage(
                        url = url,
                        modifier = Modifier.fillMaxSize(),
                        preferredReferer = UrlOriginUtil.urlOrigin(articleLink),
                        previewTargetWidthPx = decodeWidthPx,
                        onImageCached = { cachedUrl, base64 ->
                            scheduleImageCachePersist(cachedUrl, base64)
                        },
                        livePlaying = livePlaying,
                        displayFile = displayFile,
                        onImageLoadFailed = { ArticleInlineImageCache.release(url) },
                        onImageSizeResolved = { width, height ->
                            if (width > 0 && height > 0) {
                                previewDecoded = true
                                ArticleInlineImageCache.put(url, width, height)
                                if (width != decodedW || height != decodedH) {
                                    decodedW = width
                                    decodedH = height
                                }
                            }
                        },
                    )
                } else {
                    ArticleImageBlockPlaceholder()
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(url) {
                            detectTapGestures(
                                onTap = { onClick.value?.invoke(url, boundsHolder.bounds) },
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
}

/**
 * 视口里的图先解开。它们解完后，按同样的宽度和缓存键再解后面几张，
 * 用户滑到下一屏时直接命中，不再从零排队。快滑时不新开，避免把飞过的图都解一遍。
 */
@Composable
internal fun ArticleInlineLookahead(
    urls: List<String>,
    listState: LazyListState,
    articleLink: String?,
    reach: ArticleInlineReachStore,
    mediaDecodeAllowed: Boolean,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val fastScrolling = LocalFastScrolling.current
    val fastScrollingState = rememberUpdatedState(fastScrolling)
    val urlsState = rememberUpdatedState(urls)
    LaunchedEffect(articleLink, mediaDecodeAllowed) {
        if (!mediaDecodeAllowed) return@LaunchedEffect
        val referer = UrlOriginUtil.urlOrigin(articleLink)
        val failed = HashSet<String>()
        val settled = HashSet<String>()
        var gestureOrigin = -1
        while (true) {
            val current = urlsState.value
            val fast = fastScrollingState.value
            val row = listState.firstVisibleItemIndex
            val furthest = reach.furthest()
            if (!fast || gestureOrigin < 0) gestureOrigin = row
            val distance = if (fast) abs(row - gestureOrigin) else 0
            val range = inlineLookaheadRange(
                furthest = furthest,
                urlCount = current.size,
                ahead = inlineLookaheadAheadCount(distance),
                includeLeading = fast,
            )
            val next = range.firstOrNull { index ->
                val url = current[index]
                url !in failed && url !in settled && ArticleInlineImageCache.size(url) == null
            }
            if (next == null) {
                snapshotFlow {
                    urlsState.value !== current ||
                        fastScrollingState.value != fast ||
                        listState.firstVisibleItemIndex != row ||
                        reach.furthest() != furthest
                }.first { it }
                continue
            }
            // 快滑时屏幕上的图还没开始解，提前解继续往前赶。停下后让屏幕上的图先用解码器。
            if (!fast) ArticleInlineDecodeGate.awaitPrefetchTurn()
            val url = current[next]
            val decoded = ArticleInlineDecodeGate.occupy {
                prefetchInlineStill(context, url, referer, view.width, density, settled)
            }
            if (!decoded) failed.add(url)
        }
    }
}

private suspend fun prefetchInlineStill(
    context: android.content.Context,
    url: String,
    referer: String?,
    viewWidthPx: Int,
    density: androidx.compose.ui.unit.Density,
    settled: MutableSet<String>,
    io: CoroutineDispatcher = Dispatchers.IO,
): Boolean {
    val column = ArticleInlineImageCache.columnPx().takeIf { it > 0 }
        ?: with(density) { (viewWidthPx - 32.dp.toPx()).toInt().coerceAtLeast(1) }
    val sniffed = ArticleImageNoGainmapStore.sniffInlineHeader(context, url)
    if (sniffed != null && sniffed.first > 0 && sniffed.second >= sniffed.first * 3) {
        settled.add(url)
        return true
    }
    val decodePx = ArticleInlineImageCache.decodeCap(url, column)
        ?: ArticleInlineImageCache.setDecodeCapIfAbsent(
            url,
            column,
            ArticleAvifHeaderPolicy.decodeWidthPx(sniffed?.first ?: 0, column),
        )
    val stored = ArticleImageNoGainmapStore.storedDisplayFile(context, url, decodePx)
    if (stored != null) {
        settled.add(url)
        return true
    }
    val memoryKey = ArticleImageCacheKeys.preview(url, decodePx)
    val loader = SingletonImageLoader.get(context)
    val cached = loader.memoryCache?.get(MemoryCache.Key(memoryKey))?.image
    if (cached != null && cached.width > 0 && cached.height > 0) {
        ArticleInlineImageCache.put(url, cached.width, cached.height)
        return true
    }
    val request = ImageRequest.Builder(context)
        .data(url)
        .memoryCacheKey(memoryKey)
        .diskCacheKey(ArticleImageCacheKeys.full(url))
        .memoryCachePolicy(CachePolicy.ENABLED)
        .diskCachePolicy(CachePolicy.ENABLED)
        .networkCachePolicy(CachePolicy.ENABLED)
        .size(Size(Dimension.Pixels(decodePx), Dimension.Undefined))
        .apply {
            if (referer != null) {
                httpHeaders(
                    NetworkHeaders.Builder()
                        .set("Referer", referer)
                        .set(
                            "User-Agent",
                            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36",
                        )
                        .build(),
                )
            }
        }
        .build()
    val result = withContext(io) { loader.execute(request) }
    val image = (result as? SuccessResult)?.image ?: return false
    if (image.width <= 0 || image.height <= 0) return false
    ArticleInlineImageCache.put(url, image.width, image.height)
    return true
}
