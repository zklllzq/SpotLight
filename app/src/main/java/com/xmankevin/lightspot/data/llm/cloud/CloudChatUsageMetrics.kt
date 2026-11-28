package com.xmankevin.lightspot.data.llm.cloud
import com.xmankevin.lightspot.data.remote.ChatUsage

/** 从 DeepSeek Chat `usage` 与 HTTP 流式耗时推导可落库的 token 指标。 */
internal object CloudChatUsageMetrics {

    data class Parsed(
        val totalTokens: Int,
        val tokensPerSec: Double?,
    )

    fun fromUsage(usage: ChatUsage, streamMs: Long): Parsed? {
        val total = resolveTotalTokens(usage) ?: return null
        val completion = usage.completion_tokens?.takeIf { it > 0 } ?: total
        val tps = if (streamMs > 0L) {
            val rate = completion / (streamMs / 1000.0)
            rate.takeIf { it.isFinite() && it > 0.0 }
        } else {
            null
        }
        return Parsed(totalTokens = total, tokensPerSec = tps)
    }

    fun resolveTotalTokens(usage: ChatUsage): Int? {
        usage.total_tokens?.takeIf { it > 0 }?.let { return it }
        val prompt = usage.prompt_tokens ?: 0
        val completion = usage.completion_tokens ?: 0
        val sum = prompt + completion
        return sum.takeIf { it > 0 }
    }
}
