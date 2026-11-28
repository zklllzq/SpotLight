package com.xmankevin.lightspot.data.article.autocache

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleAutoCacheTriggerPolicyTest {

    @Test
    fun `从未触发时应立即允许`() {
        assertTrue(ArticleAutoCacheRuntimeScheduler.shouldTriggerAt(nowMs = 10_000L, lastTriggeredAtMs = 0L, minIntervalMs = 60_000L))
    }

    @Test
    fun `未达到最小间隔不应触发`() {
        assertFalse(ArticleAutoCacheRuntimeScheduler.shouldTriggerAt(nowMs = 65_000L, lastTriggeredAtMs = 10_000L, minIntervalMs = 60_000L))
    }

    @Test
    fun `达到最小间隔应触发`() {
        assertTrue(ArticleAutoCacheRuntimeScheduler.shouldTriggerAt(nowMs = 70_000L, lastTriggeredAtMs = 10_000L, minIntervalMs = 60_000L))
    }
}
