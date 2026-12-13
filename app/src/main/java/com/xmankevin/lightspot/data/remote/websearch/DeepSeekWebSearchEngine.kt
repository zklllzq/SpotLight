package com.xmankevin.lightspot.data.remote.websearch

import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import com.xmankevin.lightspot.data.llm.DEEPSEEK_CLOUD_CALL_TIMEOUT_MS
import com.xmankevin.lightspot.data.llm.DeepSeekCloudEngine
import com.xmankevin.lightspot.data.prefs.DeepSeekDataStore
import com.xmankevin.lightspot.data.remote.DeepSeekCallGuard
import com.xmankevin.lightspot.util.perf.PerfTrace
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * DeepSeek Search / Fetch 公共入口。业务按需调用。
 * 密钥只走 [DeepSeekDataStore.getEffectiveApiKey]。
 * 成功或失败的 HTTP 调用结束后，用现有余额接口更新 [DeepSeekDataStore] 里的余额缓存。
 */
object DeepSeekWebSearchEngine {
    private const val SEARCH_URL = "https://api.deepseek.com/v1/tools/search"
    private const val FETCH_URL = "https://api.deepseek.com/v1/tools/fetch"
    private val jsonMedia = "application/json".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(DEEPSEEK_CLOUD_CALL_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(true)
        .build()

    suspend fun search(
        query: String,
        balanceStore: DeepSeekDataStore,
        count: Int = 8,
    ): Result<List<WebSearchResult>> = PerfTrace.asyncSection("DeepSeekWebSearchEngine.search") {
        val key = requireKey(balanceStore)
            ?: return@asyncSection Result.failure(IllegalStateException("API Key 为空"))
        val body = LightSpotJsonEngine.shared.encodeToString(
            SearchRequest.serializer(),
            SearchRequest(query = query, count = count, needContent = false),
        )
        val outcome = post(SEARCH_URL, key, body)
        refreshBalance(key, balanceStore)
        outcome.mapCatching(::decodeDeepSeekSearchResults)
    }

    suspend fun fetch(
        url: String,
        balanceStore: DeepSeekDataStore,
    ): Result<DeepSeekFetchedPage> = PerfTrace.asyncSection("DeepSeekWebSearchEngine.fetch") {
        val key = requireKey(balanceStore)
            ?: return@asyncSection Result.failure(IllegalStateException("API Key 为空"))
        val body = LightSpotJsonEngine.shared.encodeToString(
            FetchRequest.serializer(),
            FetchRequest(url = url),
        )
        val outcome = post(FETCH_URL, key, body)
        refreshBalance(key, balanceStore)
        outcome.mapCatching { raw ->
            val parsed = LightSpotJsonEngine.shared.decodeFromString(FetchResponse.serializer(), raw)
            DeepSeekFetchedPage(
                title = parsed.title.orEmpty(),
                content = parsed.content.orEmpty(),
            )
        }
    }

    private suspend fun requireKey(balanceStore: DeepSeekDataStore): String? =
        balanceStore.getEffectiveApiKey().takeIf { it.isNotBlank() }

    private suspend fun refreshBalance(apiKey: String, balanceStore: DeepSeekDataStore) {
        DeepSeekCloudEngine.getBalance(apiKey).onSuccess { resp ->
            val formatted = DeepSeekCallGuard.formatBalanceResponse(resp)
            if (formatted.isNotBlank()) {
                balanceStore.setBalanceCache(formatted)
            }
        }
    }

    private suspend fun post(url: String, apiKey: String, json: String): Result<String> = try {
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiKey")
            .post(json.toRequestBody(jsonMedia))
            .build()
        val raw = execute(request)
        Result.success(raw)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    private suspend fun execute(request: Request): String = suspendCancellableCoroutine { cont ->
        val call = client.newCall(request)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                response.use {
                    val text = it.body.string()
                    if (!cont.isActive) return
                    if (!it.isSuccessful) {
                        cont.resumeWithException(IOException("deepseek_http_${it.code}"))
                    } else {
                        cont.resume(text)
                    }
                }
            }
        })
    }

    @Serializable
    private data class SearchRequest(
        val query: String,
        val count: Int,
        @SerialName("need_content") val needContent: Boolean,
    )

    @Serializable
    private data class FetchRequest(
        val url: String,
    )

    @Serializable
    private data class FetchResponse(
        val title: String? = null,
        val content: String? = null,
    )
}

data class DeepSeekFetchedPage(
    val title: String,
    val content: String,
)

@Serializable
private data class SearchResponse(val results: List<SearchHit>? = null)

@Serializable
private data class SearchHit(
    val title: String? = null,
    val url: String? = null,
    val snippet: String? = null,
    val summary: String? = null,
    val date: String? = null,
)

internal fun decodeDeepSeekSearchResults(raw: String): List<WebSearchResult> {
    val parsed = LightSpotJsonEngine.shared.decodeFromString(SearchResponse.serializer(), raw)
    return parsed.results.orEmpty().map { item ->
        // 畸形日期只让该条回退到证据解析策略，不能让整批搜索失败。
        val publishedAt = try {
            item.date?.trim()?.also { OffsetDateTime.parse(it) }
        } catch (_: DateTimeParseException) {
            null
        }
        WebSearchResult(
            title = item.title.orEmpty(),
            url = item.url.orEmpty(),
            snippet = item.summary?.takeIf { it.isNotBlank() } ?: item.snippet.orEmpty(),
            publishedAt = publishedAt,
            shortSnippet = item.snippet.orEmpty(),
        )
    }
}
