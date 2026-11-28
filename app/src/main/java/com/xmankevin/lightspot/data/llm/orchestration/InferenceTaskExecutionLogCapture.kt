package com.xmankevin.lightspot.data.llm.orchestration
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

import com.xmankevin.lightspot.data.llm.inference.InferenceDiskLog
/**
 * 按 taskId 缓存推理任务执行期日志行（与 logcat 行格式一致），任务完成时由 [InferenceTaskHistoryDataStore] 落盘。
 * 历史删除时通过 [discard]/[pruneOrphansExcept] 清理运行期缓冲。
 */
object InferenceTaskExecutionLogCapture {

    private const val MAX_LINES_PER_TASK = 300

    private val buffersByTaskId = ConcurrentHashMap<String, ArrayDeque<String>>()

    private val timestampFormat = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    fun append(taskId: String, priority: Int, tag: String, message: String) {
        if (taskId.isBlank() || message.isBlank()) return
        val line = formatLogLine(priority, tag, message)
        InferenceDiskLog.mirror(priority, tag, message)
        synchronized(buffersByTaskId) {
            val buffer = buffersByTaskId.getOrPut(taskId) { ArrayDeque() }
            buffer.addLast(line)
            while (buffer.size > MAX_LINES_PER_TASK) {
                buffer.removeFirst()
            }
        }
    }

    fun appendCloudApi(taskId: String, priority: Int, message: String) {
        append(taskId, priority, "LightSpotAPI", message)
    }

    /** 取出并清空该 taskId 的运行期缓冲（落库后调用）。 */
    fun takeSnapshot(taskId: String): List<String> {
        if (taskId.isBlank()) return emptyList()
        synchronized(buffersByTaskId) {
            val buffer = buffersByTaskId.remove(taskId) ?: return emptyList()
            return buffer.toList()
        }
    }

    /** 合并多个 taskId / batchId 的缓冲行并清空对应缓冲（手动 addRecord 前调用）。 */
    fun takeSnapshotsForTaskIds(taskIds: Collection<String>): List<String> {
        if (taskIds.isEmpty()) return emptyList()
        val merged = mutableListOf<String>()
        synchronized(buffersByTaskId) {
            taskIds.distinct().filter { it.isNotBlank() }.forEach { id ->
                buffersByTaskId.remove(id)?.forEach { merged.add(it) }
            }
        }
        return merged
    }

    fun discard(taskId: String) {
        if (taskId.isBlank()) return
        buffersByTaskId.remove(taskId)
    }

    fun pruneOrphansExcept(retainedTaskIds: Set<String>) {
        val keep = retainedTaskIds.filter { it.isNotBlank() }.toSet()
        buffersByTaskId.keys.removeIf { it !in keep }
    }

    internal fun formatLogLine(priority: Int, tag: String, message: String): String {
        val level = when (priority) {
            Log.VERBOSE -> "V"
            Log.DEBUG -> "D"
            Log.INFO -> "I"
            Log.WARN -> "W"
            Log.ERROR -> "E"
            Log.ASSERT -> "A"
            else -> "D"
        }
        val ts = timestampFormat.format(Date())
        return "$ts $level/$tag: $message"
    }
}
