package com.xmankevin.lightspot.debug

import android.util.Log
import com.xmankevin.lightspot.BuildConfig
import java.util.concurrent.atomic.AtomicBoolean

object DebugLogcatPump {
    private const val TAG = "DebugLogcatPump"
    private const val ReconnectDelayMs = 500L
    private val started = AtomicBoolean(false)

    @Volatile
    private var process: java.lang.Process? = null

    fun start() {
        if (!BuildConfig.DEBUG) return
        if (!started.compareAndSet(false, true)) return
        Thread({
            while (started.get()) {
                runCatching {
                    val pid = android.os.Process.myPid()
                    val proc = ProcessBuilder("logcat", "-v", "threadtime", "--pid", pid.toString())
                        .redirectErrorStream(true)
                        .start()
                    process = proc
                    proc.inputStream.bufferedReader().use { reader ->
                        var line = reader.readLine()
                        while (started.get() && line != null) {
                            DebugSessionDiskLog.markPumpLine()
                            DebugSessionDiskLog.append(line)
                            line = reader.readLine()
                        }
                    }
                }.onFailure { e ->
                    Log.e(TAG, "pump failed to attach", e)
                }
                runCatching { process?.destroy() }
                process = null
                if (started.get()) {
                    Thread.sleep(ReconnectDelayMs)
                }
            }
        }, "debug-logcat-pump").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        started.set(false)
        runCatching { process?.destroy() }
        process = null
    }
}
