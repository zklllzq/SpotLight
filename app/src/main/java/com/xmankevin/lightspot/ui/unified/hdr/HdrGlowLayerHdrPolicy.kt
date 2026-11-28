package com.xmankevin.lightspot.ui.unified.hdr

/**
 * 按压光晕 overlay 的 **per-layer** HDR 策略。
 *
 * 全窗只有一块 [HdrGlowGLSurfaceView]。headroom 只能打在这一层的 [android.view.SurfaceControl] 上
 *（[com.xmankevin.lightspot.data.display.HdrLayerController]），禁止 [android.view.View.setDesiredHdrHeadroom]
 * ——那条 API 作用在 Window，按压 4↔1 会把整页 SDR 一起 tonemap（闪烁）。
 *
 * RGBA_8888 回落时不得申请 HDR headroom：8bit buffer 加 extended range 仍会逼合成器进 HDR 模式。
 */
internal object HdrGlowLayerHdrPolicy {
    const val ActiveHeadroom = 4.0f
    const val IdleHeadroom = 1.0f

    fun shouldApplyPerLayerHdr(hasHdrBufferFormat: Boolean): Boolean = hasHdrBufferFormat

    fun layerHeadroom(visibleGlow: Boolean, hasHdrBufferFormat: Boolean): Float =
        if (hasHdrBufferFormat && visibleGlow) ActiveHeadroom else IdleHeadroom
}
