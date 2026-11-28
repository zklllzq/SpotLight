package com.xmankevin.lightspot.data.article.autocache

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v14810 QA（release 真机）：自动缓存触发链路三处架构修复——
 * 1. 冷启动撞上 OEM 后台联网防火墙窗口（HANS，实测 ~1s）致 network_not_allowed 跳过且无补偿；
 * 2. 保活 overlay 摘除引起 27ms ON_STOP/ON_START 闪烁，误取消前台触发并误启动后台运行；
 * 3. triggerNow 持 triggerMutex 跑整轮（实测 2分51秒），阻塞期间所有后续触发。
 */
class ArticleAutoCacheLifecyclePolicyTest {

    private fun schedulerSrc(): String = (
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/data/article/autocache/ArticleAutoCacheRuntimeScheduler.kt")
            .takeIf { it.isFile }
            ?: SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/data/article/autocache/ArticleAutoCacheRuntimeScheduler.kt")
        ).readCode()

    private fun runLayerSrc(): String = (
        SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/data/article/autocache/ArticleContentAutoCache.kt")
            .takeIf { it.isFile }
            ?: SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/data/article/autocache/ArticleContentAutoCache.kt")
        ).readCode()

    @Test
    fun `network blocked retry only when foreground and under cap`() {
        assertTrue(
            ArticleContentAutoCache.shouldScheduleNetworkBlockedRetry(
                skippedReason = ArticleContentAutoCache.SKIPPED_NETWORK_NOT_ALLOWED,
                isForeground = true,
                consecutiveRetries = 0,
            ),
        )
        assertFalse(
            "后台不补偿（后台本就不跑预缓存）",
            ArticleContentAutoCache.shouldScheduleNetworkBlockedRetry(
                skippedReason = ArticleContentAutoCache.SKIPPED_NETWORK_NOT_ALLOWED,
                isForeground = false,
                consecutiveRetries = 0,
            ),
        )
        assertFalse(
            "连续补偿超上限须停，等下一个自然触发",
            ArticleContentAutoCache.shouldScheduleNetworkBlockedRetry(
                skippedReason = ArticleContentAutoCache.SKIPPED_NETWORK_NOT_ALLOWED,
                isForeground = true,
                consecutiveRetries = ArticleContentAutoCache.NETWORK_BLOCKED_MAX_RETRIES,
            ),
        )
        assertFalse(
            "非网络受限的跳过不补偿",
            ArticleContentAutoCache.shouldScheduleNetworkBlockedRetry(
                skippedReason = "mode_off",
                isForeground = true,
                consecutiveRetries = 0,
            ),
        )
    }

    @Test
    fun `background side effects are debounced and revoked on foreground`() {
        val src = schedulerSrc()
        val onBg = src.let { KotlinAst.functionTail(it, "onAppBackground") }
        assertTrue(
            "ON_STOP 须先去抖延迟再提交后台副作用（不得立即取消前台触发/启动后台运行）",
            onBg.hasCode("delay(BACKGROUND_STABLE_DEBOUNCE_MS)"),
        )
        assertTrue(
            "后台副作用须在去抖 job 内（backgroundCommitJob）",
            onBg.hasCode("backgroundCommitJob = rt.appScope.launch"),
        )
        val onFg = src.let { KotlinAst.functionTail(it, "onAppForeground") }
        assertTrue(
            "回到前台须撤销待提交的后台副作用",
            onFg.hasCode("backgroundCommitJob?.cancel()"),
        )
    }

    @Test
    fun `triggerNow delegates run to schedule queue without holding lock across run`() {
        val src = schedulerSrc()
        val trigger = src.substringAfter("fun triggerNow")
        assertTrue(
            "触发层只触发不运行：须走运行层 schedule 队列（合并 + 长运行不阻塞后续触发）",
            trigger.hasCode("ArticleContentAutoCache.schedule("),
        )
        assertFalse(
            "触发层不得再直接 runNow（持锁跑整轮会阻塞后续触发）",
            trigger.hasCode("runNow("),
        )
    }

    @Test
    fun `post run handling unified in run layer`() {
        val src = runLayerSrc()
        assertTrue(
            "AI 速览 ArticleBodyCached 重判须下沉运行层（两个入口行为一致）",
            src.hasCode("scheduleForArticleBodyCached"),
        )
        assertTrue(
            "网络受限补偿重试须在运行层统一收口",
            src.hasCode("shouldScheduleNetworkBlockedRetry"),
        )
    }
}
