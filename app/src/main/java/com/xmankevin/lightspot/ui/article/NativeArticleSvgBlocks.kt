package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.ui.article.toRectPx
import com.xmankevin.lightspot.ui.article.toIntRect

import com.xmankevin.lightspot.data.article.ArticleFullscreenGalleryAnchorKeys
import com.xmankevin.lightspot.data.article.ArticleFullscreenGalleryAnchorRegistry

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.xmankevin.lightspot.data.model.ArticleBlock
import androidx.compose.ui.platform.LocalContext
import com.xmankevin.lightspot.ui.business.ImageLoadingPlaceholder
import com.xmankevin.lightspot.data.article.svg.ArticleSvgRenderer
import com.xmankevin.lightspot.data.article.svg.SvgDrawableContentPolicy
import com.xmankevin.lightspot.ui.business.media.LocalArticleMedia
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.roundToInt
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue



@Composable
internal fun InlineSvgWebViewView(
    markup: String,
    fallbackAspect: Float,
    modifier: Modifier = Modifier,
    baseUrl: String? = null,
    blockIndex: Int? = null,
    onSvgClick: ((Int, IntRect) -> Unit)? = null,
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()
    val html = remember(markup, isDark) { ArticleSvgRenderer.buildInlineSvgHtml(markup, isDark) }
    val markupKey = remember(markup) { markup.hashCode() }
    val webView = remember(markupKey) { WebView(context) }
    DisposableEffect(markupKey) {
        onDispose { webView.destroy() }
    }
    val safeAspect = fallbackAspect.takeIf { it.isFinite() && it > 0f }?.coerceIn(0.2f, 5f) ?: (16f / 9f)
    val shape = ArticleImageShape
    val svgBoundsHolder = remember(markupKey, blockIndex) { ArticleImageWindowBoundsHolder() }
    val anchorKey = remember(baseUrl, blockIndex) {
        val link = baseUrl?.trim().orEmpty()
        val index = blockIndex
        if (link.isNotEmpty() && index != null) {
            ArticleFullscreenGalleryAnchorKeys.inlineSvg(link, index)
        } else {
            null
        }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(safeAspect)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .onGloballyPositioned { coordinates ->
                val bounds = coordinates.boundsInWindow().roundToIntRect()
                svgBoundsHolder.bounds = bounds
                anchorKey?.let { key ->
                    ArticleFullscreenGalleryAnchorRegistry.update(key, bounds.toRectPx(), safeAspect)
                }
            }
            .then(
                if (onSvgClick != null && blockIndex != null) {
                    Modifier.clickable { onSvgClick(blockIndex, svgBoundsHolder.bounds) }
                } else {
                    Modifier
                },
            ),
    ) {
        AndroidView(
            factory = {
                webView.apply {
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    settings.javaScriptEnabled = false
                    settings.domStorageEnabled = false
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    webViewClient = WebViewClient()
                    loadDataWithBaseURL(
                        baseUrl?.takeIf { it.startsWith("http") } ?: "about:blank",
                        html,
                        "text/html",
                        "UTF-8",
                        null,
                    )
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
internal fun SvgBlockView(
    block: ArticleBlock.SvgBlock,
    modifier: Modifier = Modifier,
    articleLink: String? = null,
    blockIndex: Int? = null,
    onSvgClick: ((Int, IntRect) -> Unit)? = null,
    deferDecodeFrames: Int = 0,
    mediaDecodeAllowed: Boolean = true,
    onImageDecoded: (() -> Unit)? = null,
) {
    var frameDeferDone by remember(block.svgSidecarKey, block.svgContent, deferDecodeFrames) {
        mutableStateOf(deferDecodeFrames <= 0)
    }
    LaunchedEffect(block.svgSidecarKey, block.svgContent, deferDecodeFrames) {
        if (deferDecodeFrames <= 0) {
            frameDeferDone = true
            return@LaunchedEffect
        }
        frameDeferDone = false
        repeat(deferDecodeFrames) { withFrameNanos { } }
        frameDeferDone = true
    }
    val decodeEnabled = frameDeferDone && mediaDecodeAllowed

    val decodeWidth = rememberArticleImageDecodeWidth()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(decodeWidth.modifier),
    ) {
        val paneWidthPx = decodeWidth.widthPx
        val targetWidthPx = ArticleSvgRenderer.articleSvgTargetWidthPx(paneWidthPx)
        val loadKey = remember(block.svgSidecarKey, block.svgContent, articleLink, blockIndex, targetWidthPx) {
            listOf(
                articleLink,
                blockIndex,
                block.svgSidecarKey,
                block.svgContent.hashCode(),
                targetWidthPx,
            ).joinToString("#")
        }
        val initialBitmap = remember(loadKey) {
            val link = articleLink ?: return@remember null
            val index = blockIndex ?: return@remember null
            ArticleSvgRenderer.peekMemoryCached(link, index, targetWidthPx)
        }
        var bitmap by remember(loadKey) { mutableStateOf(initialBitmap) }
        var failed by remember(loadKey) { mutableStateOf(false) }
        var useWebViewFallback by remember(loadKey) { mutableStateOf(false) }
        /** 旧缓存里留下的空 SVG（新解析已丢弃）：不占位、不退 WebView。 */
        var nothingToDraw by remember(loadKey) { mutableStateOf(false) }
        var resolvedMarkup by remember(loadKey) { mutableStateOf<String?>(null) }
        var decodeReported by remember(loadKey) { mutableStateOf(false) }
        var lastTargetWidthPx by remember(articleLink, blockIndex) { mutableIntStateOf(-1) }

        LaunchedEffect(articleLink, blockIndex, targetWidthPx) {
            if (lastTargetWidthPx >= 0 && lastTargetWidthPx != targetWidthPx) {
                val link = articleLink
                val index = blockIndex
                if (link != null && index != null) {
                    ArticleSvgRenderer.invalidateMemoryCacheForBlock(link, index)
                }
            }
            lastTargetWidthPx = targetWidthPx
        }
        val media = LocalArticleMedia.current
        LaunchedEffect(loadKey, decodeEnabled) {
            val link = articleLink ?: return@LaunchedEffect
            val index = blockIndex ?: return@LaunchedEffect
            if (!decodeEnabled) return@LaunchedEffect
            bitmap?.takeIf { !it.isRecycled }?.let { return@LaunchedEffect }
            if (nothingToDraw || (useWebViewFallback && !resolvedMarkup.isNullOrBlank())) return@LaunchedEffect
            failed = false
            useWebViewFallback = false
            val sidecar = media.svgMarkupSidecarStore()
            val raster = media.svgRasterCache()
            val markup = com.xmankevin.lightspot.util.article.ArticleBlockSidecarPersistence.resolveSvgMarkup(block, sidecar)
            if (markup.isNullOrBlank()) {
                failed = true
                return@LaunchedEffect
            }
            resolvedMarkup = markup
            var drawable = true
            val bmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                drawable = SvgDrawableContentPolicy.hasDrawableContent(markup)
                if (!drawable) return@withContext null
                com.xmankevin.lightspot.data.article.svg.ArticleSvgRenderer.loadRasterBitmap(
                    link = link,
                    blockIndex = index,
                    block = block,
                    markup = markup,
                    targetWidthPx = targetWidthPx,
                    rasterCache = raster,
                    preferredReferer = articleLink,
                )
            }
            when {
                !drawable -> nothingToDraw = true
                bmp == null -> useWebViewFallback = true
                else -> bitmap = bmp
            }
            if (!decodeReported) {
                decodeReported = true
                onImageDecoded?.invoke()
            }
        }

        val fallbackAspect = when {
            block.width != null && block.height != null && block.width > 0 && block.height > 0 ->
                block.width.toFloat() / block.height.toFloat()
            else -> 16f / 9f
        }
        if (nothingToDraw) return@Box
        if (useWebViewFallback && !resolvedMarkup.isNullOrBlank()) {
            InlineSvgWebViewView(
                markup = resolvedMarkup!!,
                fallbackAspect = fallbackAspect,
                modifier = Modifier.padding(vertical = 8.dp),
                baseUrl = articleLink,
                blockIndex = blockIndex,
                onSvgClick = onSvgClick,
            )
            return@Box
        }
        val svgBitmapBoundsHolder = remember(blockIndex) { ArticleImageWindowBoundsHolder() }
        val svgBitmapAspect = bitmap?.takeIf { !it.isRecycled }?.let { bmp ->
            (bmp.width.toFloat() / bmp.height.toFloat()).takeIf { it.isFinite() && it > 0f }
        } ?: fallbackAspect
        val svgAnchorKey = remember(articleLink, blockIndex) {
            val link = articleLink?.trim().orEmpty()
            val index = blockIndex
            if (link.isNotEmpty() && index != null) {
                ArticleFullscreenGalleryAnchorKeys.inlineSvg(link, index)
            } else {
                null
            }
        }
        Box(
            modifier = Modifier
                .padding(vertical = 8.dp)
                .fillMaxWidth()
                .clip(ArticleImageShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .onGloballyPositioned { coordinates ->
                    val bounds = coordinates.boundsInWindow().roundToIntRect()
                    svgBitmapBoundsHolder.bounds = bounds
                    svgAnchorKey?.let { key ->
                        ArticleFullscreenGalleryAnchorRegistry.update(key, bounds.toRectPx(),
                            svgBitmapAspect,
                        )
                    }
                }
                .then(
                    if (onSvgClick != null && blockIndex != null && bitmap != null) {
                        Modifier.clickable { onSvgClick(blockIndex, svgBitmapBoundsHolder.bounds) }
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            when {
                !decodeEnabled -> {
                    ImageLoadingPlaceholder(useShimmer = true)
                }
                bitmap != null && !bitmap!!.isRecycled -> {
                    val bmp = bitmap!!
                    androidx.compose.foundation.Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "SVG 图形",
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(
                                (bmp.width.toFloat() / bmp.height.toFloat()).takeIf { it.isFinite() && it > 0f }
                                    ?: fallbackAspect,
                            ),
                        contentScale = ContentScale.Fit,
                    )
                }
                failed -> {
                    Text(
                        text = "SVG 无法显示",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
                else -> {
                    ImageLoadingPlaceholder(useShimmer = true)
                }
            }
        }
    }
}
