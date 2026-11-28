package com.xmankevin.lightspot.data.article.autocache

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleAutoCachePeriodicPolicyTest {

    @Test
    fun `应用在前台时应执行周期触发`() {
        assertTrue(ArticleAutoCacheRuntimeScheduler.shouldRunPeriodicInCurrentState(isInForeground = true))
    }

    /**
     * 后台不再跑 periodic 预缓存：后台持续 CPU/GPU 占用会导致发热，
     * 补齐改由用户下次回到前台触发（见 [ArticleAutoCacheRuntimeScheduler.shouldRunPeriodicInCurrentState]）。
     */
    @Test
    fun `应用在后台时不应执行周期触发`() {
        assertFalse(ArticleAutoCacheRuntimeScheduler.shouldRunPeriodicInCurrentState(isInForeground = false))
    }

    @Test
    fun `前台触发在页面交互活跃期应追加保护延迟`() {
        val delayMs = ArticleAutoCacheRuntimeScheduler.computeForegroundTriggerDelayMs(
            isFirstForegroundInProcess = false,
            appInteractiveAgeMs = 2_000L
        )
        assertEquals(6_500L, delayMs)
    }

    @Test
    fun `前台触发在稳定期应使用基础延迟`() {
        val delayMs = ArticleAutoCacheRuntimeScheduler.computeForegroundTriggerDelayMs(
            isFirstForegroundInProcess = false,
            appInteractiveAgeMs = 20_000L
        )
        assertEquals(2_500L, delayMs)
    }

    @Test
    fun `冷启动首次前台预缓存须让开第一次划动`() {
        val delayMs = ArticleAutoCacheRuntimeScheduler.computeForegroundTriggerDelayMs(
            isFirstForegroundInProcess = true,
            appInteractiveAgeMs = 0L,
        )
        assertEquals(8_000L, delayMs)
    }
}

