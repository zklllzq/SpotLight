package com.xmankevin.lightspot.ui.unified.hdr

import android.util.Log

/**
 * 冷启动首次 HDR 光晕（横竖屏、单栏/父子级相同）：
 * GL 能透明清帧之后才挂光点；**第一帧可见光晕**画完再开 640ms 消散时钟。
 * 等待期间 progress 保持 -1，**不**按满光晕干等、**不**为等首帧抬 headroom 续绘。
 * 空闲预热的透明帧不得当作「消散可开」。
 */
internal object HdrGlowGlPrepare {
    const val TAG = "LightSpot/HdrGlowGL"
    const val DeferReleaseClockTimeoutMs: Long = 240L

    @Volatile
    var hdrWanted: Boolean = false
        private set

    @Volatile
    var pipelineReady: Boolean = false
        private set

    @Volatile
    var firstGlowPresented: Boolean = false
        private set

    fun arm(hdrOverlayEnabled: Boolean) {
        hdrWanted = hdrOverlayEnabled
        if (!hdrOverlayEnabled) {
            pipelineReady = true
            firstGlowPresented = true
        }
    }

    fun markPipelineReady() {
        if (!pipelineReady) {
            runCatching { Log.i(TAG, "pipeline_ready hdrWanted=$hdrWanted") }
        }
        pipelineReady = true
    }

    fun markFirstGlowPresented() {
        if (!firstGlowPresented) {
            runCatching { Log.i(TAG, "first_glow_presented hdrWanted=$hdrWanted") }
        }
        firstGlowPresented = true
        pipelineReady = true
    }

    fun shouldDeferPublish(): Boolean = hdrWanted && !pipelineReady

    fun shouldDeferReleaseClock(): Boolean = hdrWanted && !firstGlowPresented

    fun resetForTest() {
        hdrWanted = false
        pipelineReady = false
        firstGlowPresented = false
    }
}
