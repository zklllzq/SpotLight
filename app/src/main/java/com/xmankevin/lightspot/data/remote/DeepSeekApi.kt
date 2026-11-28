package com.xmankevin.lightspot.data.remote

import kotlinx.serialization.Serializable

import com.xmankevin.lightspot.BuildConfig
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST

interface DeepSeekApi {
    @POST("v1/chat/completions")
    suspend fun chat(
        @Header("Authorization") authorization: String,
        @Body body: ChatRequest,
    ): ChatResponse

    @GET("user/balance")
    suspend fun getBalance(@Header("Authorization") authorization: String): BalanceResponse
}

@Serializable
data class BalanceResponse(
    val is_available: Boolean? = null,
    val balance_infos: List<BalanceInfo>? = null,
)

@Serializable
data class BalanceInfo(
    val currency: String? = null,
    val total_balance: String? = null,
    val granted_balance: String? = null,
    val topped_up_balance: String? = null,
)

/**
 * DeepSeek Chat Completions 请求体；[model] **必须**显式传入（V4 Pro/Flash），
 * 项目内统一来源见 [DeepSeekModel]。旧 `deepseek-chat` 已停用，禁止在新代码中使用。
 */
@Serializable
data class ChatRequest(
    val model: String,
    val messages: List<ChatMessage>,
    val temperature: Float = 0.6f,
    val max_tokens: Int = 1024,
    val thinking: ThinkingConfig = ThinkingConfig.disabled(),
    val response_format: ResponseFormat? = null,
)

@Serializable
data class ThinkingConfig(
    val type: String,
) {
    companion object {
        fun disabled(): ThinkingConfig = ThinkingConfig(type = "disabled")
        fun enabled(): ThinkingConfig = ThinkingConfig(type = "enabled")
    }
}

@Serializable
data class ResponseFormat(
    val type: String,
) {
    companion object {
        fun jsonObject(): ResponseFormat = ResponseFormat(type = "json_object")
        fun text(): ResponseFormat = ResponseFormat(type = "text")
    }
}

@Serializable
data class ChatMessage(
    val role: String,
    val content: String,
)

@Serializable
data class ChatUsage(
    val prompt_tokens: Int? = null,
    val completion_tokens: Int? = null,
    val total_tokens: Int? = null,
)

@Serializable
data class ChatResponse(
    val choices: List<Choice>,
    val usage: ChatUsage? = null,
)

@Serializable
data class Choice(
    val message: ChatMessage,
    val finish_reason: String? = null,
)
