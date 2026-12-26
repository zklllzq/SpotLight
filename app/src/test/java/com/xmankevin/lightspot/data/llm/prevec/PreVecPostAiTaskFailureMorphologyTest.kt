package com.xmankevin.lightspot.data.llm.prevec

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.hasText
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 收藏 / 翻译结束后增强预向量化：先把端侧与云端失败形态分开锁住。
 * 这些断言描述的是代码时序与等待口径，不把推断写成已证实根因。
 */
class PreVecPostAiTaskFailureMorphologyTest {

    @Test
    fun onDeviceFavorite_consumeAndEnhanceTriggerHappenAfterQueueReturns() {
        val coordinator = SourceGuard.read("data/insight/favorite/FavoriteSummaryCoordinator.kt")
        val consume = KotlinAst.functionTail(coordinator, "runSilentAutoSummaryIfNeeded")
        assertTrue(
            "端侧收藏须先等队列返回再 consume，增强登记不在 worker 内",
            consume.hasCode("runWithTaskId") && consume.hasCode("consumeFavoriteResult"),
        )
        val trigger = KotlinAst.functionTail(
            SourceGuard.read("data/llm/prevec/PreVecScheduler.kt"),
            "triggerAfterFavoriteSummary",
        )
        assertTrue(trigger.hasCode("scheduleForItems"))
        assertTrue(
            "收藏增强登记之后必须再续跑一次，避免队列结束续跑早于摘要落库",
            trigger.hasCode("resumePendingPreVectorizationAfterBlockingWork") ||
                trigger.hasCode("notifyInferenceWorkStateChanged"),
        )
    }

    @Test
    fun cloudFavorite_usesCloudQueue_notOnDeviceQueue() {
        val runner = SourceGuard.read("data/llm/favoritesummary/FavoriteSummaryRunner.kt")
        assertTrue(runner.hasCode("reportCloudTask"))
        val coordinator = SourceGuard.read("data/insight/favorite/FavoriteSummaryCoordinator.kt")
        val body = KotlinAst.functionTail(coordinator, "runSilentAutoSummaryIfNeeded")
        assertTrue(body.hasCode("consumeFavoriteResult(generateOne"))
        assertTrue(
            "云端收藏结束后续跑不得把云端排队当成端侧占用",
            SourceGuard.read("data/llm/InferenceTaskCoordinator.kt").hasCode("isCloudLikeBackend"),
        )
    }

    @Test
    fun onDeviceTranslation_finalizeAndTriggerStayInsideQueueWorker() {
        val coordinator = SourceGuard.read("data/llm/translate/TranslationCoordinator.kt")
        val translate = KotlinAst.functionTail(coordinator, "translateArticle")
        assertTrue(
            "端侧翻译须在队列 worker 内 finalize，译文落库早于队列结束续跑",
            translate.hasCode("onDeviceTaskQueue.run") && translate.hasCode("runAndFinalize"),
        )
        val finalize = KotlinAst.functionTail(coordinator, "finalizeTranslation")
        assertTrue(finalize.hasCode("saveTranslationCache"))
        assertTrue(finalize.hasCode("onTranslationSuccess"))
    }

    @Test
    fun cloudTranslation_finalizeHappensAfterCloudTaskReturns_soTriggerMustResumeAgain() {
        val coordinator = SourceGuard.read("data/llm/translate/TranslationCoordinator.kt")
        val translate = KotlinAst.functionTail(coordinator, "translateArticle")
        assertTrue(
            "云端翻译走 runAndFinalize，不进端侧队列",
            translate.hasCode("runAndFinalize") &&
                translate.hasCode("translateToSystemLanguageWithPlaceholders"),
        )
        assertTrue(
            "云端翻译 runner 走云端队列",
            SourceGuard.read("data/llm/translate/TranslationRunner.kt").hasCode("reportCloudTask"),
        )
        val trigger = KotlinAst.functionTail(
            SourceGuard.read("data/llm/prevec/PreVecScheduler.kt"),
            "triggerIncremental",
        )
        assertTrue(trigger.hasCode("scheduleForItems"))
        assertTrue(
            "云端翻译的队列结束续跑可能早于译文落库，triggerIncremental 之后必须再续跑",
            trigger.hasCode("resumePendingPreVectorizationAfterBlockingWork") ||
                trigger.hasCode("notifyInferenceWorkStateChanged"),
        )
    }

    @Test
    fun sameTierIdleWait_usesPolicyTimeout_notHundredMsShortcut() {
        val request = SourceGuard.read("data/llm/prevec/PreVecSchedulerRequest.kt")
        val requestFn = KotlinAst.functionTail(request, "requestPreVectorizationExecution")
        assertTrue(requestFn.hasCode("shouldWaitForGenerationIdleBeforeEmbedding"))
        assertTrue(
            "同档空闲等待须走既有策略超时，不得只等 100ms 就让路",
            requestFn.hasCode("GENERATION_IDLE_WAIT_MS"),
        )
        assertFalse(requestFn.hasCode("timeoutMs = 100L"))

        val load = SourceGuard.read("data/llm/engine/LlmEmbeddingLoad.kt")
        val loadFn = KotlinAst.functionTail(load, "ensureEmbeddingLoadedForPreVectorization")
        assertTrue(loadFn.hasCode("shouldWaitForGenerationIdleBeforeEmbedding"))
        assertTrue(
            "Embedding 加载的同档空闲等待须与策略超时一致",
            loadFn.hasCode("GENERATION_IDLE_WAIT_MS"),
        )
        assertFalse(loadFn.hasCode("waitForGenerationIdle(100L)"))
    }

    @Test
    fun retryableFailedEnhancement_retriesWithoutWaitingIdleTimeout() {
        val loopFile = KotlinAst.parseMain("data/llm/prevec/PreVecSchedulerLoop.kt")
        val loopFn = KotlinAst.function(loopFile, "scheduleMainLoop")
        val calls = KotlinAst.collect<org.jetbrains.kotlin.psi.KtCallExpression>(loopFn)
            .mapNotNull { it.calleeExpression?.text }
        val enhancementAt = calls.indexOfLast { it == "runLaneToCompletion" }
        val idleAt = calls.indexOfLast { it == "awaitIdleForIncrementalWork" }
        assertTrue("主循环须跑增强车道", enhancementAt >= 0)
        assertTrue("主循环须进入空闲等待", idleAt > enhancementAt)
        val between = calls.subList(enhancementAt + 1, idleAt)
        assertTrue(
            "增强车道可重试 Failed 后须立刻再判一次续跑，不得只靠 60 秒空闲超时：$between",
            between.contains("maybeRetryDeferPausedLanes") ||
                between.contains("wakeIncrementalPreVectorization"),
        )
    }

    @Test
    fun laneWithoutProgress_waitsCooldownInsteadOfSpinning() {
        val loop = KotlinAst.functionTail(
            SourceGuard.read("data/llm/prevec/PreVecSchedulerLoop.kt"),
            "scheduleMainLoop",
        )
        assertTrue(
            "只有本轮真有条目做完才立刻续跑",
            loop.hasCode("if (enhancementLeft < enhancementPending) { wakeIncrementalPreVectorization() } else { delay(noProgressRecheckMs()) }"),
        )
        assertTrue(loop.hasCode("(afterStandard?.unvectorizedCount ?: 0) >= snapshot.unvectorizedCount"))
    }

    @Test
    fun contentionAndYield_stillGoThroughExistingPolicyAndBlockers() {
        val request = SourceGuard.read("data/llm/prevec/PreVecSchedulerRequest.kt")
        assertTrue(request.hasCode("NativeInferenceContentionPolicy.shouldWaitForGenerationIdleBeforeEmbedding"))
        assertTrue(request.hasCode("PreVecWorkBlockers.shouldYieldPreVectorizationToOnDeviceLlmQueue"))
        val blockers = SourceGuard.read("data/llm/prevec/PreVecWorkBlockers.kt")
        assertTrue(blockers.hasCode("NativeInferenceContentionPolicy.shouldPreVectorizationYieldToOnDeviceWork"))
        assertFalse(blockers.hasCode("embeddingTouchesNpu"))
        val resume = SourceGuard.read("data/llm/orchestration/DeferredBackgroundWorkResume.kt")
        assertTrue(resume.hasCode("PreVecWorkBlockers.isBlockedByOnDeviceWork"))
        assertTrue(resume.hasCode("resumePendingPreVectorizationAfterBlockingWork"))
        val onDevice = SourceGuard.read("data/llm/OnDeviceTaskQueue.kt")
        val cloud = SourceGuard.read("data/llm/cloud/CloudTaskQueue.kt")
        assertTrue(onDevice.hasText("on-device-queue-task-end"))
        assertTrue(cloud.hasText("cloud-queue-task-end"))
    }

    @Test
    fun onlyPreVectorizationCopy_stillSaysPreVectorization() {
        val keepAlive = SourceGuard.read("data/llm/prevec/PreVecKeepAliveCoordinator.kt")
        val live = SourceGuard.read("service/InferenceLiveUpdateNotification.kt")
        assertTrue(keepAlive.hasText("预向量化") || keepAlive.hasText("后台预向量化中⋯"))
        assertTrue(live.hasText("预向量化"))
    }
}
