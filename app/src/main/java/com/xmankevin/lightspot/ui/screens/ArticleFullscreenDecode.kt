package com.xmankevin.lightspot.ui.screens

import android.os.Build
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.util.Log
import com.xmankevin.lightspot.ui.article.FULLSCREEN_ZOOM_THRESHOLD
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.model.ListItem
import com.xmankevin.lightspot.data.model.SpanSegment
import com.xmankevin.lightspot.data.image.ArticleImageUrls
import com.xmankevin.lightspot.util.article.ArticleBlockSidecarPersistence
import com.xmankevin.lightspot.data.article.svg.ArticleSvgRenderer
import com.xmankevin.lightspot.util.article.setCoilAnimatablePlaying
import com.xmankevin.lightspot.data.model.ArticleMediaGalleryItem
import com.xmankevin.lightspot.data.article.peekArticleImageHdBitmap
import com.xmankevin.lightspot.data.article.ArticleFullscreenImageSeed
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.lifecycle.Lifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import androidx.compose.ui.window.Dialog
import com.xmankevin.lightspot.data.image.HdrImageDetector
import com.xmankevin.lightspot.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import com.github.chrisbanes.photoview.PhotoView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable

/**
 * 原图下载 + 解码最多同时两张，避免点开全屏时几路 AVIF 一起解把主线程拖死。
 * 共用通道按「正看的页优先、其余先来后到」轮转；另留一条只给用户正看的页，
 * 正看的页不排在慢邻页（一轮里含网络下载）后面干等。排队期间翻到这一页，专用通道空着就立刻进。
 */
private object FullscreenOriginalDecodeGate {
    private enum class Lane { Shared, Focused }

    private class Waiter(val isFocused: () -> Boolean) {
        val turn = CompletableDeferred<Unit>()
        var lane: Lane? = null
    }

    private const val FocusRecheckMs = 120L
    private val lock = Any()
    private var sharedBusy = false
    private var focusedBusy = false
    private val waiters = ArrayList<Waiter>()

    suspend fun <T> withTurn(isFocused: () -> Boolean, block: suspend () -> T): T {
        val lane = acquire(isFocused)
        try {
            return block()
        } finally {
            release(lane)
        }
    }

    private suspend fun acquire(isFocused: () -> Boolean): Lane {
        val waiter = synchronized(lock) {
            claimLocked(isFocused)?.let { return it }
            Waiter(isFocused).also { waiters.add(it) }
        }
        try {
            while (withTimeoutOrNull(FocusRecheckMs) { waiter.turn.await() } == null) {
                val promoted = synchronized(lock) {
                    val canPromote = waiter.lane == null && !focusedBusy && focusedNow(waiter.isFocused)
                    if (canPromote && waiters.remove(waiter)) {
                        focusedBusy = true
                        waiter.lane = Lane.Focused
                    }
                    waiter.lane != null
                }
                if (promoted) break
            }
        } catch (e: CancellationException) {
            val handedOver = synchronized(lock) { if (waiters.remove(waiter)) null else waiter.lane }
            handedOver?.let(::release)
            throw e
        }
        return synchronized(lock) { waiter.lane } ?: Lane.Shared
    }

    private fun claimLocked(isFocused: () -> Boolean): Lane? = when {
        !sharedBusy -> Lane.Shared.also { sharedBusy = true }
        !focusedBusy && focusedNow(isFocused) -> Lane.Focused.also { focusedBusy = true }
        else -> null
    }

    private fun focusedNow(isFocused: () -> Boolean): Boolean = runCatching { isFocused() }.getOrDefault(false)

    private fun release(lane: Lane) {
        val next = synchronized(lock) {
            val pick = when (lane) {
                Lane.Shared -> waiters.firstOrNull { focusedNow(it.isFocused) } ?: waiters.firstOrNull()
                Lane.Focused -> waiters.firstOrNull { focusedNow(it.isFocused) }
            }
            if (pick == null) {
                if (lane == Lane.Shared) sharedBusy = false else focusedBusy = false
            } else {
                waiters.remove(pick)
                pick.lane = lane
            }
            pick
        }
        next?.turn?.complete(Unit)
    }
}

internal fun FullscreenPageImage.recycleIfBitmap() {
    if (this is FullscreenPageImage.StaticBitmap && !bitmap.isRecycled) {
        runCatching { bitmap.recycle() }
    } else if (this is FullscreenPageImage.AnimatedDrawable) {
        setCoilAnimatablePlaying(drawable, false)
    }
}

/** 远端图全屏解码 effect key：仅 url+page，禁止把 [sourceBlocks] 纳入 key（正文后台刷新会反复 2048 解码→ANR）。 */
internal fun fullscreenRemoteImageLaunchedEffectKey(url: String, page: Int): Pair<String, Int> = url to page

/** 内联 SVG 全屏解码 effect key：块列表规模变化时才重试（如预览→全文）。 */
internal fun fullscreenSvgImageLaunchedEffectKey(
    link: String,
    blockIndex: Int,
    page: Int,
    sourceBlocksSize: Int,
): List<Any> = listOf(link, blockIndex, page, sourceBlocksSize)

internal fun copyBitmapPreservingGainmap(source: Bitmap): Bitmap? {
    val cfg = source.config ?: Bitmap.Config.ARGB_8888
    val copy = runCatching { source.copy(cfg, true) }.getOrNull() ?: return null
    // 1.4.7.09：Bitmap.copy() 不复制 gainmap，手动转移使 D13 per-image colorMode 切换能检测到 HDR
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        runCatching { source.gainmap?.let { copy.gainmap = it } }
    }
    return copy
}

/** 首帧同步种图：HD → Coil memory(full/preview)，避免正文图黑遮罩先于原图。 */
internal fun peekFullscreenRemoteImageSeed(
    context: Context,
    url: String,
    layoutWidthPx: Int,
): FullscreenPageImage.StaticBitmap? {
    val seed = ArticleFullscreenImageSeed.warmSeed(context, url, layoutWidthPx) ?: return null
    val copy = copyBitmapPreservingGainmap(seed.bitmap) ?: return null
    if (layoutWidthPx > 0 &&
        !com.xmankevin.lightspot.data.image.LongImageDisplayPolicy.acceptsAsFinal(
            copy.width,
            copy.height,
            layoutWidthPx,
        )
    ) {
        if (!copy.isRecycled) copy.recycle()
        return null
    }
    return FullscreenPageImage.StaticBitmap(copy, provisional = !seed.isFinal)
}

/** 仅 HD；优先用 [peekFullscreenRemoteImageSeed]。 */
internal fun peekFullscreenRemoteImageFromHdCache(url: String): FullscreenPageImage.StaticBitmap? {
    val cached = peekArticleImageHdBitmap(url) ?: return null
    val copy = copyBitmapPreservingGainmap(cached) ?: return null
    return FullscreenPageImage.StaticBitmap(copy)
}

internal suspend fun loadFullscreenRemoteImage(
    context: Context,
    url: String,
    preferredReferer: String?,
    media: com.xmankevin.lightspot.ui.business.media.ArticleMediaFacade,
    viewportWidthPx: Int = 0,
    /** 该页此刻是否是用户正在看的页；排队轮转时据此插到邻页前面。 */
    isFocused: () -> Boolean = { true },
): FullscreenPageImage? {
    val pane = viewportWidthPx.takeIf { it > 0 }
        ?: context.resources.displayMetrics.widthPixels.coerceAtLeast(1)
    com.xmankevin.lightspot.ui.article.LongImageTileCache.peek(url)
        ?.takeIf { tiles -> tiles.isNotEmpty() && tiles.none { it.isRecycled } }
        ?.let { return FullscreenPageImage.LongTiles(it) }
    val cached = peekArticleImageHdBitmap(url)
    android.util.Log.i("LightSpot/FullscreenLoad", "loadFullscreenRemoteImage url=$url cached=${cached != null}")
    cached?.let {
        val shown = if (ArticleImageUrls.isRemoteSvgUrl(url)) {
            ArticleSvgRenderer.cropToDrawnContent(it) ?: it
        } else {
            it
        }
        val accepted = com.xmankevin.lightspot.data.image.LongImageDisplayPolicy.acceptsAsFinal(shown.width, shown.height, pane)
        if (shown !== it) {
            // 裁出来的是新图，不与缓存共用，直接交给全屏；不收就回收。
            if (accepted) return FullscreenPageImage.StaticBitmap(shown)
            shown.recycle()
        } else if (accepted) {
            copyBitmapPreservingGainmap(shown)?.let { copy ->
                android.util.Log.i(
                    "LightSpot/FullscreenLoad",
                    "cache hit copy OK url=$url hasGainmap=${com.xmankevin.lightspot.data.image.HdrImageDetector.hasGainmap(copy)}",
                )
                return FullscreenPageImage.StaticBitmap(copy)
            }
            android.util.Log.w("LightSpot/FullscreenLoad", "cache hit but copy failed url=$url")
        }
    }
    return FullscreenOriginalDecodeGate.withTurn(isFocused) {
        if (ArticleImageUrls.isLikelyGifUrl(url)) {
            var drawable: Drawable? = null
            repeat(3) { attempt ->
                drawable = decodeDrawableForFullscreen(
                    context = context,
                    url = url,
                    preferredReferer = preferredReferer,
                    media = media,
                    bypassMemoryCache = attempt > 0,
                )
                if (drawable != null) return@repeat
                if (attempt < 2) delay(120)
            }
            drawable?.let { FullscreenPageImage.AnimatedDrawable(it) }
        } else {
            var decoded: Bitmap? = null
            repeat(3) { attempt ->
                decoded = decodeBitmapForFullscreen(
                    context = context,
                    url = url,
                    preferredReferer = preferredReferer,
                    media = media,
                    bypassMemoryCache = attempt > 0,
                )
                if (decoded != null) return@repeat
                if (attempt < 2) delay(120)
            }
            val bitmap = decoded
            if (bitmap != null &&
                com.xmankevin.lightspot.data.image.LongImageDisplayPolicy.acceptsAsFinal(bitmap.width, bitmap.height, pane)
            ) {
                ArticleFullscreenImageSeed.markOriginalDecoded(url, bitmap)
                FullscreenPageImage.StaticBitmap(bitmap)
            } else {
                bitmap?.let { if (!it.isRecycled) it.recycle() }
                loadFullscreenLongTiles(context, url, preferredReferer, pane)
            }
        }
    }
}

private suspend fun loadFullscreenLongTiles(
    context: Context,
    url: String,
    preferredReferer: String?,
    paneWidthPx: Int,
): FullscreenPageImage.LongTiles? {
    val bytes = com.xmankevin.lightspot.data.media.LivePhotoOriginalBytes.peekLocal(context, url)
        ?: com.xmankevin.lightspot.data.media.LivePhotoOriginalBytes.load(
            context,
            com.xmankevin.lightspot.data.media.LivePhotoOriginalBytes.LoadRequest(
                displayUrl = url,
                preferredReferer = preferredReferer,
            ),
        )
        ?: return null
    val decoded = com.xmankevin.lightspot.data.image.LongImageRegionEngine.decode(bytes, paneWidthPx) ?: return null
    com.xmankevin.lightspot.ui.article.LongImageTileCache.put(url, decoded.tiles)
    com.xmankevin.lightspot.ui.article.LongImageTileCache.markLong(url)
    return FullscreenPageImage.LongTiles(decoded.tiles)
}

internal suspend fun loadFullscreenInlineSvg(
    context: Context,
    sourceBlocks: List<ArticleBlock>?,
    pageItem: ArticleMediaGalleryItem.InlineSvg,
    media: com.xmankevin.lightspot.ui.business.media.ArticleMediaFacade,
): FullscreenPageImage? {
    val blocks = sourceBlocks ?: return null
    val block = blocks.getOrNull(pageItem.blockIndex) as? ArticleBlock.SvgBlock ?: return null
    val sidecar = media.svgMarkupSidecarStore()
    val raster = media.svgRasterCache()
    val markup = ArticleBlockSidecarPersistence.resolveSvgMarkup(block, sidecar) ?: return null
    val screenWidthPx = context.resources.displayMetrics.widthPixels.coerceAtLeast(1)
    val targetWidthPx = ArticleSvgRenderer.articleSvgTargetWidthPx(screenWidthPx)
    return withContext(Dispatchers.IO) {
        val cached = ArticleSvgRenderer.peekMemoryCached(
            pageItem.link,
            pageItem.blockIndex,
            targetWidthPx,
        )
        val loadedBmp = cached ?: ArticleSvgRenderer.loadRasterBitmap(
            link = pageItem.link,
            blockIndex = pageItem.blockIndex,
            block = block,
            markup = markup,
            targetWidthPx = targetWidthPx,
            rasterCache = raster,
            fullscreen = true,
            preferredReferer = pageItem.link,
        )
        loadedBmp?.let { ArticleSvgRenderer.copyForIndependentLifecycle(it) }
    }?.let { FullscreenPageImage.StaticBitmap(it) }
}

internal suspend fun commitFullscreenPageImage(
    decodedByPage: MutableMap<Int, FullscreenPageImage>,
    page: Int,
    loaded: FullscreenPageImage?,
) {
    if (loaded == null) return
    val replaced = decodedByPage[page]
    decodedByPage[page] = loaded
    replaced?.let { recycleAfterViewSwap(decodedByPage, it) }
}

/**
 * 从 [decodedByPage] 换下或移走的图，等全屏页的 ImageView 换上新图再回收。
 * ImageView 要到下一次组合 update 才换图；当场回收，这之间的绘制会画已回收的位图，整页空一帧。
 * 页面离开组合时协程取消，ImageView 已在 detach 时清空，finally 里照样回收。
 */
internal suspend fun recycleAfterViewSwap(
    decodedByPage: Map<Int, FullscreenPageImage>,
    replaced: FullscreenPageImage,
) {
    if (replaced !is FullscreenPageImage.StaticBitmap) {
        replaced.recycleIfBitmap()
        return
    }
    try {
        repeat(2) { withFrameNanos { } }
    } finally {
        val stillShown = decodedByPage.values.any {
            it is FullscreenPageImage.StaticBitmap && it.bitmap === replaced.bitmap
        }
        if (!stillShown) replaced.recycleIfBitmap()
    }
}

internal fun List<ArticleBlock>.collectImageStats(): ArticleImageStats {
    var imageBlocks = 0
    var inlineSpans = 0

    fun countInlineInSpans(spans: List<SpanSegment>): Int = spans.count { it is SpanSegment.InlineImageSpan }

    fun walkListItems(items: List<ListItem>) {
        items.forEach { item ->
            inlineSpans += countInlineInSpans(item.spans)
            item.children?.let { walkListItems(it) }
        }
    }

    fun walk(blocks: List<ArticleBlock>) {
        blocks.forEach { block ->
            when (block) {
                is ArticleBlock.ImageBlock -> imageBlocks += 1
                is ArticleBlock.HeadingBlock -> inlineSpans += countInlineInSpans(block.spans)
                is ArticleBlock.ParagraphBlock -> inlineSpans += countInlineInSpans(block.spans)
                is ArticleBlock.QuoteBlock -> {
                    inlineSpans += countInlineInSpans(block.spans)
                    if (block.children.isNotEmpty()) walk(block.children)
                }
                is ArticleBlock.ListBlock -> block.items.forEach { item ->
                    inlineSpans += countInlineInSpans(item.spans)
                    item.children?.let { walkListItems(it) }
                }
                is ArticleBlock.DefinitionListBlock -> block.items.forEach { item ->
                    inlineSpans += countInlineInSpans(item.term)
                    item.definitions.forEach { def -> inlineSpans += countInlineInSpans(def) }
                }
                is ArticleBlock.TableBlock -> {
                    block.caption?.let { inlineSpans += countInlineInSpans(it) }
                    block.rows.forEach { row ->
                        row.cells.forEach { cell -> inlineSpans += countInlineInSpans(cell.spans) }
                    }
                }
                is ArticleBlock.CollapsibleBlock -> walk(block.children)
                else -> Unit
            }
        }
    }

    walk(this)
    return ArticleImageStats(imageBlockCount = imageBlocks, inlineImageSpanCount = inlineSpans)
}

/** 按正文顺序收集 [ArticleBlock.ImageBlock] 的 URL（含引用、折叠块内图片），用于大图左右滑动浏览。 */
internal fun List<ArticleBlock>.orderedImageBlockUrls(): List<String> {
    val out = ArrayList<String>()
    fun walk(blocks: List<ArticleBlock>) {
        blocks.forEach { block ->
            when (block) {
                is ArticleBlock.ImageBlock -> {
                    val u = block.url.trim()
                    if (u.isNotEmpty()) out.add(u)
                }
                is ArticleBlock.QuoteBlock -> if (block.children.isNotEmpty()) walk(block.children)
                is ArticleBlock.CollapsibleBlock -> walk(block.children)
                else -> Unit
            }
        }
    }
    walk(this)
    return out
}

internal const val FULLSCREEN_PHOTO_VIEW_CONTAINER_TAG = 0x7F050001
internal const val FULLSCREEN_WAS_HERO_TAG = 0x7F050002
internal const val FULLSCREEN_VIEWPORT_SIZE_TAG = 0x7F050003
internal const val FULLSCREEN_HDR_SURFACE_TAG = 0x7F050004

/**
 * 全屏静图手势同步：播放时强制回 fit。
 *
 * 全屏已按 gainmap 切窗口 COLOR_MODE_HDR，PhotoView 直接画 gainmap 位图。
 * **禁止**再挂 UltraHdrGLSurfaceView underlay：与正文 HDR Surface 双开/进出场
 * create-destroy 会造成明显闪屏（尤其 HDR 实况）。
 */
internal fun syncFullscreenHdrStillUnderlay(
    container: android.widget.FrameLayout,
    photoView: com.github.chrisbanes.photoview.PhotoView,
    @Suppress("UNUSED_PARAMETER") bitmap: Bitmap?,
    livePlaying: Boolean,
    @Suppress("UNUSED_PARAMETER") hdrDisplayEnabled: Boolean,
    @Suppress("UNUSED_PARAMETER") inHeroPhase: Boolean,
    @Suppress("UNUSED_PARAMETER") videoHasFirstFrame: Boolean = false,
) {
    // 清掉历史 underlay（旧包/热重载残留）
    val legacy = container.getTag(FULLSCREEN_HDR_SURFACE_TAG)
        as? com.xmankevin.lightspot.ui.unified.hdr.UltraHdrGLSurfaceView
    if (legacy != null) {
        container.removeView(legacy)
        container.setTag(FULLSCREEN_HDR_SURFACE_TAG, null)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching { legacy.release() }
        }
    }
    if (livePlaying && photoView.scale > photoView.minimumScale * FULLSCREEN_ZOOM_THRESHOLD) {
        photoView.setScale(photoView.minimumScale, false)
    }
    // 静图始终可见垫底；视频层首帧前 INVISIBLE，禁止再改 imageAlpha 制造闪一下
    photoView.imageAlpha = 255
}

/** 单窗口全屏 overlay（根级 [ArticleFullscreenGalleryHost] 渲染；禁止 Compose Dialog 第二 DecorView）。 */
