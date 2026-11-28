package com.xmankevin.lightspot.ui.unified.hdr

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * HDR SurfaceView 不能走 Compose Image 的 ContentScale 绘制，GL 默认把 bitmap 拉满 View。
 * 把 View 自身按 Fit/Crop 缩到目标框，GL 再填满 View，形状才和 Image 一致。
 * Crop 可能大于父级，调用方须 clip。
 */
internal enum class HdrSurfaceScaleMode {
    Fit,
    Crop,
    Fill,
}

internal fun computeHdrSurfaceScaledSize(
    srcWidth: Int,
    srcHeight: Int,
    dstWidth: Int,
    dstHeight: Int,
    mode: HdrSurfaceScaleMode,
): Pair<Int, Int> {
    val srcW = srcWidth.coerceAtLeast(1)
    val srcH = srcHeight.coerceAtLeast(1)
    val dstW = dstWidth.coerceAtLeast(1)
    val dstH = dstHeight.coerceAtLeast(1)
    return when (mode) {
        HdrSurfaceScaleMode.Fill -> dstW to dstH
        HdrSurfaceScaleMode.Fit -> {
            val scale = min(dstW.toFloat() / srcW, dstH.toFloat() / srcH)
            (srcW * scale).roundToInt().coerceAtLeast(1) to
                (srcH * scale).roundToInt().coerceAtLeast(1)
        }
        HdrSurfaceScaleMode.Crop -> {
            val scale = max(dstW.toFloat() / srcW, dstH.toFloat() / srcH)
            (srcW * scale).roundToInt().coerceAtLeast(1) to
                (srcH * scale).roundToInt().coerceAtLeast(1)
        }
    }
}

internal data class HdrGlassSlotDrawRect(
    val dstOffsetX: Int,
    val dstOffsetY: Int,
    val dstWidth: Int,
    val dstHeight: Int,
)

/** 把源位图按 Fit/Crop 放进 slot，禁止拉满拉伸（角标会采到信箱黑边外的画面）。 */
internal fun computeHdrGlassSlotDrawRect(
    srcWidth: Int,
    srcHeight: Int,
    slotWidth: Int,
    slotHeight: Int,
    mode: HdrSurfaceScaleMode,
): HdrGlassSlotDrawRect {
    val slotW = slotWidth.coerceAtLeast(1)
    val slotH = slotHeight.coerceAtLeast(1)
    val (dw, dh) = computeHdrSurfaceScaledSize(srcWidth, srcHeight, slotW, slotH, mode)
    return HdrGlassSlotDrawRect(
        dstOffsetX = (slotW - dw) / 2,
        dstOffsetY = (slotH - dh) / 2,
        dstWidth = dw,
        dstHeight = dh,
    )
}
