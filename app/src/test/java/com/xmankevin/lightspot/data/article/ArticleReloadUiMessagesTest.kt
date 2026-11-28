package com.xmankevin.lightspot.data.article

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.UnknownHostException

class ArticleReloadUiMessagesTest {

    @Test
    fun offlinePreflightToast_mentionsNetwork() {
        assertTrue(ArticleReloadUiMessages.offlinePreflightToast().contains("无网络"))
    }

    @Test
    fun emptyBlocksToast_offlineIncludesRetryHint() {
        val toast = ArticleReloadUiMessages.emptyBlocksToast(networkReachable = false)
        assertTrue(toast.contains("无法连接网络"))
        assertTrue(toast.contains(ArticleReloadUiMessages.RETRY_HINT))
    }

    @Test
    fun emptyBlocksToast_onlineIncludesRetryHint() {
        val toast = ArticleReloadUiMessages.emptyBlocksToast(networkReachable = true)
        assertTrue(toast.contains("未能获取正文"))
        assertTrue(toast.contains(ArticleReloadUiMessages.RETRY_HINT))
    }

    @Test
    fun failureToast_networkErrorUsesFriendlyMessage() {
        val toast = ArticleReloadUiMessages.failureToast(UnknownHostException("host"))
        assertTrue(toast.contains("无法连接网络"))
        assertTrue(toast.contains(ArticleReloadUiMessages.RETRY_HINT))
    }

    @Test
    fun failureToast_genericErrorUsesMessage() {
        val toast = ArticleReloadUiMessages.failureToast(IllegalStateException("解析失败"))
        assertTrue(toast.contains("解析失败"))
    }

    @Test
    fun isLikelyNetworkRelatedError_walksCauseChain() {
        val wrapped = RuntimeException("wrap", UnknownHostException("x"))
        assertTrue(ArticleReloadUiMessages.isLikelyNetworkRelatedError(wrapped))
        assertFalse(ArticleReloadUiMessages.isLikelyNetworkRelatedError(IllegalStateException("x")))
    }

    @Test
    fun wafBlockedPartialToast_mentionsAntiBotAndSummary() {
        val toast = ArticleReloadUiMessages.wafBlockedPartialToast()
        assertTrue(toast.contains("反爬"))
        assertTrue(toast.contains("摘要"))
    }

    @Test
    fun clientRenderUnavailableToast_isNotAntiBotWording() {
        val toast = ArticleReloadUiMessages.clientRenderUnavailableToast()
        assertTrue(toast.contains("渲染"))
        assertTrue(toast.contains("摘要"))
        assertFalse(toast.contains("反爬"))
    }
}
