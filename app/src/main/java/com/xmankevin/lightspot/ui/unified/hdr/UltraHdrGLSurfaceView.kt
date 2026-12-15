package com.xmankevin.lightspot.ui.unified.hdr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.hardware.DataSpace
import android.os.Build
import android.util.AttributeSet
import android.view.SurfaceView
import androidx.annotation.RequiresApi
import androidx.graphics.lowlatency.BufferInfo
import androidx.graphics.opengl.FrameBuffer
import androidx.graphics.opengl.GLFrameBufferRenderer
import androidx.graphics.opengl.GLRenderer
import androidx.graphics.opengl.egl.EGLManager
import androidx.graphics.surface.SurfaceControlCompat
import androidx.hardware.SyncFenceCompat

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
class UltraHdrGLSurfaceView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : SurfaceView(context, attrs), GLRenderer.EGLContextCallback, GLFrameBufferRenderer.Callback {

    private val surfaceStabilizer = HdrGlSurfaceStabilizer(this)

    init {
        // 默认 OPAQUE 挖洞 SurfaceView 会带一个纯色 "Background for … SurfaceView" 子层；
        // 该子层继承本层 HDR EdrInfo 后无法 HWC 直合，每帧回落 RenderEngine（trace: ClientByHwc +
        // SOLID_COLOR + gles->），HDR 页 buffer 队列排不空 → Buffer Stuffing。
        // TRANSLUCENT 让系统隐藏该背景层；GL 输出仍 alpha=1，dataspace / headroom / 画质配方不变。
        holder.setFormat(android.graphics.PixelFormat.TRANSLUCENT)
        surfaceStabilizer.attach()
    }

    private var glRenderer: GLRenderer? = null
    private var glFrameBufferRenderer: GLFrameBufferRenderer? = null
    private var ultraHDRRenderer: UltraHDRRenderer? = null
    private var bitmap: Bitmap? = null
    private var isWideGamut: Boolean = false
    /** 每次 [setup] 自增；GL 线程丢失回调带上自己那一代，旧代回调不得拆新管线。 */
    @Volatile
    private var glGeneration = 0
    @Volatile
    private var firstFrameGeneration = -1

    /** 当前这张图的首帧已交给合成器时回调一次（主线程）；换图 / 重建管线后再报一次。 */
    var onFirstFrameShown: (() -> Unit)? = null

    fun setHdrBitmap(bmp: Bitmap) {
        android.util.Log.i("LightSpot/UltraHdrGL", "setHdrBitmap called same=${bmp === bitmap} hasGainmap=${bmp.hasGainmap()}")
        if (bmp === bitmap) return
        bitmap = bmp
        isWideGamut = context.display.isWideColorGamut == true
        teardown()
        setup()
    }

    /**
     * 同步本 Surface 所在栏的列表滑动态（Compose [LocalListScrollInProgress]）。
     * 仅推迟 setFixedSize，不改变 HDR 画质 / glass 采样。
     */
    fun setHostListScrollInProgress(inProgress: Boolean) {
        surfaceStabilizer.setHostListScrollInProgress(inProgress)
    }

    private var hiddenForDetach = false

    /**
     * 盖图期间宿主不画本 View，表面由渲染线程随同一帧撤下（见 HdrImageSurfaceView）。
     * 可见性不能动：设成不可见会当场销毁表面，盖图还没上屏，露一帧黑底。
     * 撤下期间表面和缓冲都在，重新画出来就是原画面，此时直接补报 [onFirstFrameShown]。
     */
    fun setHiddenForDetach(hidden: Boolean) {
        if (hidden == hiddenForDetach) return
        hiddenForDetach = hidden
        android.util.Log.i("LightSpot/UltraHdrGL", "hiddenForDetach=$hidden")
        if (hidden) return
        val generation = glGeneration
        if (firstFrameGeneration == generation) {
            post { if (generation == glGeneration && !hiddenForDetach) onFirstFrameShown?.invoke() }
        }
    }

    /** 分割线拖动会话读函数（Compose 侧从 `LocalAdaptivePaneDrag` 注入）；拖动中推迟 setFixedSize。 */
    fun setPaneDragInProgressSource(source: () -> Boolean) {
        surfaceStabilizer.setPaneDragInProgressSource(source)
    }

    private fun setup() {
        val bmp = bitmap ?: run {
            android.util.Log.i("LightSpot/UltraHdrGL", "setup SKIP: no bitmap")
            return
        }
        android.util.Log.i("LightSpot/UltraHdrGL", "setup start hasGainmap=${bmp.hasGainmap()} cs=${bmp.colorSpace}")
        // API 35+ 用 setDesiredHdrHeadroom 让该 SurfaceView 独立 HDR，不需要窗口 colorMode=HDR
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            try {
                setDesiredHdrHeadroom(bmp.gainmap?.displayRatioForFullHdr ?: 4.0f)
                android.util.Log.i("LightSpot/UltraHdrGL", "setDesiredHdrHeadroom OK")
            } catch (e: Throwable) {
                android.util.Log.w("LightSpot/UltraHdrGL", "setDesiredHdrHeadroom fail: ${e.message}")
            }
        }
        glGeneration += 1
        ultraHDRRenderer = UltraHDRRenderer(context, bmp)
        glRenderer = GLRenderer().apply {
            registerEGLContextCallback(this@UltraHdrGLSurfaceView)
            start()
        }
        glFrameBufferRenderer = GLFrameBufferRenderer.Builder(this, this)
            .setGLRenderer(glRenderer)
            .apply {
                val format = pickHdrBufferFormat()
                if (format != android.hardware.HardwareBuffer.RGBA_8888) {
                    setBufferFormat(format)
                }
            }
            .build()
        android.util.Log.i("LightSpot/UltraHdrGL", "setup done glRenderer=$glRenderer fbRenderer=$glFrameBufferRenderer")
    }

    private fun pickHdrBufferFormat(): Int {
        val baseUsage = (android.hardware.HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or
            android.hardware.HardwareBuffer.USAGE_GPU_COLOR_OUTPUT or
            android.hardware.HardwareBuffer.USAGE_COMPOSER_OVERLAY)
        for (fmt in intArrayOf(
            android.hardware.HardwareBuffer.RGBA_FP16,
            android.hardware.HardwareBuffer.RGBA_1010102,
        )) {
            if (android.hardware.HardwareBuffer.isSupported(
                    width.coerceAtLeast(1),
                    height.coerceAtLeast(1),
                    fmt,
                    baseUsage.toInt(),
                    0L
                )
            ) {
                android.util.Log.i("LightSpot/UltraHdrGL", "pick buffer format 0x${fmt.toString(16)}")
                return fmt
            }
        }
        android.util.Log.w("LightSpot/UltraHdrGL", "no HDR buffer format supported, fallback RGBA_8888")
        return android.hardware.HardwareBuffer.RGBA_8888
    }

    private fun teardown() {
        // 与 HdrGlow 一致：先停 GLThread 再 release FrameBuffer，缩短 SC release 竞态窗口
        try { glRenderer?.stop(true) } catch (_: Throwable) {}
        glRenderer = null
        try { glFrameBufferRenderer?.release(true) } catch (_: Throwable) {}
        glFrameBufferRenderer = null
        ultraHDRRenderer = null
    }

    fun release() {
        visibility = android.view.View.GONE
        surfaceStabilizer.detach()
        teardown()
        bitmap = null
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        surfaceStabilizer.onViewSizeChanged()
    }

    /** GL 线程已随 release 竞态退出：同一张图原样重建管线，否则此后尺寸变化不再重绘。 */
    private fun recoverAfterGlThreadLost(generation: Int) {
        if (generation != glGeneration || bitmap == null) return
        android.util.Log.w("LightSpot/UltraHdrGL", "GL thread lost (gen=$generation), rebuild pipeline")
        teardown()
        setup()
    }

    override fun onEGLContextCreated(eglManager: EGLManager) {
        val generation = glGeneration
        HdrGlSurfaceSafety.installGlThreadReleaseRaceHandler(
            onThreadLost = { post { recoverAfterGlThreadLost(generation) } },
        )
        val colorSpaceName = if (isWideGamut) ColorSpace.Named.DISPLAY_P3 else ColorSpace.Named.SRGB
        try {
            ultraHDRRenderer?.onContextCreated(ColorSpace.get(colorSpaceName))
        } catch (e: Throwable) {
            android.util.Log.e("LightSpot/UltraHdrGL", "onContextCreated fail: ${e.message}", e)
        }
    }

    override fun onEGLContextDestroyed(eglManager: EGLManager) {
        ultraHDRRenderer?.onContextDestroyed()
    }

    override fun onDrawFrame(
        eglManager: EGLManager,
        width: Int,
        height: Int,
        bufferInfo: BufferInfo,
        transform: FloatArray,
    ) {
        if (!surfaceStabilizer.canRender()) return
        // bufferRatio 用 display.hdrSdrRatio（SDR 白编码基准），desiredRatio 用 gainmap 的 displayRatioForFullHdr
        val bufferRatio = context.display.hdrSdrRatio
        val desired = ultraHDRRenderer?.desiredHdrSdrRatio ?: 1.0f
        ultraHDRRenderer?.onDrawFrame(
            width, height, bufferRatio, desired,
            bufferInfo.width, bufferInfo.height, transform,
        )
    }

    override fun onDrawComplete(
        targetSurfaceControl: SurfaceControlCompat,
        transaction: SurfaceControlCompat.Transaction,
        frameBuffer: FrameBuffer,
        syncFence: SyncFenceCompat?,
    ) {
        if (!surfaceStabilizer.canRender()) return
        if (!targetSurfaceControl.isValid()) return
        val desired = ultraHDRRenderer?.desiredHdrSdrRatio ?: 1.0f
        val hdrSdrRatio = context.display.hdrSdrRatio
        runCatching {
            transaction.setDataSpace(
                targetSurfaceControl,
                if (isWideGamut) P3_XRB else SRGB_XRB,
            )
            transaction.setExtendedRangeBrightness(targetSurfaceControl, hdrSdrRatio, desired)
        }.onFailure {
            if (!HdrGlSurfaceSafety.isSurfaceControlReleaseRace(it)) {
                android.util.Log.w("LightSpot/UltraHdrGL", "onDrawComplete fail: ${it.message}")
            }
        }
        val generation = glGeneration
        if (firstFrameGeneration != generation) {
            firstFrameGeneration = generation
            post { if (generation == glGeneration) onFirstFrameShown?.invoke() }
        }
    }

    companion object {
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
