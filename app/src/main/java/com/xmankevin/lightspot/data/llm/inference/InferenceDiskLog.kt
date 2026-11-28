package com.xmankevin.lightspot.data.llm.inference
import android.content.Context
import android.util.Log
import com.xmankevin.lightspot.BuildConfig
import com.xmankevin.lightspot.debug.DebugSessionDiskLog
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.OnDeviceTaskQueue
/**
 * Debug 包：推理相关日志并入会话仓，不再持续镜像公共 Download。
 * Release 包 [mirror] 为 no-op。
 */
object InferenceDiskLog {
    private const val TAG = "InferenceDiskLog"
    private const val FILE_NAME = "inference_debug.log"
    const val EXPORT_FILE_NAME = "lightspot_inference_debug.log"
    private const val MAX_BYTES = 4 * 1024 * 1024L

    private val timestampFormat = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
    private val initialized = AtomicBoolean(false)
    private val executor: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "inference-disk-log").apply { isDaemon = true }
    }

    @Volatile
    private var logFile: File? = null

    fun init(appContext: Context) {
        if (!BuildConfig.DEBUG) return
        if (!initialized.compareAndSet(false, true)) return
        val app = appContext.applicationContext
        executor.execute {
            val initLine = "=== InferenceDiskLog init ${timestampFormat.format(Date())} ==="
            logFile = File(app.filesDir, FILE_NAME).also { file ->
                trimIfOversized(file)
                appendLineToFile(file, initLine)
                Log.i(TAG, "writing to ${file.absolutePath}")
            }
            DebugSessionDiskLog.append(initLine)
        }
    }

    fun mirror(priority: Int, tag: String, message: String) {
        if (!BuildConfig.DEBUG || message.isBlank()) return
        val file = logFile ?: return
        val level = when (priority) {
            Log.VERBOSE -> "V"
            Log.DEBUG -> "D"
            Log.INFO -> "I"
            Log.WARN -> "W"
            Log.ERROR -> "E"
            Log.ASSERT -> "A"
            else -> "D"
        }
        val line = "${timestampFormat.format(Date())} $level/$tag: $message"
        executor.execute {
            runCatching {
                appendLineToFile(file, line)
                DebugSessionDiskLog.append(line)
            }.onFailure { e -> Log.w(TAG, "mirror append failed", e) }
        }
    }

    fun mirrorTagIfRelevant(priority: Int, tag: String, message: String) {
        if (!isRelevantTag(tag)) return
        mirror(priority, tag, message)
    }

    private fun isRelevantTag(tag: String): Boolean {
        if (tag.startsWith("LightSpot/") && (
                tag.contains("Llm", ignoreCase = true) ||
                    tag.contains("Inference", ignoreCase = true) ||
                    tag.contains("VectorPrecompute", ignoreCase = true) ||
                    tag.contains("AiSemantic", ignoreCase = true)
                )
        ) return true
        return tag in RELEVANT_TAGS ||
            tag.contains("mnn", ignoreCase = true) ||
            tag.contains("Inference", ignoreCase = true) ||
            tag.contains("LlmTask", ignoreCase = true)
    }

    private val RELEVANT_TAGS = setOf(
        "LlmTaskRouter",
        "LightSpot/LlmTaskRouter",
        "InferenceTaskCoordinator",
        "OnDeviceTaskQueue",
        "InferencePerf",
        "lightspot_mnn_jni",
        "MnnNative",
        "LS.Home.Session",
        "ModelResidency",
        "V14717Residency",
        "LightSpot/NotInterestedVec",
        "InferenceThermal",
        "LightSpot/Power",
    )

    private fun appendLineToFile(file: File, line: String) {
        trimIfOversized(file)
        FileOutputStream(file, true).use { out ->
            out.write(line.toByteArray(StandardCharsets.UTF_8))
            out.write('\n'.code)
        }
    }

    private fun trimIfOversized(file: File) {
        if (!file.exists() || file.length() <= MAX_BYTES) return
        val bytes = file.readBytes()
        val start = (bytes.size - MAX_BYTES / 2).coerceAtLeast(0L).toInt()
        val keep = bytes.copyOfRange(start, bytes.size)
        file.writeBytes(keep)
    }
}
