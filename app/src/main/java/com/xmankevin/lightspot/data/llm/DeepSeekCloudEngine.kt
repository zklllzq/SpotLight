package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.llm.cloud.CloudCredentialMissingException
import android.util.Log
import com.xmankevin.lightspot.data.remote.BalanceResponse
import com.xmankevin.lightspot.data.remote.ChatMessage
import com.xmankevin.lightspot.data.remote.ChatRequest
import com.xmankevin.lightspot.data.remote.ChatResponse
import com.xmankevin.lightspot.data.remote.DeepSeekApi
import com.xmankevin.lightspot.data.remote.ResponseFormat
import com.xmankevin.lightspot.data.remote.DeepSeekCallGuard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import okhttp3.MediaType.Companion.toMediaType
import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import kotlinx.serialization.json.JsonObject
import com.xmankevin.lightspot.data.json.parseJsonObjectOrNull
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

import com.xmankevin.lightspot.data.llm.cloud.CloudHttpTimingInterceptor
import com.xmankevin.lightspot.data.llm.cloud.CloudInferenceTelemetry
import com.xmankevin.lightspot.data.llm.inference.InferenceDiskLog
enum class CloudLlmOutput {
    TEXT,
    JSON,
}

enum class CloudLlmTimeout {
    DEFAULT,
    INSIGHT,
}

/**
 * DeepSeek 云端模型 HTTP 整次调用上限。
 * 必须挂在引擎 OkHttp 客户端上，覆盖 [DeepSeekCloudEngine.chatText] / [chatJson]；
 * 禁止只给某一能力在 Runner 里单开。慢吐字节会刷新空闲 readTimeout，没有 callTimeout 会把请求挂死。
 */
internal const val DEEPSEEK_CLOUD_CALL_TIMEOUT_MS = 60_000L

/**
 * DeepSeek 云端 HTTP 引擎：只暴露 [chatText] / [chatJson] / [getBalance]。
 * 能力 prompt、解析、健康门一律在对应 `*Runner`。
 */
object DeepSeekCloudEngine {
    private const val TAG_JSON_TASK = "LightSpot/DeepSeekJsonTask"
    private const val DEEPSEEK_API_ROOT = "https://api.deepseek.com/"
    private const val MAX_CLOUD_RETRIES = 2
    private const val CLOUD_RETRY_BASE_DELAY_MS = 500L

    private val retrofitLock = Any()
    @Volatile private var cachedDeepSeekApi: DeepSeekApi? = null
    @Volatile private var cachedInsightDeepSeekApi: DeepSeekApi? = null

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .callTimeout(DEEPSEEK_CLOUD_CALL_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor(CloudHttpTimingInterceptor())
        .build()

    /** AI 速览：较短空闲读超时 + 独立 Retrofit；整次调用上限与默认客户端相同。 */
    private val insightCloudClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .callTimeout(DEEPSEEK_CLOUD_CALL_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor(CloudHttpTimingInterceptor())
        .build()

    internal fun shouldRetryJsonTaskForLength(finishReason: String?, attempt: Int): Boolean {
        return attempt == 0 && finishReason.equals("length", ignoreCase = true)
    }

    internal fun bumpJsonRetryMaxTokens(currentMaxTokens: Int, retryCap: Int): Int {
        val raised = (currentMaxTokens * 1.5f).toInt().coerceAtLeast(currentMaxTokens + 128)
        return raised.coerceAtMost(retryCap)
    }

    internal suspend fun currentJsonTaskTraceId(): String? = coroutineContext.getInferenceTaskId()

    internal fun hashArticleLink(articleLink: String?): String? {
        val raw = articleLink?.trim().orEmpty()
        if (raw.isBlank()) return null
        val bytes = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { b -> "%02x".format(b) }.take(12)
    }

    internal fun buildJsonTaskLogLine(
        task: String,
        traceId: String?,
        articleLinkHash: String?,
        stage: String,
        model: String,
        finishReason: String?,
        responseLength: Int,
        message: String,
    ): String {
        return "task=$task trace_id=${traceId ?: "na"} article_link_hash=${articleLinkHash ?: "na"} " +
            "stage=$stage model=$model finish_reason=${finishReason ?: "null"} response_len=$responseLength error=$message"
    }

    private fun logJsonTaskFailure(
        task: String,
        traceId: String?,
        articleLinkHash: String?,
        model: String,
        finishReason: String?,
        responseLength: Int,
        stage: String,
        message: String,
    ) {
        val line = buildJsonTaskLogLine(task, traceId, articleLinkHash, stage, model, finishReason, responseLength, message)
        Log.w(TAG_JSON_TASK, line)
        InferenceDiskLog.mirror(Log.WARN, TAG_JSON_TASK, line)
    }

    private val jsonConverterFactory = LightSpotJsonEngine.shared.asConverterFactory("application/json; charset=UTF-8".toMediaType())

    private fun insightDeepSeekApi(): DeepSeekApi {
        synchronized(retrofitLock) {
            if (cachedInsightDeepSeekApi == null) {
                cachedInsightDeepSeekApi = Retrofit.Builder()
                    .baseUrl(DEEPSEEK_API_ROOT)
                    .client(insightCloudClient)
                    .addConverterFactory(jsonConverterFactory)
                    .build()
                    .create(DeepSeekApi::class.java)
            }
            return cachedInsightDeepSeekApi!!
        }
    }

    private fun deepSeekApi(): DeepSeekApi {
        synchronized(retrofitLock) {
            if (cachedDeepSeekApi == null) {
                cachedDeepSeekApi = Retrofit.Builder()
                    .baseUrl(DEEPSEEK_API_ROOT)
                    .client(client)
                    .addConverterFactory(jsonConverterFactory)
                    .build()
                    .create(DeepSeekApi::class.java)
            }
            return cachedDeepSeekApi!!
        }
    }

    private suspend fun <T> retryOnTransientNetwork(block: suspend () -> T): T {
        var attempt = 0
        var delayMs = CLOUD_RETRY_BASE_DELAY_MS
        while (true) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            try {
                return block()
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                attempt++
                if (attempt > MAX_CLOUD_RETRIES ||
                    DeepSeekCallGuard.isTimeoutFailure(e) ||
                    !DeepSeekCallGuard.isTransientNetworkError(e)
                ) throw e
                Log.w(TAG_JSON_TASK, "云端请求第 $attempt 次重试（${e.javaClass.simpleName}: ${e.message}），退避 ${delayMs}ms")
                delay(delayMs)
                delayMs = (delayMs * 2).coerceAtMost(2000L)
            }
        }
    }

    private suspend fun cloudChat(
        authorization: String,
        body: ChatRequest,
        timeout: CloudLlmTimeout,
    ): ChatResponse =
        CloudInferenceTelemetry.executeChat {
            retryOnTransientNetwork {
                val api = when (timeout) {
                    CloudLlmTimeout.INSIGHT -> insightDeepSeekApi()
                    CloudLlmTimeout.DEFAULT -> deepSeekApi()
                }
                api.chat(authorization = authorization, body = body)
            }
        }

    suspend fun chatText(
        systemPrompt: String,
        userPrompt: String,
        apiKey: String,
        maxTokens: Int,
        temperature: Float = 0.3f,
        model: String,
        timeout: CloudLlmTimeout = CloudLlmTimeout.DEFAULT,
    ): Result<String> = com.xmankevin.lightspot.util.perf.PerfTrace.ioSection("DeepSeekCloudEngine.chatText") {
        try {
            val key = apiKey.takeIf { it.isNotBlank() }
                ?: return@ioSection Result.failure(
                    CloudCredentialMissingException.deepSeek(),
                )
            val capped = maxTokens.coerceIn(1, 32_768)
            val response = cloudChat(
                authorization = "Bearer $key",
                body = ChatRequest(
                    model = model,
                    messages = listOf(
                        ChatMessage(role = "system", content = systemPrompt),
                        ChatMessage(role = "user", content = userPrompt),
                    ),
                    temperature = temperature,
                    max_tokens = capped,
                ),
                timeout = timeout,
            )
            val content = response.choices.firstOrNull()?.message?.content
                ?: return@ioSection Result.failure(RuntimeException("Empty response"))
            val text = content.trim()
            if (text.isEmpty()) {
                return@ioSection Result.failure(RuntimeException("Empty response"))
            }
            Result.success(text)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun chatJson(
        systemPrompt: String,
        userPrompt: String,
        apiKey: String,
        maxTokens: Int,
        temperature: Float = 0.2f,
        model: String,
        articleLink: String? = null,
        timeout: CloudLlmTimeout = CloudLlmTimeout.DEFAULT,
        taskLabel: String = "chat_json",
        retryCap: Int = 768,
    ): Result<String> = com.xmankevin.lightspot.util.perf.PerfTrace.ioSection("DeepSeekCloudEngine.chatJson") {
        try {
            val key = apiKey.takeIf { it.isNotBlank() }
                ?: return@ioSection Result.failure(
                    CloudCredentialMissingException.deepSeek(),
                )
            val traceId = currentJsonTaskTraceId()
            val articleLinkHash = hashArticleLink(articleLink)
            var currentMaxTokens = maxTokens.coerceAtLeast(1)
            for (attempt in 0..1) {
                val response = cloudChat(
                    authorization = "Bearer $key",
                    body = ChatRequest(
                        model = model,
                        messages = listOf(
                            ChatMessage(role = "system", content = systemPrompt),
                            ChatMessage(role = "user", content = userPrompt),
                        ),
                        temperature = temperature,
                        max_tokens = currentMaxTokens,
                        response_format = ResponseFormat.jsonObject(),
                    ),
                    timeout = timeout,
                )
                val choice = response.choices.firstOrNull()
                    ?: return@ioSection Result.failure(RuntimeException("Empty response"))
                val finishReason = choice.finish_reason
                val content = choice.message.content.trim()
                if (content.isBlank()) {
                    logJsonTaskFailure(
                        task = taskLabel,
                        traceId = traceId,
                        articleLinkHash = articleLinkHash,
                        model = model,
                        finishReason = finishReason,
                        responseLength = 0,
                        stage = "empty_content",
                        message = "empty response content",
                    )
                    if (shouldRetryJsonTaskForLength(finishReason, attempt)) {
                        currentMaxTokens = bumpJsonRetryMaxTokens(currentMaxTokens, retryCap = retryCap)
                        Log.i(
                            TAG_JSON_TASK,
                            buildJsonTaskLogLine(
                                task = taskLabel,
                                traceId = traceId,
                                articleLinkHash = articleLinkHash,
                                stage = "retry_length",
                                model = model,
                                finishReason = finishReason,
                                responseLength = content.length,
                                message = "next_max_tokens=$currentMaxTokens",
                            ),
                        )
                        continue
                    }
                    return@ioSection Result.failure(RuntimeException("Empty response"))
                }
                val jsonObj = parseCloudJsonObject(content)
                if (jsonObj != null) {
                    return@ioSection Result.success(content)
                }
                logJsonTaskFailure(
                    task = taskLabel,
                    traceId = traceId,
                    articleLinkHash = articleLinkHash,
                    model = model,
                    finishReason = finishReason,
                    responseLength = content.length,
                    stage = "json_parse",
                    message = "invalid json object",
                )
                if (shouldRetryJsonTaskForLength(finishReason, attempt)) {
                    currentMaxTokens = bumpJsonRetryMaxTokens(currentMaxTokens, retryCap = retryCap)
                    Log.i(
                        TAG_JSON_TASK,
                        buildJsonTaskLogLine(
                            task = taskLabel,
                            traceId = traceId,
                            articleLinkHash = articleLinkHash,
                            stage = "retry_length",
                            model = model,
                            finishReason = finishReason,
                            responseLength = content.length,
                            message = "next_max_tokens=$currentMaxTokens",
                        ),
                    )
                    continue
                }
                return@ioSection Result.failure(RuntimeException("云端 JSON 解析失败"))
            }
            Result.failure(RuntimeException("云端 JSON 解析失败"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** 云端 JSON 任务输出：原文不是对象时再剥 Markdown 代码围栏重试。 */
    private fun parseCloudJsonObject(raw: String): JsonObject? =
        parseJsonObjectOrNull(raw) ?: parseJsonObjectOrNull(
            raw.removePrefix("```json").removePrefix("```").removeSuffix("```").trim(),
        )

    suspend fun getBalance(apiKey: String): Result<BalanceResponse> = com.xmankevin.lightspot.util.perf.PerfTrace.ioSection("DeepSeekCloudEngine.getBalance") {
        try {
            val key = apiKey.takeIf { it.isNotBlank() }
                ?: return@ioSection Result.failure(RuntimeException("API Key 为空"))
            val response = deepSeekApi().getBalance("Bearer $key")
            Result.success(response)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
