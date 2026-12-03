package com.xmankevin.lightspot.ui.unified.hdr

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.viewinterop.AndroidView
import com.xmankevin.lightspot.ui.adaptive.AdaptivePaneDragSession
import com.xmankevin.lightspot.ui.adaptive.LocalAdaptivePaneDrag
import com.xmankevin.lightspot.ui.adaptive.LocalPaneActive

internal fun hdrSurfaceScaleMode(contentScale: ContentScale): HdrSurfaceScaleMode = when (contentScale) {
    ContentScale.Crop -> HdrSurfaceScaleMode.Crop
    ContentScale.FillBounds -> HdrSurfaceScaleMode.Fill
    else -> HdrSurfaceScaleMode.Fit
}

internal fun Modifier.hdrSurfaceContentScaleLayout(
    srcWidth: Int,
    srcHeight: Int,
    mode: HdrSurfaceScaleMode,
): Modifier = layout { measurable, constraints ->
    val dstW = if (constraints.hasBoundedWidth) constraints.maxWidth.coerceAtLeast(1) else srcWidth.coerceAtLeast(1)
    val dstH = if (constraints.hasBoundedHeight) constraints.maxHeight.coerceAtLeast(1) else srcHeight.coerceAtLeast(1)
    val (scaledW, scaledH) = computeHdrSurfaceScaledSize(srcWidth, srcHeight, dstW, dstH, mode)
    val placeable = measurable.measure(Constraints.fixed(scaledW, scaledH))
    layout(dstW, dstH) {
        placeable.placeRelative(
            (dstW - scaledW) / 2,
            (dstH - scaledH) / 2,
        )
    }
}

internal class HdrSurfaceSizeFreezeHolder {
    var frozenW: Int = 0
    var frozenH: Int = 0
}

internal fun shouldFreezeHdrSurfaceLayout(paneDragInProgress: Boolean): Boolean = paneDragInProgress

/**
 * 是否挂 [UltraHdrGLSurfaceView]。
 *
 * **可见页**（[paneActive]=true）API 34+ 必须挂 Surface，禁止软切 Image（画质冻结）。
 * **隐藏窗格**（横屏未选中 TAB 保活 overlay）须卸 Surface，否则会打孔穿到其它 TAB 子页。
 */
internal fun shouldAttachHdrImageSurfaceView(
    paneActive: Boolean,
    sdkInt: Int,
    /** 长出/收回没贴满时用软件图，表面不跟缩放，会画出过渡框。贴满后再挂表面。 */
    pageSettled: Boolean = true,
): Boolean = paneActive && pageSettled && sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

internal fun resolveHdrSurfaceFrozenSize(
    liveW: Int,
    liveH: Int,
    frozenW: Int,
    frozenH: Int,
): Pair<Int, Int> {
    if (frozenW > 0 && frozenH > 0) return frozenW to frozenH
    return liveW.coerceAtLeast(1) to liveH.coerceAtLeast(1)
}

internal fun Modifier.hdrImageSurfaceLayoutFreeze(
    holder: HdrSurfaceSizeFreezeHolder,
    /** 分割线拖动会话实例（组合期从 [LocalAdaptivePaneDrag] 取），layout 期读 [AdaptivePaneDragSession.inProgress]。 */
    paneDrag: AdaptivePaneDragSession,
): Modifier = layout { measurable, constraints ->
    val liveW = constraints.maxWidth.coerceAtLeast(1)
    val liveH = constraints.maxHeight.coerceAtLeast(1)
    // 仅分割线拖动冻结+缩放（防 SC 每帧重建）。列表滑动/回顶禁止 scale，否则实况 HDR 会跟着形变位移。
    if (!shouldFreezeHdrSurfaceLayout(paneDrag.inProgress())) {
        holder.frozenW = 0
        holder.frozenH = 0
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) {
            placeable.placeRelative(0, 0)
        }
    } else {
        val (fw, fh) = resolveHdrSurfaceFrozenSize(liveW, liveH, holder.frozenW, holder.frozenH)
        holder.frozenW = fw
        holder.frozenH = fh
        val placeable = measurable.measure(Constraints.fixed(fw, fh))
        layout(liveW, liveH) {
            val sx = liveW / fw.toFloat()
            val sy = liveH / fh.toFloat()
            if (sx == 1f && sy == 1f) {
                placeable.placeRelative(0, 0)
            } else {
                placeable.placeWithLayer(0, 0) {
                    scaleX = sx
                    scaleY = sy
                    transformOrigin = TransformOrigin(0f, 0f)
                }
            }
        }
    }
}

/**
 * HDR 图片 SurfaceView（D7 + D8）。
 *
 * per-layer HDR 渲染不变。方案 B/C 采样经 [ReportHdrGlassSampleSlot] 上报到页级挖洞树
 * **外**的 [HdrGlassSampleSiblingHost]（同 bitmap、无 PixelCopy），避免 SurfaceView 挖洞采空。
 *
 * **冻结**：禁止再改 [UltraHdrGLSurfaceView] 呈现策略（软切 Image / visibility 挂起 / release 等）动 HDR 画质。
 * 全屏进出场禁止挂起正文 Surface；overlay scrim 盖住即可。仅分割线拖动时像素尺寸冻结。
 *
 * **隐藏窗格例外**：[!LocalPaneActive] 时改挂 Compose [Image] 卸掉 SurfaceView（打孔穿透），
 * 不违反可见页画质冻结。
 */
@Composable
fun HdrImageSurfaceView(
    bitmap: Bitmap,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    @Suppress("UNUSED_PARAMETER") surfaceKey: Any? = null,
) {
    val paneActive = LocalPaneActive.current
    val pageSettled = com.xmankevin.lightspot.ui.unified.LocalFluxGrowSettled.current()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
        shouldAttachHdrImageSurfaceView(paneActive, Build.VERSION.SDK_INT, pageSettled)
    ) {
        HdrImageSurfaceViewApi34(
            bitmap = bitmap,
            modifier = modifier,
            contentScale = contentScale,
        )
    } else {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            contentScale = contentScale,
            modifier = modifier,
        )
    }
}

@androidx.annotation.RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
@Composable
private fun HdrImageSurfaceViewApi34(
    bitmap: Bitmap,
    modifier: Modifier,
    contentScale: ContentScale,
) {
    val sampleKey = remember(bitmap) { Any() }
    val freezeHolder = remember { HdrSurfaceSizeFreezeHolder() }
    val listScrolling = com.xmankevin.lightspot.ui.unified.LocalListScrollInProgress.current
    val paneDrag = LocalAdaptivePaneDrag.current
    var surfaceShown by remember(bitmap) { mutableStateOf(false) }
    var surfaceFirstFrameSignal by remember(bitmap) { mutableStateOf(false) }
    LaunchedEffect(surfaceFirstFrameSignal) {
        if (!surfaceFirstFrameSignal) return@LaunchedEffect
        withFrameNanos { }
        surfaceShown = true
    }
    ReportHdrGlassSampleSlot(
        key = sampleKey,
        bitmap = bitmap,
        contentScale = contentScale,
        modifier = modifier.clipToBounds(),
    ) {
        AndroidView(
            factory = { ctx ->
                UltraHdrGLSurfaceView(ctx).apply {
                    isClickable = false
                    isFocusable = false
                    onFirstFrameShown = { surfaceFirstFrameSignal = true }
                    setPaneDragInProgressSource(paneDrag::inProgress)
                    setHdrBitmap(bitmap)
                    setHostListScrollInProgress(listScrolling)
                }
            },
            update = { view ->
                view.onFirstFrameShown = { surfaceFirstFrameSignal = true }
                view.setPaneDragInProgressSource(paneDrag::inProgress)
                view.setHdrBitmap(bitmap)
                view.setHostListScrollInProgress(listScrolling)
            },
            onRelease = { view ->
                view.release()
            },
            modifier = Modifier
                .hdrSurfaceContentScaleLayout(
                    srcWidth = bitmap.width,
                    srcHeight = bitmap.height,
                    mode = hdrSurfaceScaleMode(contentScale),
                )
                .hdrImageSurfaceLayoutFreeze(freezeHolder, paneDrag),
        )
        // 挖洞表面会清掉画在它下面的像素：新表面交首帧前由同一张图盖在上面占位，首帧后撤掉。
        if (!surfaceShown) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
