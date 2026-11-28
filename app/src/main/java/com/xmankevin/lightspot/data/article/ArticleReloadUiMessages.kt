package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.remote.DeepSeekCallGuard
/** 文章页「重新加载」Toast 与离线判定（纯函数，便于单测）。 */
internal object ArticleReloadUiMessages {

    const val SUCCESS = "已重新加载"
    const val RETRY_HINT = "可再次点击「重新加载」重试"

    fun offlinePreflightToast(): String =
        "当前无网络连接，请连接网络后重试"

    /** 源站 AWS WAF 等反爬拦截全文抓取，仅保留 RSS 摘要。 */
    fun wafBlockedPartialToast(): String =
        "源站反爬拦截，仅显示摘要，无法拉取全文"

    /** 原页是客户端渲染空壳，浏览器渲染后仍没取到正文（与反爬拦截是两回事）。 */
    fun clientRenderUnavailableToast(): String =
        "原网页需要浏览器渲染，未能取到正文，仅显示摘要"

    fun emptyBlocksToast(networkReachable: Boolean): String = when {
        !networkReachable -> "重新加载失败：无法连接网络，$RETRY_HINT"
        else -> "未能获取正文内容，$RETRY_HINT"
    }

    fun failureToast(error: Throwable?): String {
        val detail = when {
            error != null && isLikelyNetworkRelatedError(error) -> "无法连接网络"
            error?.message?.isNotBlank() == true -> error.message!!.trim()
            else -> "未知错误"
        }
        return "重新加载失败：$detail，$RETRY_HINT"
    }

    fun isLikelyNetworkRelatedError(error: Throwable): Boolean {
        var current: Throwable? = error
        while (current != null) {
            if (DeepSeekCallGuard.isTransientNetworkError(current)) return true
            current = current.cause
        }
        return false
    }
}
