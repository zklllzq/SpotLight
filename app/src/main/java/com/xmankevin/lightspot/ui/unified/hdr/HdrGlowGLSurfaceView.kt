package com.xmankevin.lightspot.ui.unified.hdr

import android.content.Context
import android.graphics.ColorSpace
import android.hardware.DataSpace
import android.os.Build
import android.view.SurfaceView
import androidx.annotation.RequiresApi
import androidx.graphics.lowlatency.BufferInfo
import androidx.graphics.opengl.FrameBuffer
import androidx.graphics.opengl.GLFrameBufferRenderer
import androidx.graphics.opengl.GLRenderer
import androidx.graphics.opengl.egl.EGLManager
import androidx.graphics.surface.SurfaceControlCompat
import androidx.hardware.SyncFenceCompat

/**
 * 按压 HDR 光晕 SurfaceView。
 *
 * **功耗 / 稳定折中**（log 已证：空闲 teardown 后再 setup 会以非法尺寸申请 HardwareBuffer，
 * 触发 GLThread IllegalArgumentException，并拖垮 vendor display allocator → 系统崩溃）：
 * - View 壳首次激活后常驻（避 ZOrderOnTop 二次 factory 失效）
 * - 空闲：层 headroom=1 + brightness(1,1) + 停 vsync + 透明清帧；**不 teardown GL**
 * - 激活：经 [layerHdr]（business 层适配的 data/display `HdrLayerController`）对 **这一层** SurfaceControl
 *   开 headroom=4 + vsync 续绘（禁止 View/Window 级 headroom，按压 4↔1 会整页闪）
 * - GL 仅在 [release]（Compose onRelease）时拆除；例外是 GL 线程被 SurfaceControl release 竞态弄死后，
 *   [recoverAfterGlThreadLost] 原地重建（否则此后按压永远没有光晕）
 */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
class HdrGlowGLSurfaceView(
    context: Context,
    private val layerHdr: HdrGlowLayerHdr,
) : SurfaceView(context), GLRenderer.EGLContextCallback, GLFrameBufferRenderer.Callback {

    /** 布局编辑器 / 工具链要求的标准 View 构造；生产路径走 [HdrGlowOverlayRoot] 注入 [layerHdr]。 */
    constructor(context: Context) : this(context, HdrGlowLayerHdrNoOp)

    private val surfaceStabilizer = HdrGlSurfaceStabilizer(this)

    init {
        setZOrderOnTop(true)
        holder.setFormat(android.graphics.PixelFormat.TRANSLUCENT)
        surfaceStabilizer.onSurfaceReadyChanged = { ready ->
            if (ready && glowActive) {
                applyLayerHdr(enabled = true)
                requestRenderSafe()
            }
        }
        surfaceStabilizer.attach()
    }

    private var glRenderer: GLRenderer? = null
    private var glFrameBufferRenderer: GLFrameBufferRenderer? = null
    private var glowRenderer: HdrGlowGLRenderer? = null
    private var pendingRender = false
    private var renderInFlight = false
    private var glowActive = false
    private var keepRendering = false
    private var layerHdrApplied = false
    private var hasHdrBufferFormat = false
    /** 每次 [setup] 自增；GL 线程丢失回调带上自己那一代，旧代回调不得拆新管线。 */
    @Volatile
    private var glGeneration = 0
    private val keepRenderRunnable = object : Runnable {
        override fun run() {
            if (!keepRendering || !glowActive) return
            requestRenderSafe()
            postOnAnimation(this)
        }
    }

    private var glowPoints: List<GlowPointParams> = emptyList()
    private var isWideGamut: Boolean = false
    /** true：Surface 沉到 Compose 之下，让下级页盖住未散完的光晕。 */
    private var drawnUnderCompose: Boolean = false
    var onPipelineReady: (() -> Unit)? = null
    var onFirstGlowPresented: (() -> Unit)? = null
    private var pipelineReadyPosted = false
    private var firstGlowPresentedPosted = false

    /**
     * 进下级页时置 true：`setZOrderOnTop(false)`，Compose L2/L3 可盖住仍在消散的光晕。
     * 空闲或新按压再置 false，恢复顶层 HDR。
     */
    fun setDrawnUnderCompose(under: Boolean) {
        if (under == drawnUnderCompose) return
        drawnUnderCompose = under
        setZOrderOnTop(!under)
    }

    /** 分割线拖动会话读函数（Compose 侧从 `LocalAdaptivePaneDrag` 注入）；拖动中推迟 setFixedSize。 */
    fun setPaneDragInProgressSource(source: () -> Boolean) {
        surfaceStabilizer.setPaneDragInProgressSource(source)
    }

    fun setKeepRendering(keep: Boolean) {
        if (keep == keepRendering) return
        keepRendering = keep
        if (keep) {
            postOnAnimation(keepRenderRunnable)
        } else {
            removeCallbacks(keepRenderRunnable)
        }
    }

    /**
     * true：确保 GL + vsync；HDR buffer 时经 [layerHdr]（HdrLayerController 适配）开**层** headroom。
     * false：透明清帧 + 层 headroom=1 + 停续绘；**保留 GL**（禁止空闲 teardown）。
     *
     * 由全局 [HdrGlowOverlayCoordinator] 驱动：有活跃按压点即 active。
     * size=0x0 时 defer setup（仅 setKeepRendering），等 onSizeChanged w>0 h>0 时 setup。
     */
    fun setActive(active: Boolean) {
        if (active == glowActive) {
            if (active) requestRenderSafe()
            return
        }
        glowActive = active
        com.xmankevin.lightspot.ui.unified.UnifiedHostHookStore.hdrGlowMounted(active)
        if (active) {
            isWideGamut = context.display.isWideColorGamut == true
            // size=0x0 defer setup：避免 1x1 废品 frame buffer；onSizeChanged w>0 h>0 时 setup
            if (width > 0 && height > 0 && glowRenderer == null) setup()
            applyLayerHdr(enabled = true)
            setKeepRendering(true)
            if (width > 0 && height > 0) requestRenderSafe()
        } else {
            glowPoints = emptyList()
            setKeepRendering(false)
            applyLayerHdr(enabled = false)
            // 仅清透明 + 降 brightness，不 teardown
            if (glFrameBufferRenderer != null) {
                requestRenderSafe()
            }
        }
    }

    /**
     * 设置当前活跃按压点列表，由 [HdrGlowOverlayCoordinator] 喂入。
     * 坐标为窗口坐标（[androidx.compose.ui.layout.positionInWindow]）。
     */
    fun setGlowPoints(points: List<GlowPointParams>) {
        glowPoints = points
        if (!glowActive) return
        if (glowRenderer == null) {
            if (width <= 0 || height <= 0) return
            isWideGamut = context.display.isWideColorGamut == true
            setup()
        }
        // keepRendering 已按 vsync 续绘，只更新 glowPoints 即可；再 request 会堆满 BufferPool 导致光晕停帧。
        if (!keepRendering) requestRenderSafe()
    }

    private fun applyLayerHdr(enabled: Boolean) {
        val sc = glowSurfaceControl()
        val want = enabled && HdrGlowLayerHdrPolicy.shouldApplyPerLayerHdr(hasHdrBufferFormat)
        if (want) {
            if (layerHdrApplied) return
            if (sc == null) return
            layerHdr.applyHdr(sc, HdrGlowLayerHdrPolicy.ActiveHeadroom)
            layerHdrApplied = true
            android.util.Log.i("LightSpot/HdrGlowGL", "layerHdr apply headroom=${HdrGlowLayerHdrPolicy.ActiveHeadroom}")
        } else {
            if (!layerHdrApplied) return
            layerHdr.release(sc)
            layerHdrApplied = false
            android.util.Log.i("LightSpot/HdrGlowGL", "layerHdr release")
        }
    }

    private fun glowSurfaceControl(): android.view.SurfaceControl? =
        runCatching { getSurfaceControl() }.getOrNull()

    private fun requestRenderSafe() {
        if (glFrameBufferRenderer == null) {
            if (glowActive) pendingRender = true
            return
        }
        if (!surfaceStabilizer.canRender()) {
            if (glowActive) pendingRender = true
            return
        }
        // 尺寸未就绪时禁止 render：避免 FrameBufferPool 以非法尺寸创建 HardwareBuffer 崩系统
        if (width <= 0 || height <= 0) {
            if (glowActive) pendingRender = true
            return
        }
        if (renderInFlight) {
            pendingRender = true
            return
        }
        pendingRender = false
        renderInFlight = true
        runCatching { glFrameBufferRenderer?.render() }
            .onFailure {
                renderInFlight = false
                android.util.Log.e("LightSpot/HdrGlowGL", "render fail: ${it.message}", it)
            }
    }

    private fun setup() {
        if (glowRenderer != null) return
        android.util.Log.i("LightSpot/HdrGlowGL", "setup start size=${width}x$height")
        glGeneration += 1
        glowRenderer = HdrGlowGLRenderer(context)
        glRenderer = GLRenderer().apply {
            registerEGLContextCallback(this@HdrGlowGLSurfaceView)
            start()
        }
        glFrameBufferRenderer = GLFrameBufferRenderer.Builder(this, this)
            .setGLRenderer(glRenderer)
            .apply {
                val format = pickHdrBufferFormat()
                hasHdrBufferFormat = HdrGlowLayerHdrPolicy.shouldApplyPerLayerHdr(
                    format != android.hardware.HardwareBuffer.RGBA_8888,
                )
                if (format != android.hardware.HardwareBuffer.RGBA_8888) {
                    setBufferFormat(format)
                }
            }
            .build()
        applyLayerHdr(enabled = glowActive)
        if (pendingRender) requestRenderSafe()
    }

    private fun teardown() {
        try { glRenderer?.stop(true) } catch (_: Throwable) {}
        glRenderer = null
        try { glFrameBufferRenderer?.release(true) } catch (_: Throwable) {}
        glFrameBufferRenderer = null
        glowRenderer = null
        pendingRender = false
        renderInFlight = false
        hasHdrBufferFormat = false
        pipelineReadyPosted = false
        firstGlowPresentedPosted = false
    }

    fun release() {
        glowActive = false
        setKeepRendering(false)
        applyLayerHdr(enabled = false)
        surfaceStabilizer.detach()
        teardown()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        surfaceStabilizer.onViewSizeChanged()
        if (w > 0 && h > 0 && glowRenderer == null &&
            HdrGlSurfaceSafety.shouldIdleWarmupHdrGlowGl(w, h)
        ) {
            // 横屏空闲预热 GL：post 出当前 traversal，冷启动首次按分割线不再现编 Adreno
            post { ensureGlReady() }
        }
        if (glowActive && w > 0 && h > 0) {
            requestRenderSafe()
        }
    }

    /**
     * 在真实窗口尺寸下建立 GL + 透明清帧，不升 headroom、不 vsync 续绘。
     * 须在 [setActive] 之前调用，避免首滑与 layout 抢主线程。
     */
    internal fun ensureGlReady() {
        if (width <= 0 || height <= 0) return
        if (glowRenderer == null) {
            isWideGamut = context.display.isWideColorGamut == true
            setup()
        }
        requestRenderSafe()
    }

    /** GL 线程已随 release 竞态退出：拆掉死管线，尺寸有效且仍在按压时立即重建并续绘。 */
    private fun recoverAfterGlThreadLost(generation: Int) {
        if (generation != glGeneration || glowRenderer == null) return
        android.util.Log.w("LightSpot/HdrGlowGL", "GL thread lost (gen=$generation), rebuild pipeline")
        teardown()
        if (glowActive && width > 0 && height > 0) {
            setup()
            requestRenderSafe()
        }
    }

    override fun onEGLContextCreated(eglManager: EGLManager) {
        val generation = glGeneration
        HdrGlSurfaceSafety.installGlThreadReleaseRaceHandler(
            onThreadLost = { post { recoverAfterGlThreadLost(generation) } },
        )
        val colorSpaceName = if (isWideGamut) ColorSpace.Named.DISPLAY_P3 else ColorSpace.Named.SRGB
        glowRenderer?.onContextCreated(ColorSpace.get(colorSpaceName))
    }

    override fun onEGLContextDestroyed(eglManager: EGLManager) {
        glowRenderer?.onContextDestroyed()
    }

    override fun onDrawFrame(
        eglManager: EGLManager,
        width: Int,
        height: Int,
        bufferInfo: BufferInfo,
        transform: FloatArray,
    ) {
        if (!surfaceStabilizer.canRender()) return
        if (width <= 0 || height <= 0 || bufferInfo.width <= 0 || bufferInfo.height <= 0) return
        glowRenderer?.onDrawFrameMulti(
            width, height,
            fadedGlowPoints(glowPoints),
            bufferInfo.width, bufferInfo.height, transform,
        )
    }

    override fun onDrawComplete(
        targetSurfaceControl: SurfaceControlCompat,
        transaction: SurfaceControlCompat.Transaction,
        frameBuffer: FrameBuffer,
        syncFence: SyncFenceCompat?,
    ) {
        try {
            if (!surfaceStabilizer.canRender()) return
            if (!targetSurfaceControl.isValid()) return
            if (!pipelineReadyPosted && glowRenderer != null) {
                pipelineReadyPosted = true
                post { onPipelineReady?.invoke() }
            }
            val hasVisibleGlow = glowActive && glowPoints.any { it.colorA > 0.001f }
            if (hasVisibleGlow && !firstGlowPresentedPosted) {
                firstGlowPresentedPosted = true
                post { onFirstGlowPresented?.invoke() }
            }
            val desired = HdrGlowLayerHdrPolicy.layerHeadroom(hasVisibleGlow, hasHdrBufferFormat)
            runCatching {
                if (hasHdrBufferFormat) {
                    transaction.setDataSpace(
                        targetSurfaceControl,
                        if (isWideGamut) P3_XRB else SRGB_XRB,
                    )
                    transaction.setExtendedRangeBrightness(targetSurfaceControl, 1.0f, desired)
                } else {
                    transaction.setDataSpace(targetSurfaceControl, SRGB_FULL)
                }
            }.onFailure {
                if (!HdrGlSurfaceSafety.isSurfaceControlReleaseRace(it)) {
                    android.util.Log.w("LightSpot/HdrGlowGL", "onDrawComplete fail: ${it.message}")
                }
            }
        } finally {
            post(renderCompleteRunnable)
        }
    }

    /** 出帧调度状态只在主线程读写；GL 线程出完一帧只把「完成」投回主线程。 */
    private val renderCompleteRunnable = Runnable {
        renderInFlight = false
        if (pendingRender && glowActive) requestRenderSafe()
    }

    private fun pickHdrBufferFormat(): Int {
        val baseUsage = (android.hardware.HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or
            android.hardware.HardwareBuffer.USAGE_GPU_COLOR_OUTPUT or
            android.hardware.HardwareBuffer.USAGE_COMPOSER_OVERLAY)
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        for (fmt in intArrayOf(
            android.hardware.HardwareBuffer.RGBA_FP16,
            android.hardware.HardwareBuffer.RGBA_1010102,
        )) {
            if (android.hardware.HardwareBuffer.isSupported(w, h, fmt, baseUsage.toInt(), 0L)) {
                android.util.Log.i("LightSpot/HdrGlowGL", "pick buffer format 0x${fmt.toString(16)}")
                return fmt
            }
        }
        android.util.Log.w("LightSpot/HdrGlowGL", "no HDR buffer format supported, fallback RGBA_8888")
        return android.hardware.HardwareBuffer.RGBA_8888
    }

    private fun fadedGlowPoints(points: List<GlowPointParams>): List<GlowPointParams> {
        val fade = ReturnContentFadeStore.alpha
        if (fade >= 0.999f || points.isEmpty()) return points
        return points.map { point -> point.copy(colorA = point.colorA * fade) }
    }

    companion object {
        private object HdrGlowLayerHdrNoOp : HdrGlowLayerHdr {
            override fun applyHdr(surfaceControl: android.view.SurfaceControl?, headroom: Float) = Unit
            override fun release(surfaceControl: android.view.SurfaceControl?) = Unit
        }

        private val SRGB_FULL = DataSpace.pack(
            DataSpace.STANDARD_BT709,
            DataSpace.TRANSFER_SRGB,
            DataSpace.RANGE_FULL,
        )
        private val SRGB_XRB = DataSpace.pack(
            DataSpace.STANDARD_BT709,
            DataSpace.TRANSFER_SRGB,
            DataSpace.RANGE_EXTENDED,
        )
        private val P3_XRB = DataSpace.pack(
            DataSpace.STANDARD_DCI_P3,
            DataSpace.TRANSFER_SRGB,
            DataSpace.RANGE_EXTENDED,
        )
    }
}
