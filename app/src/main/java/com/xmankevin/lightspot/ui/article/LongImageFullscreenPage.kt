package com.xmankevin.lightspot.ui.article

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.mutableLongStateOf

@Composable
internal fun LongImageFullscreenPage(
    tiles: List<Bitmap>,
    onZoomedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var translation by remember { mutableStateOf(Offset.Zero) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var content by remember { mutableStateOf(IntSize.Zero) }
    var lastTapUptime by remember { mutableLongStateOf(0L) }
    var lastTapPos by remember { mutableStateOf(Offset.Zero) }
    androidx.compose.runtime.LaunchedEffect(scale) {
        onZoomedChange(scale > FULLSCREEN_ZOOM_THRESHOLD)
    }
    fun applyZoom(nextScale: Float, focal: Offset) {
        val next = nextScale.coerceIn(1f, FULLSCREEN_DOUBLE_TAP_ZOOM * 2f)
        val moved = longImageZoomTranslation(scale, next, translation, focal)
        scale = next
        translation = clampLongImageTranslation(moved, viewport, content, next)
    }
    val doubleTapDistance = with(LocalDensity.current) { 100.dp.toPx() }
    Box(
        modifier
            .fillMaxSize()
            .onSizeChanged { viewport = it }
            .pointerInput(doubleTapDistance) {
                awaitEachGesture {
                    val first = awaitFirstDown(requireUnconsumed = false)
                    val now = SystemClock.uptimeMillis()
                    val doubleTap = isLongImageDoubleTap(
                        now = now,
                        lastTapUptime = lastTapUptime,
                        distance = (first.position - lastTapPos).getDistance(),
                        timeoutMillis = viewConfiguration.doubleTapTimeoutMillis,
                        maxDistance = doubleTapDistance,
                    )
                    if (doubleTap) {
                        val next = if (scale > FULLSCREEN_ZOOM_THRESHOLD) 1f else FULLSCREEN_DOUBLE_TAP_ZOOM
                        applyZoom(next, first.position)
                        first.consume()
                        var release = awaitPointerEvent()
                        while (release.changes.any { it.pressed }) {
                            release = awaitPointerEvent()
                        }
                        lastTapUptime = 0L
                        return@awaitEachGesture
                    }
                    var pastSlop = false
                    var event = awaitPointerEvent()
                    while (event.changes.any { it.pressed }) {
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.size >= 2) {
                            val focal = event.calculateCentroid(useCurrent = true)
                            val next = scale * event.calculateZoom()
                            val pan = event.calculatePan()
                            applyZoom(next, focal)
                            translation = clampLongImageTranslation(
                                translation + pan,
                                viewport,
                                content,
                                scale,
                            )
                            event.changes.forEach { it.consume() }
                            pastSlop = true
                        } else if (pressed.size == 1) {
                            val change = pressed.first()
                            if (change.positionChanged()) {
                                val delta = change.position - change.previousPosition
                                val travel = (change.position - first.position).getDistance()
                                if (!pastSlop && travel > viewConfiguration.touchSlop) {
                                    pastSlop = true
                                }
                                if (pastSlop && longImageConsumeDrag(scale, delta.x, delta.y)) {
                                    translation = clampLongImageTranslation(
                                        translation + delta,
                                        viewport,
                                        content,
                                        scale,
                                    )
                                    change.consume()
                                }
                            }
                        }
                        event = awaitPointerEvent()
                    }
                    if (!pastSlop) {
                        lastTapUptime = SystemClock.uptimeMillis()
                        lastTapPos = first.position
                    }
                }
            },
    ) {
        Column(
            Modifier
                .wrapContentHeight(align = Alignment.Top, unbounded = true)
                .fillMaxWidth()
                .onSizeChanged { content = it }
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = scale
                    scaleY = scale
                    translationX = translation.x
                    translationY = translation.y
                },
        ) {
            tiles.forEach { tile ->
                if (!tile.isRecycled && tile.width > 0 && tile.height > 0) {
                    Image(
                        bitmap = tile.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(tile.width.toFloat() / tile.height.toFloat()),
                    )
                }
            }
        }
    }
}

private fun clampLongImageTranslation(
    translation: Offset,
    viewport: IntSize,
    content: IntSize,
    scale: Float,
): Offset {
    val xRange = longImageTranslationRange(viewport.width.toFloat(), content.width.toFloat(), scale)
    val yRange = longImageTranslationRange(viewport.height.toFloat(), content.height.toFloat(), scale)
    return Offset(
        translation.x.coerceIn(xRange.start, xRange.endInclusive),
        translation.y.coerceIn(yRange.start, yRange.endInclusive),
    )
}
