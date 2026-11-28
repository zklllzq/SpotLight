package com.xmankevin.lightspot.data.llm.cloud
import android.os.SystemClock
import okhttp3.Interceptor
import okhttp3.Response
import okio.Buffer
import okio.ForwardingSource
import okio.Source
import okio.buffer
import java.util.concurrent.ConcurrentHashMap

/**
 * OkHttp 实测： [ttfbMs] 为 response headers 就绪耗时（含连接与首包），
 * [bodyMs] 为响应体读取耗时（JSON 下载）。
 */
data class CloudHttpTiming(
    val ttfbMs: Long,
    val bodyMs: Long,
)

/** 与 [CloudInferenceTelemetry] 同线程绑定 taskId，供 OkHttp 拦截器写入耗时。 */
object CloudHttpTimingContext {
    private val taskIdHolder = ThreadLocal<String?>()

    fun attach(taskId: String) {
        taskIdHolder.set(taskId)
    }

    fun detach() {
        taskIdHolder.remove()
    }

    fun currentTaskId(): String? = taskIdHolder.get()
}

internal object CloudHttpTimingRecorder {
    private val timingsByTaskId = ConcurrentHashMap<String, CloudHttpTiming>()

    fun record(taskId: String, timing: CloudHttpTiming) {
        if (taskId.isBlank()) return
        timingsByTaskId[taskId] = timing
    }

    fun take(taskId: String): CloudHttpTiming? = timingsByTaskId.remove(taskId)

    fun discard(taskId: String) {
        if (taskId.isBlank()) return
        timingsByTaskId.remove(taskId)
    }

    fun pruneOrphansExcept(retainedTaskIds: Set<String>) {
        val keep = retainedTaskIds.filter { it.isNotBlank() }.toSet()
        timingsByTaskId.keys.removeIf { it !in keep }
    }
}

/**
 * 测量首包（response headers）与响应体读取耗时；适用于 Retrofit 同步 JSON 响应。
 */
class CloudHttpTimingInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val taskId = CloudHttpTimingContext.currentTaskId()
        val request = chain.request()
        if (taskId.isNullOrBlank()) {
            return chain.proceed(request)
        }
        val callStart = SystemClock.elapsedRealtime()
        val response = chain.proceed(request)
        val ttfbMs = (SystemClock.elapsedRealtime() - callStart).coerceAtLeast(1L)
        val body = response.body
        var bodyReadStart = 0L
        var bodyMs = 0L
        val timedSource = object : ForwardingSource(body.source()) {
            override fun read(sink: Buffer, byteCount: Long): Long {
                if (bodyReadStart == 0L) {
                    bodyReadStart = SystemClock.elapsedRealtime()
                }
                val read = super.read(sink, byteCount)
                if (read == -1L && bodyReadStart > 0L) {
                    bodyMs = (SystemClock.elapsedRealtime() - bodyReadStart).coerceAtLeast(0L)
                }
                return read
            }
        }.buffer()
        val wrappedBody = object : okhttp3.ResponseBody() {
            override fun contentType() = body.contentType()
            override fun contentLength() = body.contentLength()
            override fun source() = timedSource
            override fun close() {
                if (bodyReadStart > 0L && bodyMs == 0L) {
                    bodyMs = (SystemClock.elapsedRealtime() - bodyReadStart).coerceAtLeast(0L)
                }
                CloudHttpTimingRecorder.record(
                    taskId,
                    CloudHttpTiming(ttfbMs = ttfbMs, bodyMs = bodyMs),
                )
                timedSource.close()
                body.close()
            }
        }
        return response.newBuilder().body(wrappedBody).build()
    }
}
