package com.xmankevin.lightspot.debug

import android.content.Context
import android.util.Log
import com.xmankevin.lightspot.BuildConfig
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.system.exitProcess

object DebugSessionDiskLog {
    private const val TAG = "DebugSessionDiskLog"
    private const val EXECUTOR_THREAD_NAME = "debug-session-disk-log"
    private const val CRASH_DRAIN_TIMEOUT_MS = 1_000L

    private val initialized = AtomicBoolean(false)
    private val writesPaused = AtomicBoolean(false)
    private val pumpLines = AtomicInteger(0)
    private val timestampFormat = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
    private val executor: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, EXECUTOR_THREAD_NAME).apply { isDaemon = true }
    }

    @Volatile
    private var dir: File? = null

    @Volatile
    private var currentShard: File? = null

    @Volatile
    private var zipProtectNames: Set<String> = emptySet()

    @Volatile
    private var filesDir: File? = null

    private val writeLock = Any()

    fun init(appContext: Context) {
        if (!BuildConfig.DEBUG) return
        if (!initialized.compareAndSet(false, true)) return
        val app = appContext.applicationContext
        filesDir = app.filesDir
        installCrashRecorder()
        executor.execute {
            val sessionDir = File(app.filesDir, DebugSessionStorePolicy.DIR_NAME).apply { mkdirs() }
            dir = sessionDir
            currentShard = File(sessionDir, "session-${timestampFormat.format(Date())}.log")
            appendLine("=== DebugSessionDiskLog init ${Date()} ===")
            rollIfNeeded()
            Log.i(TAG, "session dir=${sessionDir.absolutePath}")
        }
    }

    fun append(line: String) {
        if (!BuildConfig.DEBUG || line.isBlank()) return
        executor.execute { appendLine(line) }
    }

    fun markPumpLine() {
        pumpLines.incrementAndGet()
    }

    fun pumpLineCount(): Int = pumpLines.get()

    fun shipGateHasPumpLines(): Boolean = DebugSessionStorePolicy.shipGatePasses(pumpLines.get())

    fun pauseWrites() {
        writesPaused.set(true)
    }

    fun resumeWrites() {
        writesPaused.set(false)
    }

    fun setZipProtectNames(names: Set<String>) {
        zipProtectNames = names
    }

    fun sessionDirOrNull(): File? = dir

    fun listShardMetas(): List<DebugSessionShardMeta> {
        val d = dir ?: return emptyList()
        return d.listFiles().orEmpty()
            .filter { it.isFile }
            .map { DebugSessionShardMeta(it.name, it.lastModified(), it.length()) }
    }

    fun clearSessionShards() {
        val d = dir ?: return
        d.listFiles().orEmpty()
            .filter { it.isFile && DebugSessionStorePolicy.isSessionShard(it.name) }
            .forEach { runCatching { it.delete() } }
        currentShard = File(d, "session-${timestampFormat.format(Date())}.log")
    }

    private fun appendLine(line: String) {
        if (writesPaused.get()) return
        val shard = currentShard ?: return
        runCatching {
            writeToShard(shard, line)
            bytesSinceRoll += line.length + 1
            val now = System.currentTimeMillis()
            if (bytesSinceRoll >= ROLL_CHECK_BYTES || now - lastRollAtMs >= ROLL_CHECK_INTERVAL_MS) {
                rollIfNeeded()
            }
        }.onFailure { e -> Log.w(TAG, "append failed", e) }
    }

    // 每行都列目录排序会在多图页面产生大量临时分配；上限 MAX_BYTES 远大于检查间隔，超出量可忽略。
    private const val ROLL_CHECK_BYTES = 1L * 1024 * 1024
    private const val ROLL_CHECK_INTERVAL_MS = 10_000L
    private var bytesSinceRoll = 0L
    private var lastRollAtMs = 0L

    private fun writeToShard(shard: File, text: String) {
        synchronized(writeLock) {
            FileOutputStream(shard, true).use { out ->
                out.write(text.toByteArray(StandardCharsets.UTF_8))
                out.write('\n'.code)
            }
        }
    }

    /**
     * 崩溃时系统的堆栈要经 logcat 泵、再经写盘线程才落盘，进程先被杀就丢了。
     * 在崩溃线程上先让写盘队列排空（限时），再同步写入堆栈，然后交还原处理链（不改变崩溃行为）。
     */
    private fun installCrashRecorder() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { recordCrash(thread, error) }
            if (previous != null) {
                previous.uncaughtException(thread, error)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
                exitProcess(10)
            }
        }
    }

    private fun recordCrash(thread: Thread, error: Throwable) {
        if (Thread.currentThread().name != EXECUTOR_THREAD_NAME) {
            executor.shutdown()
            executor.awaitTermination(CRASH_DRAIN_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        }
        val shard = currentShard ?: filesDir?.let { base ->
            File(File(base, DebugSessionStorePolicy.DIR_NAME).apply { mkdirs() }, "session-${timestampFormat.format(Date())}.log")
        } ?: return
        val stamp = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
        val prefix = "$stamp ${android.os.Process.myPid()} ${android.os.Process.myTid()} E DebugSessionCrash:"
        val body = Log.getStackTraceString(error).lineSequence()
            .filter { it.isNotEmpty() }
            .joinToString("\n") { "$prefix $it" }
        writeToShard(shard, "$prefix FATAL EXCEPTION: ${thread.name}\n$body")
    }

    private fun rollIfNeeded() {
        bytesSinceRoll = 0L
        lastRollAtMs = System.currentTimeMillis()
        val d = dir ?: return
        val metas = d.listFiles().orEmpty()
            .filter { it.isFile }
            .map { DebugSessionShardMeta(it.name, it.lastModified(), it.length()) }
        val toDelete = DebugSessionStorePolicy.filesToDeleteForCap(
            metas,
            protectNames = zipProtectNames,
        )
        toDelete.forEach { name ->
            runCatching { File(d, name).delete() }
        }
    }
}
