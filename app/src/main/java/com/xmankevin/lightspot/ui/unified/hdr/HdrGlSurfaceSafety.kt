package com.xmankevin.lightspot.ui.unified.hdr

import android.util.Log
import androidx.annotation.AnyThread
import android.view.SurfaceHolder
import android.view.SurfaceView
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

/**
 * GLFrameBufferRenderer × SurfaceView 生命周期护栏。
 *
 * IME/insets 动画会每帧改 SurfaceView 布局尺寸 → [SurfaceView.updateSurface] →
 * destroy/create SurfaceControl，同时 GLThread 仍可能对已 release 的 SC 调 setVisibility → NPE 闪退。
 *
 * 策略：尺寸稳定后再 [SurfaceHolder.setFixedSize]；surfaceDestroyed 置位禁止 render；
 * GL 线程吞掉「Have you called release()」类 NPE（库内部 onDrawComplete 在 app callback 之前就会崩）。
 * 吞掉只保住进程：HandlerThread 的 Looper 已随异常退出，该 GL 线程不再执行任何渲染，
 * 必须经 [installGlThreadReleaseRaceHandler] 的 onThreadLost 让所属 View 重建 GL 管线。
 */
internal object HdrGlSurfaceSafety {
    private const val TAG = "LightSpot/HdrGlSafety"
    internal const val StabilizeDelayMs = 48L
    internal const val SizeEpsilonPx = 2

    /** 分割线拖动或列表滑动中禁止 setFixedSize，否则每帧重建 SC → 闪空/掉帧。 */
    internal fun shouldDeferHdrSurfaceSizeStabilize(
        paneDragInProgress: Boolean,
        listScrollInProgress: Boolean = false,
    ): Boolean = paneDragInProgress || listScrollInProgress

    /**
     * 光晕 GL 空闲预热只做**横屏**（宽>高）：大屏首滑分割线不再现编 Adreno。
     * 竖屏资讯列表不得空闲占满屏 HardwareBuffer（功耗/内存）。
     */
    internal fun shouldIdleWarmupHdrGlowGl(widthPx: Int, heightPx: Int): Boolean =
        widthPx > 0 && heightPx > 0 && widthPx > heightPx

    /** 须在 GL 线程调用；[onThreadLost] 在 GL 线程回调，调用方自行 post 回主线程。 */
    fun installGlThreadReleaseRaceHandler(onThreadLost: () -> Unit) {
        val thread = Thread.currentThread()
        if (thread.getUncaughtExceptionHandler() is ReleaseRaceSwallowHandler) return
        val previous = thread.uncaughtExceptionHandler
        thread.uncaughtExceptionHandler = ReleaseRaceSwallowHandler(previous, onThreadLost)
    }

    fun isSurfaceControlReleaseRace(error: Throwable): Boolean {
        if (error !is NullPointerException) return false
        val msg = error.message ?: return false
        return msg.contains("Have you called release()") ||
            (msg.contains("mNativeObject") && msg.contains("released"))
    }

    private class ReleaseRaceSwallowHandler(
        private val previous: Thread.UncaughtExceptionHandler?,
        private val onThreadLost: () -> Unit,
    ) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, error: Throwable) {
            if (isSurfaceControlReleaseRace(error)) {
                val recoveryFailure = runCatching { onThreadLost() }.exceptionOrNull()
                runCatching {
                    Log.e(TAG, "swallowed SurfaceControl release race on ${thread.name}, GL thread lost", error)
                    if (recoveryFailure != null) {
                        Log.e(TAG, "onThreadLost fail: ${recoveryFailure.message}", recoveryFailure)
                    }
                }
                return
            }
            previous?.uncaughtException(thread, error)
                ?: throw error
        }
    }
}

/**
 * 挂在 [SurfaceView] 上：固定 buffer 尺寸（防 IME 每帧重建 SC）+ [surfaceAlive] 门控。
 *
 * [onSurfaceReadyChanged]：surface 可绘/不可绘时回调（横竖切换、setFixedSize 重建 SC 会先 false 再 true）。
 * 调用方须在 ready=true 时补一次 render，避免「参数未变 + 上次 request 被 canRender 丢掉」导致长按光晕空白。
 *
 * [isPaneDragInProgress]：分割线拖动会话读函数（[com.xmankevin.lightspot.ui.adaptive.AdaptivePaneDragSession.inProgress]），
 * 由 Compose 侧从 `LocalAdaptivePaneDrag` 取后经 [setPaneDragInProgressSource] 注入；View 层不持进程级会话。
 */
internal class HdrGlSurfaceStabilizer(
    private val surfaceView: SurfaceView,
) : SurfaceHolder.Callback {
    @Volatile
    private var isPaneDragInProgress: () -> Boolean = { false }

    fun setPaneDragInProgressSource(source: () -> Boolean) {
        isPaneDragInProgress = source
    }
    val surfaceAlive = AtomicBoolean(false)
    /** 构造时（主线程）取一次；holder 跟 SurfaceView 同生命周期，GL 线程只读它。 */
    private val holder: SurfaceHolder = surfaceView.holder
    private var lastFixedW = 0
    private var lastFixedH = 0
    private var lastReady = false
    /**
     * 由 Compose 树内 [com.xmankevin.lightspot.ui.unified.LocalListScrollInProgress] 写入。
     * 横屏父子级各栏只推迟**本栏** Surface 的 setFixedSize，避免全局布尔被邻栏覆盖。
     * **与 glass 采样无关**——禁止借滚动关掉 [ReportHdrGlassSampleSlot] 上报。
     */
    private val hostListScrollInProgress = AtomicBoolean(false)
    /** surface 从不可绘↔可绘时回调；detach 时若曾 ready 会再发 false。 */
    var onSurfaceReadyChanged: ((Boolean) -> Unit)? = null
    private val stabilizeRunnable = Runnable {
        val w = surfaceView.width
        val h = surfaceView.height
        if (w <= 0 || h <= 0) return@Runnable
        if (lastFixedW > 0 &&
            abs(w - lastFixedW) < HdrGlSurfaceSafety.SizeEpsilonPx &&
            abs(h - lastFixedH) < HdrGlSurfaceSafety.SizeEpsilonPx
        ) {
            return@Runnable
        }
        lastFixedW = w
        lastFixedH = h
        runCatching { holder.setFixedSize(w, h) }
            .onFailure { Log.w("LightSpot/HdrGlSafety", "setFixedSize fail: ${it.message}") }
    }

    fun attach() {
        holder.addCallback(this)
    }

    fun detach() {
        surfaceView.removeCallbacks(stabilizeRunnable)
        runCatching { holder.removeCallback(this) }
        surfaceAlive.set(false)
        hostListScrollInProgress.set(false)
        publishReady(false)
    }

    fun setHostListScrollInProgress(value: Boolean) {
        val was = hostListScrollInProgress.getAndSet(value)
        if (was && !value) {
            // 滚动结束：补跑滚动期推迟的 setFixedSize，避免停滑后仍用旧 buffer
            scheduleStabilize()
        }
    }

    fun onViewSizeChanged() {
        if (HdrGlSurfaceSafety.shouldDeferHdrSurfaceSizeStabilize(
                isPaneDragInProgress(),
                hostListScrollInProgress.get() ||
                    com.xmankevin.lightspot.ui.unified.BackToTopScrollGuard.isInProgress(),
            )
        ) {
            return
        }
        scheduleStabilize()
    }

    private fun scheduleStabilize() {
        surfaceView.removeCallbacks(stabilizeRunnable)
        if (lastFixedW == 0 || lastFixedH == 0) {
            // 首帧立刻固定，避免首绘前无 buffer
            stabilizeRunnable.run()
        } else {
            surfaceView.postDelayed(stabilizeRunnable, HdrGlSurfaceSafety.StabilizeDelayMs)
        }
    }

    /** GL 线程也会调：只读原子标志与 [android.view.Surface.isValid]（系统内部加锁）。 */
    @AnyThread
    fun canRender(): Boolean =
        surfaceAlive.get() && holder.surface.isValid

    private fun publishReady(ready: Boolean) {
        if (ready == lastReady) return
        lastReady = ready
        onSurfaceReadyChanged?.invoke(ready)
    }

    private fun refreshReady() {
        publishReady(canRender())
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        surfaceAlive.set(true)
        refreshReady()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        surfaceAlive.set(width > 0 && height > 0 && holder.surface.isValid)
        refreshReady()
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surfaceAlive.set(false)
        surfaceView.removeCallbacks(stabilizeRunnable)
        publishReady(false)
    }
}
