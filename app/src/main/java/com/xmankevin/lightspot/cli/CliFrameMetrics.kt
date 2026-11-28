package com.xmankevin.lightspot.cli

import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.FrameMetrics
import android.view.Window
import java.util.concurrent.atomic.AtomicInteger

/**
 * 按帧掉帧计数。只读采集，不得关 Backdrop / 只铺色 / 拆形变。
 */
object CliFrameMetrics {
    private const val JankNs = 20_000_000L
    private val drops = AtomicInteger(0)
    private val attached = AtomicInteger(0)

    fun reset() {
        drops.set(0)
    }

    fun dropCount(): Int = drops.get()

    fun attach(window: Window) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return
        if (!attached.compareAndSet(0, 1)) return
        window.addOnFrameMetricsAvailableListener(
            { _, metrics, _ ->
                val total = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
                if (total >= JankNs) drops.incrementAndGet()
            },
            Handler(Looper.getMainLooper()),
        )
    }
}
