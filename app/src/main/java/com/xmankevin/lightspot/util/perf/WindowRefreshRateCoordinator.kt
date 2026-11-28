package com.xmankevin.lightspot.util.perf
import android.os.Build
import android.view.Display
import android.view.Window
import java.util.concurrent.atomic.AtomicInteger

/**
 * 窗口刷新率：启动即钉屏幕最高档（与原先 MainActivity 120Hz 偏好一致）。
 * 分割线拖动 [acquireHigh] 保持高刷（已钉则为幂等）；资讯进出场不另拉高刷。
 */
object WindowRefreshRateCoordinator {
    private var attachedWindow: Window? = null
    private var attachedDisplay: Display? = null
    private val highHoldCount = AtomicInteger(0)

    fun attach(window: Window, display: Display?): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("WindowRefreshRateCoordinator.attach") {
        attachedWindow = window
        attachedDisplay = display
        applyHigh()
    }

    fun acquireHigh() {
        if (highHoldCount.getAndIncrement() == 0) applyHigh()
    }

    fun releaseHigh(): Unit = com.xmankevin.lightspot.util.perf.PerfTrace.asyncSection("WindowRefreshRateCoordinator.releaseHigh") {
        val next = highHoldCount.decrementAndGet()
        if (next <= 0) {
            highHoldCount.set(0)
            applyHigh()
        }
    }

    internal fun shouldPinHighRefresh(holdCount: Int): Boolean = holdCount > 0

    private fun applyHigh() {
        val window = attachedWindow ?: return
        val display = attachedDisplay ?: return
        val highRefreshMode = display.supportedModes
            ?.maxByOrNull { it.refreshRate }
            ?.takeIf { it.refreshRate >= 90f }
        val targetHz = highRefreshMode?.refreshRate ?: 120f
        setFrameRate(window, display, targetHz, highRefreshMode)
    }

    private fun setFrameRate(
        window: Window,
        display: Display,
        targetHz: Float,
        preferredMode: Display.Mode?,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                val setFrameRate = Window::class.java.getMethod(
                    "setFrameRate",
                    Float::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                )
                // FRAME_RATE_COMPATIBILITY_DEFAULT = 0（可变帧 UI）；勿用 FIXED_SOURCE=1
                setFrameRate.invoke(window, targetHz, 0)
            } catch (_: Exception) { /* 设备或系统不支持 */ }
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val params = window.attributes
            params.preferredDisplayModeId = preferredMode?.modeId ?: 0
            window.attributes = params
        }
    }
}
