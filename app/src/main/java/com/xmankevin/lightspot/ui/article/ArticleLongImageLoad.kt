package com.xmankevin.lightspot.ui.article

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.xmankevin.lightspot.data.image.LongImageRegionEngine
import com.xmankevin.lightspot.data.image.LongImageTilePolicy
import com.xmankevin.lightspot.data.media.LivePhotoOriginalBytes
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

private suspend fun <T> decodeLongImage(
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
    block: suspend () -> T,
): T = withContext(dispatcher) { block() }

@Composable
internal fun ArticleLongImageLoad(
    url: String,
    paneWidthPx: Int,
    isAnimated: Boolean,
    sidecarFetch: String?,
    preferredReferer: String?,
    sharp: Boolean,
    tilesReady: () -> Boolean,
    failed: () -> Boolean,
    onTiles: (List<Bitmap>) -> Unit,
    onFailed: () -> Unit,
    onMarkedLong: () -> Unit,
) {
    val context = LocalContext.current
    fun publish(tiles: List<Bitmap>?) {
        if (tiles.isNullOrEmpty()) {
            onFailed()
            return
        }
        LongImageTileCache.put(url, tiles)
        onTiles(tiles)
    }
    LaunchedEffect(url, paneWidthPx, isAnimated) {
        if (isAnimated) return@LaunchedEffect
        LongImageTileCache.peek(url)?.let { cached ->
            publish(cached)
            return@LaunchedEffect
        }
        if (LongImageTileCache.isKnownShort(url)) return@LaunchedEffect
        val source = decodeLongImage {
            LivePhotoOriginalBytes.peekLocalBounds(context, url)
        } ?: return@LaunchedEffect
        if (!LongImageTilePolicy.isSuperLong(source.width, source.height)) {
            LongImageTileCache.markShort(url)
            return@LaunchedEffect
        }
        LongImageTileCache.markLong(url)
        onMarkedLong()
        if (!LongImageTileCache.claim(url)) {
            while (isActive && !tilesReady() && !failed()) {
                LongImageTileCache.peek(url)?.let {
                    publish(it)
                    return@LaunchedEffect
                }
                delay(30)
            }
            return@LaunchedEffect
        }
        try {
            val decoded = decodeLongImage {
                LivePhotoOriginalBytes.peekLocal(context, url)?.let { LongImageRegionEngine.decode(it, paneWidthPx) }
            }
            publish(decoded?.tiles)
        } finally {
            LongImageTileCache.release(url)
        }
    }
    LaunchedEffect(url, paneWidthPx, isAnimated, sharp) {
        if (isAnimated || !sharp || tilesReady()) return@LaunchedEffect
        LongImageTileCache.peek(url)?.let {
            publish(it)
            return@LaunchedEffect
        }
        if (!LongImageTileCache.claim(url)) {
            while (isActive && !tilesReady() && !failed()) {
                LongImageTileCache.peek(url)?.let { cached ->
                    publish(cached)
                    return@LaunchedEffect
                }
                delay(30)
            }
            return@LaunchedEffect
        }
        try {
            val bytes = LivePhotoOriginalBytes.load(
                context,
                LivePhotoOriginalBytes.LoadRequest(
                    displayUrl = url,
                    fetchUrl = sidecarFetch,
                    preferredReferer = preferredReferer,
                ),
            )
            val decoded = bytes?.let { payload ->
                decodeLongImage { LongImageRegionEngine.decode(payload, paneWidthPx) }
            }
            publish(decoded?.tiles)
        } finally {
            LongImageTileCache.release(url)
        }
    }
}

@Composable
internal fun ArticleLongImageTiles(
    tiles: List<Bitmap>,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        tiles.forEach { tile ->
            Image(
                bitmap = tile.asImageBitmap(),
                contentDescription = contentDescription,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(tile.height.coerceAtLeast(1).toFloat()),
                contentScale = ContentScale.FillWidth,
            )
        }
    }
}
