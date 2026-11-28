package com.xmankevin.lightspot.data.remote
import com.xmankevin.lightspot.data.prefs.DeepSeekDataStore
import com.xmankevin.lightspot.data.remote.BalanceResponse
import java.net.SocketTimeoutException

/**
 * 统一 DeepSeek 调用守卫：余额校验、网络超时/额度失败分类，
 * 并将余额校验结果同步到 DeepSeek 设置页的余额缓存。
 */
object DeepSeekCallGuard {

    /** 余额校验结果：可继续调用 / 额度不足 / 接口错误 */
    sealed class BalanceCheckResult {
        object CanProceed : BalanceCheckResult()
        object Insufficient : BalanceCheckResult()
        data class ApiError(val throwable: Throwable) : BalanceCheckResult()
    }

    /**
     * 校验余额并同步到设置页缓存。
     * - 成功且额度充足：同步格式化结果到 [deepSeekDataStore]，返回 [BalanceCheckResult.CanProceed]
     * - 成功但额度不足：同步格式化结果到 [deepSeekDataStore]，返回 [BalanceCheckResult.Insufficient]
     * - 接口失败：返回 [BalanceCheckResult.ApiError]
     */
    suspend fun checkBalanceAndSync(
        deepSeekDataStore: DeepSeekDataStore
    ): BalanceCheckResult {
        val key = deepSeekDataStore.getEffectiveApiKey().takeIf { it.isNotBlank() }
            ?: return BalanceCheckResult.CanProceed
        val result = com.xmankevin.lightspot.data.llm.DeepSeekCloudEngine.getBalance(key)
        return result.fold(
            onSuccess = { resp ->
                val formatted = formatBalanceResponse(resp)
                if (formatted.isNotBlank()) {
                    deepSeekDataStore.setBalanceCache(formatted)
                }
                when {
                    resp.is_available == false -> BalanceCheckResult.Insufficient
                    resp.balance_infos.isNullOrEmpty() -> BalanceCheckResult.CanProceed
                    else -> {
                        val allZero = resp.balance_infos.all { info ->
                            val t = info.total_balance?.trim() ?: ""
                            t.isEmpty() || t == "0" || t == "0.0" || t == "0.00"
                        }
                        if (allZero) BalanceCheckResult.Insufficient else BalanceCheckResult.CanProceed
                    }
                }
            },
            onFailure = { e -> BalanceCheckResult.ApiError(e) }
        )
    }

    /** 格式化为设置页展示文案，与设置页「余额查询」一致 */
    fun formatBalanceResponse(resp: BalanceResponse): String {
        val infoMap = resp.balance_infos
            ?.associate { (it.currency ?: "").uppercase() to (it.total_balance ?: "0") }
            ?: emptyMap()
        val cny = infoMap["CNY"] ?: "0"
        val usd = infoMap["USD"] ?: "0"
        return "CNY：$cny、USD：$usd"
    }

    fun isTimeoutFailure(e: Throwable): Boolean {
        var cause: Throwable? = e
        while (cause != null) {
            if (cause is SocketTimeoutException) return true
            if (cause.message?.lowercase()?.contains("timeout") == true) return true
            cause = cause.cause
        }
        return false
    }

    fun isTransientNetworkError(e: Throwable): Boolean {
        return when (e) {
            is java.net.SocketTimeoutException,
            is java.net.ConnectException,
            is java.net.UnknownHostException,
            is java.io.EOFException,
            is java.io.InterruptedIOException -> true
            is java.net.SocketException -> true
            else -> {
                val m = e.message?.lowercase().orEmpty()
                m.contains("reset") || m.contains("timeout") ||
                    m.contains("broken pipe") || m.contains("unexpected end of stream") ||
                    m.contains("software caused connection abort") || m.contains("connection closed")
            }
        }
    }

    fun isQuotaFailure(e: Throwable): Boolean {
        val msg = (e.message ?: "") + (e.cause?.message ?: "")
        val lower = msg.lowercase()
        return lower.contains("402") || lower.contains("insufficient") || lower.contains("balance") ||
            lower.contains("额度") || lower.contains("余额") || lower.contains("quota")
    }

    /** 将接口失败映射为对用户的 Toast 文案（超时 / 额度 / 其他返回 null 由调用方决定） */
    fun failureToUserMessage(e: Throwable): String? = when {
        isTimeoutFailure(e) -> "当前网络不佳，请稍后尝试"
        isQuotaFailure(e) -> "API 额度已用完，请充值"
        else -> null
    }
}
