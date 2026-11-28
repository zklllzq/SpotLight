package com.xmankevin.lightspot.ui.business
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import coil3.compose.rememberAsyncImagePainter
import coil3.compose.AsyncImagePainter
import coil3.compose.SubcomposeAsyncImage
import coil3.DrawableImage
import coil3.asDrawable
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Dimension
import coil3.size.Size
import com.xmankevin.lightspot.data.image.scheduleImageCachePersistFromCoil
import com.xmankevin.lightspot.util.article.setCoilAnimatablePlaying
/**
 * 跨 LazyColumn item dispose 的 GIF painter 缓存（同 [UnifiedImage] 的 crossDisposeSuccessPainterCache）。
 * item dispose 释放 remember，重新进入视口 painter 重建 Empty→Success 期间用静态缓存 painter 渲染，无空帧。
 */
private val crossDisposeAnimatedPainterCache = object : LinkedHashMap<String, AsyncImagePainter>(16, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, AsyncImagePainter>?): Boolean = size > 30
}

/**
 * 正文/全屏 GIF 等可动画图片：Coil 加载后在 [animationPlaying] 为 true 时循环播放。
 */
@Composable
fun UnifiedAnimatedImage(
    model: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    animationPlaying: Boolean = true,
    preferredReferer: String? = null,
    memoryCacheKeyOverride: String? = null,
    diskCacheKeyOverride: String? = null,
    maxDecodeWidthPx: Int? = null,
    loadingContent: @Composable (() -> Unit)? = null,
    onImageSizeResolved: ((width: Int, height: Int) -> Unit)? = null,
    /** 已落库的原图 data URI；有则离线直出，禁止再走网络。 */
    initialCachedDataUri: String? = null,
    /** 非 null 时加载成功后原字节落 Repository（Coil 磁盘流式拷贝）。 */
    onImageCached: ((url: String, base64: String) -> Unit)? = null,
    /** 去掉 Referer 重试后仍失败才回调一次。 */
    onImageLoadFailed: (() -> Unit)? = null,
) {
    val latestOnImageLoadFailed by rememberUpdatedState(onImageLoadFailed)
    if (LocalInspectionMode.current) {
        Box(modifier = modifier)
        return
    }
    if (model.isNullOrBlank()) {
        Box(modifier = modifier)
        return
    }
    val context = LocalContext.current
    val validCache = initialCachedDataUri?.takeIf { it.startsWith("data:") && it.contains(";base64,") }
    val resolvedModel = validCache ?: model
    // GIF 用固定 cacheKey（不参与 isFastScrolling 后缀切换），避免滚动时 cacheKey 变化触发重新加载→drawable 变化→闪烁
    val cacheKeys = resolveUnifiedImageCacheKeys(
        model = model,
        memoryCacheKeyOverride = memoryCacheKeyOverride,
        diskCacheKeyOverride = diskCacheKeyOverride,
        isFastScrolling = false,
        retriedWithoutReferer = false,
    )
    var retried by remember(model) { mutableStateOf(false) }
    // 用 rememberAsyncImagePainter 持续渲染 + Coil 内置 crossfade(true) 淡入，
    // 避免 GIF 首次显示时 slot 切换 + AnimatedImageDrawable start 跳变导致的闪烁
    val request = remember(resolvedModel, cacheKeys, retried) {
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
            .crossfade(true)
            .apply {
                if (maxDecodeWidthPx != null && maxDecodeWidthPx > 0) {
                    size(Size(Dimension.Pixels(maxDecodeWidthPx), Dimension.Undefined))
                }
                if (!retried && !preferredReferer.isNullOrBlank() && resolvedModel.startsWith("http", ignoreCase = true)) {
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
            .listener(
                onSuccess = { _, result ->
                    val img = result.image
                    if (img.width > 0 && img.height > 0) {
                        onImageSizeResolved?.invoke(img.width, img.height)
                    }
                    if (model.startsWith("http://", ignoreCase = true) ||
                        model.startsWith("https://", ignoreCase = true)
                    ) {
                        scheduleImageCachePersistFromCoil(context, model, cacheKeys.diskKey)
                    }
                },
                onError = { _, _ ->
                    if (!retried && !preferredReferer.isNullOrBlank() && model.startsWith("http", ignoreCase = true)) {
                        retried = true
                    } else {
                        latestOnImageLoadFailed?.invoke()
                    }
                },
            )
            .build()
    }
    val painter = rememberAsyncImagePainter(model = request)
    // painter 重建时缓存上一成功 painter，未 Success 前用缓存帧渲染（无空帧、无"动前闪"）。
    // 跨 item dispose 的静态缓存：item dispose 释放 remember，重新进入时用静态缓存 painter
    val lastSuccessPainter = remember { mutableStateOf<AsyncImagePainter?>(null) }
    val staticCachedPainter = crossDisposeAnimatedPainterCache[cacheKeys.memoryKey]
    Log.d(
        "UniImgFix",
        "GIF enter model=${model.takeLast(40)} memKey=${cacheKeys.memoryKey.takeLast(30)} " +
            "animationPlaying=$animationPlaying painterHash=${System.identityHashCode(painter)} lastSuccess=${lastSuccessPainter.value != null} " +
            "staticCached=${staticCachedPainter != null} staticHash=${staticCachedPainter?.let { System.identityHashCode(it) }}",
    )
    LaunchedEffect(painter) {
        painter.state.collect { state ->
            if (state is AsyncImagePainter.State.Success) {
                lastSuccessPainter.value = painter
                crossDisposeAnimatedPainterCache[cacheKeys.memoryKey] = painter
            }
            Log.d(
                "UniImgFix",
                "GIF painter.state=${state::class.simpleName} model=${model.takeLast(40)} painterHash=${System.identityHashCode(painter)}",
            )
        }
    }
    // 不 collectAsState：避免 painter.state 变化触发 Composable 重组导致滑动抖动。
    // 优先用静态缓存 painter，无缓存时用当前 painter（Image 内部 painter 自动重绘）。
    val renderPainter = staticCachedPainter ?: lastSuccessPainter.value ?: painter
    Image(
        painter = renderPainter,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = contentScale,
    )
}
