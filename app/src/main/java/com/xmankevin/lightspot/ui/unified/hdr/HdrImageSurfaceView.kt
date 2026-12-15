package com.xmankevin.lightspot.ui.unified.hdr

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.viewinterop.AndroidView
import com.xmankevin.lightspot.ui.adaptive.AdaptivePaneDragSession
import com.xmankevin.lightspot.ui.adaptive.LocalAdaptivePaneDrag
import com.xmankevin.lightspot.ui.adaptive.LocalPaneActive
import com.xmankevin.lightspot.ui.unified.UnifiedContentFadeDurationMs
import com.xmankevin.lightspot.ui.unified.glass.LocalOverlayBackdropHost
import com.xmankevin.lightspot.ui.unified.glass.OverlayBackdropHost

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
    /**
     * 面板或弹窗打开时页面在它们背后被缩放、模糊；独立表面不吃页面图层的模糊和缩放，
     * 浮层玻璃采到的也是挖洞。会话期间用软件图，随页面一起糊，收起后再挂表面。
     */
    behindOverlay: Boolean = false,
    /**
     * 横屏切 TAB 时整栏横移进出。独立表面与页面图层不同步，切回时边移边挂会露出挖洞黑底、
     * HDR 像从一侧被拉进图片框。横移期间用软件图，停稳后再挂表面并渐亮。
     */
    columnTraveling: Boolean = false,
): Boolean = paneActive && pageSettled && !behindOverlay && !columnTraveling &&
    sdkInt >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

/**
 * 卸表面前是否先停几帧等盖图上屏。表面销毁立即生效，盖图下一帧才上屏，不停就露一帧黑底。
 * 长出 / 收回（返回上级页）同样要停：停帧期间本 View 不画，渲染线程随画盖图的同一帧撤下表面，
 * 不会在盖图外露出未缩放的挖洞框；不停则组件当帧换成软件图，表面先销毁，返回时闪一帧黑底。
 */
internal fun shouldHoldHdrSurfaceForCover(
    paneActive: Boolean,
    pageSettled: Boolean,
    behindOverlay: Boolean,
    columnTraveling: Boolean,
): Boolean = !pageSettled || behindOverlay || !paneActive || columnTraveling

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
 *
 * **面板 / 弹窗背后例外**（2026-12-15 用户拍板）：[OverlayBackdropHost.overlaySessionActive] 期间改挂 [Image]，
 * 页面整体被糊、压暗，HDR 图随页面一起糊；浮层收起后重挂表面。
 *
 * **按压底栏 / 左栏滑块不盖图**（2026-12-15 用户：按着滑块 HDR 不能没）：外条按压整条缩放，
 * 条内采页玻璃经 OverlayAncestorScaleBackdropEngine 乘回缩放的逆，页面原位重放，表面不被拖走。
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
    val behindOverlay = LocalOverlayBackdropHost.current?.overlaySessionActive?.value == true
    val columnTraveling = com.xmankevin.lightspot.ui.unified.LocalFluxColumnTraveling.current
    val attach = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
        shouldAttachHdrImageSurfaceView(paneActive, Build.VERSION.SDK_INT, pageSettled, behindOverlay, columnTraveling)
    val holdReason = shouldHoldHdrSurfaceForCover(paneActive, pageSettled, behindOverlay, columnTraveling)
    var surfaceHeld by remember(bitmap) { mutableStateOf(attach) }
    LaunchedEffect(attach, holdReason) {
        if (attach) {
            surfaceHeld = true
            return@LaunchedEffect
        }
        if (surfaceHeld && holdReason) {
            repeat(HdrSurfaceDetachCoverFrames) { withFrameNanos { } }
        }
        surfaceHeld = false
    }
    val holdForCover = surfaceHeld && holdReason
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && (attach || holdForCover)) {
        HdrImageSurfaceViewApi34(
            bitmap = bitmap,
            modifier = modifier,
            contentScale = contentScale,
            forceCover = !attach,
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
    /** 即将卸表面，或岛形滑块透镜在动：盖图常驻，表面撤下不画。 */
    forceCover: Boolean,
) {
    val sampleKey = remember(bitmap) { Any() }
    val freezeHolder = remember { HdrSurfaceSizeFreezeHolder() }
    val listScrolling = com.xmankevin.lightspot.ui.unified.LocalListScrollInProgress.current
    val paneDrag = LocalAdaptivePaneDrag.current
    var surfaceShown by remember(bitmap) { mutableStateOf(false) }
    var surfaceFirstFrameSignal by remember(bitmap) { mutableStateOf(false) }
    val coverAlpha = remember(bitmap) { Animatable(1f) }
    // 停帧撤下的表面若又重挂：盖图重新等新表面首帧，再渐隐。
    LaunchedEffect(forceCover) {
        if (!forceCover) return@LaunchedEffect
        surfaceShown = false
        surfaceFirstFrameSignal = false
        coverAlpha.snapTo(1f)
    }
    LaunchedEffect(surfaceFirstFrameSignal) {
        if (!surfaceFirstFrameSignal) return@LaunchedEffect
        withFrameNanos { }
        // 普通图 → HDR 一律渐亮（首次加载、进屏、切回窗格、浮层收起），不一下跳亮。
        coverAlpha.animateTo(
            targetValue = 0f,
            animationSpec = tween(UnifiedContentFadeDurationMs, easing = FastOutSlowInEasing),
        )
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
                view.setHiddenForDetach(forceCover)
                view.setPaneDragInProgressSource(paneDrag::inProgress)
                view.setHdrBitmap(bitmap)
                view.setHostListScrollInProgress(listScrolling)
            },
            onRelease = { view ->
                view.release()
            },
            // 盖图期间不画本 View：渲染线程发现表面节点不在树里，随画盖图的同一帧撤下表面；
            // 页面采样层里也不再有这个节点，透镜重画页面时表面不会被摆走。
            modifier = Modifier
                .drawWithContent { if (!forceCover) drawContent() }
                .hdrSurfaceContentScaleLayout(
                    srcWidth = bitmap.width,
                    srcHeight = bitmap.height,
                    mode = hdrSurfaceScaleMode(contentScale),
                )
                .hdrImageSurfaceLayoutFreeze(freezeHolder, paneDrag),
        )
        // 挖洞表面会清掉画在它下面的像素：新表面交首帧前由同一张图盖在上面占位，首帧后渐隐撤掉。
        if (!surfaceShown || forceCover) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = contentScale,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = if (forceCover) 1f else coverAlpha.value },
            )
        }
    }
}

/** 进浮层卸表面前盖图需上屏的帧数（主线程排帧到合成器呈现有 1～2 帧流水）。 */
private const val HdrSurfaceDetachCoverFrames = 3
