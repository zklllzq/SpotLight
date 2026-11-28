package com.xmankevin.lightspot.util.perf
import android.os.SystemClock
import android.util.Log
import com.xmankevin.lightspot.BuildConfig
import java.util.concurrent.ConcurrentHashMap

/**
 * 轻量耗时埋点：以 logcat（tag=[TAG]）输出各阶段相对起点的耗时，便于定位资讯打开/退出卡顿瓶颈。
 *
 * 抓取方式：`adb logcat -s LSPerf:I`
 *
 * 与 [PerfTrace]（systrace/perfetto）互补：本工具直接出文本耗时，无需抓 trace。
 */
object PerfLog {
    const val TAG = "LSPerf"

    private val starts = ConcurrentHashMap<String, Long>()

    fun start(flow: String) {
        if (!BuildConfig.DEBUG) return
        starts[flow] = SystemClock.elapsedRealtime()
        Log.i(TAG, "[$flow] START")
    }

    fun mark(flow: String, stage: String) {
        if (!BuildConfig.DEBUG) return
        val t0 = starts[flow] ?: return
        Log.i(TAG, "[$flow] $stage +${SystemClock.elapsedRealtime() - t0}ms")
    }

    fun end(flow: String, stage: String = "END") {
        if (!BuildConfig.DEBUG) return
        val t0 = starts.remove(flow) ?: return
        Log.i(TAG, "[$flow] $stage +${SystemClock.elapsedRealtime() - t0}ms")
    }
}
