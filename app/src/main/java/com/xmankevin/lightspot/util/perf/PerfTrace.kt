package com.xmankevin.lightspot.util.perf
import android.os.Build
import android.os.Trace
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 调试用 systrace/perfetto 埋点工具。
 * 产物可被 perfetto / Android Studio Profiler 捕获，统一以 "LS." 前缀便于搜索。
 *
 * - [section] / [begin] / [end]：同步段，begin/end 必须在同一线程内配对。
 * - [asyncBegin] / [asyncEnd]：异步段，可跨线程、跨 suspend 挂起点配对。
 *   需要 API ≥ 29（Android Q），低版本降级为普通 beginSection/endSection。
 */
object PerfTrace {
    const val PREFIX = "LS."
    private val cookieSeq = AtomicInteger(1)

    @Suppress("UnclosedTrace")
    inline fun <T> section(name: String, block: () -> T): T {
        Trace.beginSection(PREFIX + name)
        try {
            return block()
        } finally {
            Trace.endSection()
        }
    }

    /**
     * 所有者入口埋点：异步段可跨挂起点与线程；inline，块内 `return` 仍从调用函数返回。
     * 未在抓 trace 时直接执行，不分配 cookie。
     */
    inline fun <T> asyncSection(name: String, block: () -> T): T {
        if (!isTracing()) return block()
        val cookie = asyncBegin(name)
        try {
            return block()
        } finally {
            asyncEnd(name, cookie)
        }
    }

    /** 本机 JVM 单测里 android.os.Trace 是会抛「not mocked」的桩，视为未在抓 trace；真机不会抛。 */
    fun isTracing(): Boolean = try {
        Trace.isEnabled()
    } catch (e: RuntimeException) {
        false
    }

    /** `withContext(Dispatchers.IO)` + [asyncSection]：IO 型所有者入口原位替换；块内标签用 `return@ioSection`。 */
    suspend inline fun <T> ioSection(name: String, crossinline block: suspend CoroutineScope.() -> T): T =
        withContext(Dispatchers.IO) { asyncSection(name) { block() } }

    @Suppress("UnclosedTrace")
    fun begin(name: String) {
        Trace.beginSection(PREFIX + name)
    }

    fun end() {
        Trace.endSection()
    }

    @Suppress("UnclosedTrace")
    fun asyncBegin(name: String): Int {
        val cookie = cookieSeq.getAndIncrement()
        val full = PREFIX + name
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Trace.beginAsyncSection(full, cookie)
        } else {
            Trace.beginSection(full)
        }
        return cookie
    }

    fun asyncEnd(name: String, cookie: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Trace.endAsyncSection(PREFIX + name, cookie)
        } else {
            Trace.endSection()
        }
    }
}
