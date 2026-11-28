package com.xmankevin.lightspot.ui.business
import com.xmankevin.lightspot.ui.unified.LocalFastScrolling
import android.content.Context
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.res.painterResource
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import com.xmankevin.lightspot.ui.unified.observe.ScreenNodeSpec
import com.xmankevin.lightspot.ui.unified.observe.screenNode
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.material3.MaterialTheme
import coil3.SingletonImageLoader
import coil3.compose.rememberAsyncImagePainter
import coil3.compose.AsyncImagePainter
import coil3.compose.SubcomposeAsyncImage
import coil3.memory.MemoryCache
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import coil3.request.bitmapConfig
import coil3.request.crossfade
import coil3.size.Dimension
import coil3.size.Size
import coil3.toBitmap
import com.xmankevin.lightspot.R
import com.xmankevin.lightspot.data.image.scheduleImageCachePersistFromCoil
/** 抽样步长与最大边长，控制透明检测性能 */
private const val SAMPLE_STEP = 8
private const val MAX_SAMPLE_SIZE = 80
/** 透明像素占比超过此阈值则视为“近乎全透明”，显示占位图 */
private const val TRANSPARENT_RATIO_THRESHOLD = 0.9f
private const val FAST_SCROLL_CACHE_SUFFIX = "_fastscroll"
private const val NO_REFERER_RETRY_SUFFIX = "_noref"

/**
 * 跨 LazyColumn item dispose 的 painter 缓存：item 被 dispose 时 remember 释放 lastSuccessPainter，
 * 重新进入视口 painter 重建（painterHash 变）Empty→Success 期间渲染空帧=闪。
 * 用 file-level LRU 缓存上一成功 painter，painter 重建未 Success 前用缓存 painter 渲染，无空帧。
 * 限制 30 条避免内存泄漏。
 */
private val crossDisposeSuccessPainterCache = object : LinkedHashMap<String, AsyncImagePainter>(16, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, AsyncImagePainter>?): Boolean = size > 30
}

data class UnifiedImageCacheKeys(
    val memoryKey: String,
    val diskKey: String
)

internal fun resolveInitialImageModel(
    model: String,
    validCachedDataUri: String?,
    enableDataUriCache: Boolean
): String = if (enableDataUriCache && validCachedDataUri != null) validCachedDataUri else model

internal fun shouldPersistDataUriCache(
    model: String,
    enableDataUriCache: Boolean
): Boolean = enableDataUriCache &&
    (model.startsWith("http://", ignoreCase = true) || model.startsWith("https://", ignoreCase = true))

internal fun shouldPersistRemoteImageOnLoad(
    model: String,
    enableDataUriCache: Boolean,
    hasOnImageCachedCallback: Boolean,
): Boolean {
    val isHttp = model.startsWith("http://", ignoreCase = true) ||
        model.startsWith("https://", ignoreCase = true)
    if (!isHttp) return false
    return enableDataUriCache || hasOnImageCachedCallback
}

/**
 * C3：保守判定图片是否可以安全降级为 RGB_565 解码。
 *
 * 仅当 URL 路径扩展名**明确**为 `.jpg` / `.jpeg` 时放行；其余一律返回 false 并保持 ARGB_8888。
 *
 * 不放行的情况（保持 ARGB_8888）：
 * - `.png` / `.gif`：可能含透明通道；
 * - `.webp`：webp 规范支持透明通道，源站难以保证不透明，保守处理；
 * - `data:` URI：无法从 URL 断定 MIME，保守处理；
 * - `.heic` / `.avif` / `.jpeg_r`（1.4.7.09 局部 HDR）：HDR 源禁用 RGB_565，避免丢 gainmap；
 * - query/fragment 后缀污染、或无扩展名：无法确认格式，保守处理。
 *
 * 返回 true 时，调用方才可以给 Coil 请求附加 `bitmapConfig(RGB_565)`，解码耗时和内存减半。
 *
 * **Ultra HDR JPEG（gainmap）说明**：扩展名仍 `.jpg`，URL 无法区分；正文走 RGB_565 会丢 gainmap
 * 按 SDR 显示（可接受，正文列表低内存优先）。全屏查看走 [FullscreenImageOverlay] 独立解码
 * （不强制 RGB_565，默认 HARDWARE 保留 gainmap），`hasGainmap()` 为 true 时切窗口 HDR（D5）。
 */
internal fun isLikelyOpaqueImageFormat(model: String): Boolean {
    if (model.isBlank()) return false
    if (model.startsWith("data:", ignoreCase = true)) return false
    val pathOnly = model
        .substringBefore('?')
        .substringBefore('#')
        .substringAfterLast('/')
        .lowercase()
    // HDR 源扩展名（heic/avif/jpeg_r）显式禁 RGB_565；.jpg/.jpeg 放行（Ultra HDR JPEG 罕见，正文 SDR 可接受）
    if (pathOnly.endsWith(".heic") || pathOnly.endsWith(".avif") || pathOnly.endsWith(".jpeg_r")) return false
    return pathOnly.endsWith(".jpg") || pathOnly.endsWith(".jpeg")
}

fun resolveUnifiedImageCacheKeys(
    model: String,
    memoryCacheKeyOverride: String?,
    diskCacheKeyOverride: String?,
    isFastScrolling: Boolean,
    retriedWithoutReferer: Boolean
): UnifiedImageCacheKeys {
    val baseMemoryKey = memoryCacheKeyOverride ?: "img_$model"
    val baseDiskKey = diskCacheKeyOverride ?: baseMemoryKey
    val speedSuffix = if (isFastScrolling) FAST_SCROLL_CACHE_SUFFIX else ""
    val retrySuffix = if (retriedWithoutReferer) NO_REFERER_RETRY_SUFFIX else ""
    return UnifiedImageCacheKeys(
        memoryKey = baseMemoryKey + speedSuffix + retrySuffix,
        diskKey = baseDiskKey + speedSuffix + retrySuffix
    )
}

/** Coil 内存已有 preview/full 条目（同步探测，不走磁盘 IO）。 */
internal fun peekUnifiedImageMemoryCacheHit(
    context: Context,
    memoryKey: String,
): Boolean {
    val loader = SingletonImageLoader.get(context)
    return loader.memoryCache?.get(MemoryCache.Key(memoryKey)) != null
}

/** Coil 内存/磁盘已有条目（含磁盘；仅非热路径使用）。 */
internal fun peekUnifiedImageCacheHit(
    context: Context,
    memoryKey: String,
    diskKey: String,
): Boolean {
    if (peekUnifiedImageMemoryCacheHit(context, memoryKey)) return true
    val diskCache = SingletonImageLoader.get(context).diskCache ?: return false
    return diskCache.openSnapshot(diskKey)?.use { true } == true
}

/**
 * 使用 ImageView 显示任意 drawable / mipmap（含 adaptive-icon）。
 * Compose [painterResource] 只支持 VectorDrawable 与 PNG/JPG/WEBP，拿启动图标会闪退。
 */
@Composable
fun UnifiedResourceImage(
    resId: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
) {
    AndroidView(
        modifier = modifier,
        factory = {
            android.widget.ImageView(it).apply {
                importantForAccessibility = if (contentDescription.isNullOrBlank()) {
                    android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
                } else {
                    android.view.View.IMPORTANT_FOR_ACCESSIBILITY_YES
                }
                this.contentDescription = contentDescription
                scaleType = when (contentScale) {
                    ContentScale.Fit -> android.widget.ImageView.ScaleType.FIT_CENTER
                    ContentScale.Crop -> android.widget.ImageView.ScaleType.CENTER_CROP
                    ContentScale.FillBounds -> android.widget.ImageView.ScaleType.FIT_XY
                    ContentScale.Inside -> android.widget.ImageView.ScaleType.CENTER_INSIDE
                    ContentScale.FillHeight -> android.widget.ImageView.ScaleType.FIT_END
                    ContentScale.FillWidth -> android.widget.ImageView.ScaleType.FIT_START
                    ContentScale.None -> android.widget.ImageView.ScaleType.CENTER
                    else -> android.widget.ImageView.ScaleType.FIT_CENTER
                }
            }
        },
        update = { view ->
            view.contentDescription = contentDescription
            view.setImageResource(resId)
        },
    )
}

/**
 * 抽样检测 drawable 是否近乎全透明/无有效像素。
 */
private fun isMostlyTransparent(drawable: Drawable): Boolean {
    val bitmap = when (drawable) {
        is BitmapDrawable -> drawable.bitmap
        else -> null
    } ?: return false
    if (!bitmap.isMutable && bitmap.config == null) return false
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return true
    val step = maxOf(1, minOf(SAMPLE_STEP, w.coerceAtMost(h) / 16))
    val maxDim = minOf(MAX_SAMPLE_SIZE, maxOf(w, h))
    val scale = if (maxOf(w, h) > maxDim) maxDim.toFloat() / maxOf(w, h) else 1f
    val sampleW = (w * scale).toInt().coerceAtLeast(1)
    val sampleH = (h * scale).toInt().coerceAtLeast(1)
    var total = 0
    var transparent = 0
    for (y in 0 until sampleH step step) {
        for (x in 0 until sampleW step step) {
            total++
            val px = (x / scale).toInt().coerceIn(0, w - 1)
            val py = (y / scale).toInt().coerceIn(0, h - 1)
            val alpha = if (bitmap.hasAlpha()) {
                (bitmap.getPixel(px, py) shr 24) and 0xFF
            } else 255
            if (alpha < 128) transparent++
        }
    }
    if (total == 0) return true
    return (transparent.toFloat() / total) >= TRANSPARENT_RATIO_THRESHOLD
}

/**
 * 统一图片展示组件（1.0.6 逻辑）。用于列表卡片、全屏弹窗等场景。
 * 单图 URL：有则加载，加载成功后若近乎全透明则显示占位图；无 URL、加载失败或透明时显示占位图。
 *
 * @param model 图片 URL，为 null 时显示占位图（若 [placeholderResId] 非 null）
 * @param placeholderResId 无 URL、加载失败或透明图时的占位图资源；传 null 则仅显示纯色背景，不显示应用图标
 * @param loadingBackgroundColor 加载中/失败时的背景色；为 null 时使用 [MaterialTheme.colorScheme.surfaceVariant]。全屏场景传 Black 可避免灰块闪烁
 * @param loadingContent 加载中时展示的内容；为 null 时使用纯色背景
 * @param initialCachedDataUri 可选：已解析的 data URI（如全屏预览时传入本地缓存），优先使用、fallback 为 model 网络加载
 * @param memoryCacheKeyOverride 可选：与封面同图时传入与 FeedCard 一致的 key（见 FeedCoverImageCacheKeys），复用封面缓存以正常显示
 * @param diskCacheKeyOverride 可选：与 memoryCacheKeyOverride 配套，用于磁盘缓存复用
 * @param preferredReferer 可选：全屏等场景传入文章页 Origin（如 https://www.tmtpost.com/），用于 CDN 图请求带正确 Referer 避免占位
 * @param onImageCached 远程图加载成功后持久化回调；须由调用方经 [com.xmankevin.lightspot.data.image.ImageCacheRepository] 写入，Composable 内禁止直写 DataStore
 * @param resolveMemoryCacheDataUri 启用 [enableDataUriCache] 时解析内存 data URI；默认 null 不读缓存
 * @param maxDecodeWidthPx 可选：解码侧长宽上限（单位像素），由调用方传入视口宽度。传入后给 Coil 附加 size hint，
 *                        避免解码到原图尺寸（典型源站图常为 1280+），能把 body 大图解码耗时降 30-50%。不会放大小于目标的图。
 * @param allowLowMemoryDecode 可选：允许对"保守可判定为不透明"的图（目前仅 `.jpg`/`.jpeg`）使用 `RGB_565` 解码，解码耗时和内存减半。
 *                              内部对 `.png`/`.webp`/`.gif`/data URI/未知扩展名自动保留 ARGB_8888，避免失真。仅在正文大图等无透明通道需求的场景传 true。
 * @param crossfadeDurationMs 静态图成功加载后的 alpha 过渡毫秒数；0 表示无过渡（默认）。GIF 请用 [UnifiedAnimatedImage]。
 */
@Composable
fun UnifiedImage(
    model: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    placeholderResId: Int? = null,
    loadingBackgroundColor: Color? = null,
    loadingContent: @Composable (() -> Unit)? = null,
    onImageSizeResolved: ((width: Int, height: Int) -> Unit)? = null,
    initialCachedDataUri: String? = null,
    memoryCacheKeyOverride: String? = null,
    diskCacheKeyOverride: String? = null,
    preferredReferer: String? = null,
    enableDataUriCache: Boolean = false,
    maxDecodeWidthPx: Int? = null,
    allowLowMemoryDecode: Boolean = false,
    crossfadeDurationMs: Int = 0,
    onImageCached: ((url: String, base64: String) -> Unit)? = null,
    resolveMemoryCacheDataUri: ((url: String) -> String?)? = null,
    onImageLoadFailed: (() -> Unit)? = null,
    /** 仅正文 PNG 量透明底。首页封面不要开，避免冷启动首帧在主线程扫整张图。 */
    detectTransparentPadding: Boolean = false,
) {
    if (LocalInspectionMode.current) {
        Box(modifier = modifier)
        return
    }
    val loadErrorColor = loadingBackgroundColor ?: MaterialTheme.colorScheme.surfaceVariant
    if (model != null && model.isNotBlank()) {
        val validCache = initialCachedDataUri?.takeIf { it.startsWith("data:") && it.contains(";base64,") }
        var resolvedModel by remember(model, validCache, enableDataUriCache) {
            mutableStateOf(
                resolveInitialImageModel(
                    model = model,
                    validCachedDataUri = validCache,
                    enableDataUriCache = enableDataUriCache
                )
            )
        }
        var retried by remember(model) { mutableStateOf(false) }
        LaunchedEffect(model, enableDataUriCache, resolveMemoryCacheDataUri) {
            if (!enableDataUriCache) return@LaunchedEffect
            val dataUri = resolveMemoryCacheDataUri?.invoke(model)
            if (dataUri != null) {
                resolvedModel = dataUri
            }
        }
        val context = LocalContext.current
        val isFastScrolling = LocalFastScrolling.current
        // 显式 cacheKeyOverride（如视频封面）用固定 cacheKey + 固定 size，不参与 isFastScrolling 切换，
        // 避免滚动时 cacheKey/size 变化触发重新加载→SubcomposeAsyncImage slot 切换闪烁
        val useFixedKey = memoryCacheKeyOverride != null || diskCacheKeyOverride != null
        val effectiveFastScroll = if (useFixedKey) false else isFastScrolling
        val cacheKeys = resolveUnifiedImageCacheKeys(
            model = model,
            memoryCacheKeyOverride = memoryCacheKeyOverride,
            diskCacheKeyOverride = diskCacheKeyOverride,
            isFastScrolling = effectiveFastScroll,
            retriedWithoutReferer = retried
        )
        // 用 rememberAsyncImagePainter 持续渲染（无 SubcomposeAsyncImage 的 loading/success/error slot 切换），
        // 避免缓存命中时 slot 切换导致的"重新隐藏显示"闪烁；loading/error 用 overlay 叠加
        val request = remember(resolvedModel, cacheKeys, retried, effectiveFastScroll, maxDecodeWidthPx, allowLowMemoryDecode, detectTransparentPadding) {
            ImageRequest.Builder(context)
                .data(resolvedModel)
                .memoryCacheKey(cacheKeys.memoryKey)
                .diskCacheKey(cacheKeys.diskKey)
                .memoryCachePolicy(coil3.request.CachePolicy.ENABLED)
                .diskCachePolicy(coil3.request.CachePolicy.ENABLED)
                .networkCachePolicy(
                    if (resolvedModel.startsWith("data:", ignoreCase = true)) {
                        coil3.request.CachePolicy.DISABLED
                    } else {
                        coil3.request.CachePolicy.ENABLED
                    },
                )
                .crossfade(false)
                .apply {
                    if (effectiveFastScroll) {
                        size(Size(120, 120))
                    } else if (maxDecodeWidthPx != null && maxDecodeWidthPx > 0) {
                        size(Size(Dimension.Pixels(maxDecodeWidthPx), Dimension.Undefined))
                    }
                    if (allowLowMemoryDecode && isLikelyOpaqueImageFormat(resolvedModel)) {
                        bitmapConfig(android.graphics.Bitmap.Config.RGB_565)
                    }
                    if (!retried && preferredReferer != null && resolvedModel.startsWith("http")) {
                        httpHeaders(
                            NetworkHeaders.Builder()
                                .set("Referer", preferredReferer)
                                .set("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
                                .build()
                        )
                    }
                }
                .listener(
                    onSuccess = { _, result ->
                        val img = result.image
                        val width = img.width
                        val height = img.height
                        if (width > 0 && height > 0) {
                            val reported = if (detectTransparentPadding) {
                                reportDecodedImageSize(model, img, width, height)
                            } else {
                                width to height
                            }
                            onImageSizeResolved?.invoke(reported.first, reported.second)
                        }
                        if (shouldPersistRemoteImageOnLoad(
                                model = model,
                                enableDataUriCache = enableDataUriCache,
                                hasOnImageCachedCallback = onImageCached != null,
                            )) {
                            scheduleImageCachePersistFromCoil(context, model, cacheKeys.diskKey)
                        }
                    },
                    onError = { _, result ->
                        android.util.Log.w(
                            "UniImgFix",
                            "coil error model=${model.takeLast(80)} ${result.throwable.message}",
                        )
                        if (resolvedModel.startsWith("data:")) {
                            resolvedModel = model
                        } else if (!retried && preferredReferer != null && resolvedModel.startsWith("http")) {
                            retried = true
                        } else {
                            onImageLoadFailed?.invoke()
                        }
                    }
                )
                .build()
        }
        val painter = rememberAsyncImagePainter(model = request)
        // painter 重建（LazyColumn item dispose/recompose）时新 painter.state=Empty→Loading→Success，
        // 期间 Image 渲染空帧=视觉"隐藏再显示"。缓存上一成功 painter，未 Success 前用缓存帧渲染，
        // 无空帧、无隐藏显示；首次无缓存时用当前 painter（Empty 透明）+ crossfade 淡入。
        val lastSuccessPainter = remember { mutableStateOf<AsyncImagePainter?>(null) }
        val painterHoldKey =
            if (model.startsWith("http://", ignoreCase = true) ||
                model.startsWith("https://", ignoreCase = true)
            ) {
                model
            } else {
                cacheKeys.memoryKey
            }
        val staticCachedPainter = crossDisposeSuccessPainterCache[painterHoldKey]
        Log.d(
            "UniImgFix",
            "enter model=${model.takeLast(40)} memKey=${cacheKeys.memoryKey.takeLast(30)} " +
                "effectiveFastScroll=$effectiveFastScroll useFixedKey=$useFixedKey " +
                "isFastScrolling=${LocalFastScrolling.current} crossfade=$crossfadeDurationMs " +
                "painterHash=${System.identityHashCode(painter)} lastSuccess=${lastSuccessPainter.value != null} " +
                "staticCached=${staticCachedPainter != null} staticHash=${staticCachedPainter?.let { System.identityHashCode(it) }}",
        )
        LaunchedEffect(painter) {
            painter.state.collect { state ->
                if (state is AsyncImagePainter.State.Success) {
                    lastSuccessPainter.value = painter
                    crossDisposeSuccessPainterCache[painterHoldKey] = painter
                }
                Log.d(
                    "UniImgFix",
                    "painter.state=${state::class.simpleName} model=${model.takeLast(40)} painterHash=${System.identityHashCode(painter)}",
                )
            }
        }
        // 不 collectAsState：painter.state 变化由 LaunchedEffect 处理 + Image 内部 painter 自动重绘，
        // 避免 collectAsState 触发 Composable 重组导致滑动抖动。
        // 优先用静态缓存 painter（跨 item dispose 保留），无缓存时用当前 painter。
        val renderPainter = staticCachedPainter ?: lastSuccessPainter.value ?: painter
        Box(modifier = modifier.screenNode(ScreenNodeSpec(
            id = "image.${model.hashCode()}",
            kind = "image",
            meaning = contentDescription ?: "图片",
            text = contentDescription.orEmpty(),
        ))) {
            Image(
                painter = renderPainter,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale,
            )
        }
    } else {
        Box(modifier = modifier.background(loadErrorColor))
    }
}

internal fun reportDecodedImageSize(
    model: String?,
    img: coil3.Image,
    width: Int,
    height: Int,
): Pair<Int, Int> {
    if (model.isNullOrBlank() || !com.xmankevin.lightspot.data.article.ArticleImageBlockLayout.looksLikePngUrl(model)) {
        return width to height
    }
    val bmp = runCatching { img.toBitmap() }.getOrNull() ?: return width to height
    val crop = com.xmankevin.lightspot.data.article.opaqueCropOf(bmp)
    if (crop != null && crop.hasTransparency) {
        com.xmankevin.lightspot.data.article.ArticleOpaqueCropCache.set(model, crop)
    }
    return width to height
}
