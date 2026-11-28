package com.xmankevin.lightspot.data.article.autocache

import org.junit.Assert.assertEquals
import org.junit.Test

class ArticleContentAutoCacheSchedulePolicyTest {

    @Test
    fun `首次运行不需要等待`() {
        val delayMs = ArticleContentAutoCache.nextScheduleDelayMs(
            nowMs = 200_000L,
            lastRunStartedAtMs = 0L,
            minIntervalMs = 90_000L
        )
        assertEquals(0L, delayMs)
    }

    @Test
    fun `未达到最小间隔应返回剩余等待时长`() {
        val delayMs = ArticleContentAutoCache.nextScheduleDelayMs(
            nowMs = 150_000L,
            lastRunStartedAtMs = 100_000L,
            minIntervalMs = 90_000L
        )
        assertEquals(40_000L, delayMs)
    }

    @Test
    fun `达到最小间隔后应立即运行`() {
        val delayMs = ArticleContentAutoCache.nextScheduleDelayMs(
            nowMs = 190_000L,
            lastRunStartedAtMs = 100_000L,
            minIntervalMs = 90_000L
        )
        assertEquals(0L, delayMs)
    }
}

