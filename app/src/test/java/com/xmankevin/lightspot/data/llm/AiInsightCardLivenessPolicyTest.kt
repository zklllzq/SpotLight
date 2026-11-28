package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.data.llm.orchestration.AiInsightCardLivenessPolicy
import com.xmankevin.lightspot.data.llm.orchestration.InsightCardLivenessAction
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 速览卡不得出现「排队中」却无人执行：要么拉起 worker，要么移除。 */
class AiInsightCardLivenessPolicyTest {

    private fun resolve(
        userStopped: Boolean = false,
        capabilityDisabled: Boolean = false,
        workerActive: Boolean = false,
        hasInsightCard: Boolean = true,
        waitingOnLivePredecessor: Boolean = false,
        handoffInFlightForOtherTrigger: Boolean = false,
        hasPending: Boolean = true,
        idleWorkerKicks: Int = 0,
        canDecideNoWork: Boolean = true,
    ) = AiInsightCardLivenessPolicy.resolve(
        userStopped = userStopped,
        capabilityDisabled = capabilityDisabled,
        workerActive = workerActive,
        hasInsightCard = hasInsightCard,
        waitingOnLivePredecessor = waitingOnLivePredecessor,
        handoffInFlightForOtherTrigger = handoffInFlightForOtherTrigger,
        hasPending = hasPending,
        idleWorkerKicks = idleWorkerKicks,
        canDecideNoWork = canDecideNoWork,
    )

    @Test
    fun queuedCardWithPendingAndNoWorker_kicksWorker() {
        assertEquals(InsightCardLivenessAction.KickWorker, resolve())
    }

    @Test
    fun queuedCardWithoutPending_isDismissed() {
        assertEquals(InsightCardLivenessAction.Dismiss, resolve(hasPending = false))
    }

    @Test
    fun legitimateWaits_areLeftAlone() {
        assertEquals(InsightCardLivenessAction.None, resolve(workerActive = true))
        assertEquals(InsightCardLivenessAction.None, resolve(hasInsightCard = false))
        assertEquals(InsightCardLivenessAction.None, resolve(waitingOnLivePredecessor = true))
        assertEquals(InsightCardLivenessAction.None, resolve(handoffInFlightForOtherTrigger = true))
        assertEquals(InsightCardLivenessAction.None, resolve(userStopped = true, workerActive = true))
    }

    /** 已停止 / 能力已关时 worker 不会再起：挂着的卡只能移除，不能停在「排队中」。 */
    @Test
    fun stoppedOrDisabled_cardWithoutWorkerIsDismissed() {
        assertEquals(InsightCardLivenessAction.Dismiss, resolve(userStopped = true))
        assertEquals(InsightCardLivenessAction.Dismiss, resolve(capabilityDisabled = true))
        assertEquals(InsightCardLivenessAction.Dismiss, resolve(userStopped = true, waitingOnLivePredecessor = true))
    }

    /** 调度、续跑、worker 退出之外的入口挂出的卡（首页直接挂卡等）也要有人盯：守护在调度器构造时启动。 */
    @Test
    fun orphanCardWatch_startsWithScheduler_andRunsEvenWhenStopped() {
        val scheduler = SourceGuard.read("data/llm/orchestration/AiInsightBatchScheduler.kt")
        assertTrue(KotlinAst.functionTail(scheduler, "resumeSchedule").hasCode("runLivenessSerialized(\"user-stopped/\$reason\", trigger)"))
        assertTrue(scheduler.hasCode("watchOrphanInsightCards()"))
        val cards = SourceGuard.read("data/llm/orchestration/AiInsightBatchSchedulerCards.kt")
        val watch = KotlinAst.functionTail(cards, "watchOrphanInsightCards")
        assertTrue(watch.hasCode("coordinator.queueState"))
        assertTrue(watch.hasCode("resumeSchedule(AiInsightScheduleTrigger.WorkerRecovery"))
        assertTrue(watch.hasCode("InferenceTaskCoordinator.traceTaskLog("))
    }

    /** 取消只停当前这一批：新一轮分流挂速览卡时清掉上一次的停止。 */
    @Test
    fun newTriageRound_clearsPreviousUserStop() {
        val actions = SourceGuard.read("ui/screens/HomeInboxActions.kt")
        val attach = KotlinAst.functionTail(actions, "attachInsightSlotAfterTriageEnqueued")
        val clear = attach.indexOf("clearUserStopFlag()")
        val enqueue = attach.indexOf("taskEnqueued(")
        assertTrue("须在挂卡之前清停止", clear in 0 until enqueue)
    }

    @Test
    fun repeatedIdleWorkerExits_stopKickingAndDismiss() {
        val max = AiInsightCardLivenessPolicy.MAX_IDLE_WORKER_KICKS
        assertEquals(InsightCardLivenessAction.KickWorker, resolve(idleWorkerKicks = max - 1))
        assertEquals(InsightCardLivenessAction.Dismiss, resolve(idleWorkerKicks = max))
    }

    @Test
    fun withoutHomeContextAndNoPending_doesNotGuess() {
        assertEquals(InsightCardLivenessAction.None, resolve(hasPending = false, canDecideNoWork = false))
    }

    /** 调度结束、续跑无资讯、worker 退出三个出口必须接活性检查，删掉任一处即回到「排队中无人执行」。 */
    @Test
    fun schedulerExitsAreWiredToLiveness() {
        val scheduler = SourceGuard.read("data/llm/orchestration/AiInsightBatchScheduler.kt")
        assertTrue(scheduler.hasCode("enforceInsightCardLiveness(\"schedule/\$reason\", trigger)"))
        assertTrue(scheduler.hasCode("runLivenessSerialized(\"resume-no-feed/\$reason\", trigger)"))
        assertTrue(scheduler.hasCode("runLivenessSerialized(\"worker-exit/\$reason\""))
        val cards = SourceGuard.read("data/llm/orchestration/AiInsightBatchSchedulerCards.kt")
        assertTrue(
            "等待分流的速览卡须声明前序 id，分流出队才会自动解除依赖",
            cards.hasCode("dependencyPredecessorTaskId = if (waitForTriage) triageAnchorId else null"),
        )
    }

    /** release 不进 logcat：拉起 / 移除必须写进该卡执行日志，才能在推理详情里看到。 */
    @Test
    fun livenessDecisionsAreWrittenToCardExecutionLog() {
        val cards = SourceGuard.read("data/llm/orchestration/AiInsightBatchSchedulerCards.kt")
        val body = cards.let { KotlinAst.functionTail(it, "enforceInsightCardLiveness") }
        assertTrue(body.hasCode("InferenceTaskCoordinator.traceTaskLog("))
        assertTrue("活性判定不得只打 logcat", !body.hasCode("Log.i(TAG") && !body.hasCode("Log.w(TAG"))
    }

    /**
     * 分流取消 / 重复运行 / 异常结束时兜底 handoff：只在未正式交接时走，
     * 且队列里仍有任何分流卡时不得交接（守「分流卡出队 → handoff」铁律）。
     */
    @Test
    fun triageEndWithoutHandoff_fallsBackAfterTriageLeavesQueue() {
        val run = SourceGuard.read("ui/screens/HomeViewModelInitTriageRun.kt")
        assertTrue(run.hasCode("insightHandedOff = shouldAdvanceAiInsightKey"))
        val finallyBlock = run.substringAfter("} finally {")
        assertTrue(finallyBlock.hasCode("if (!insightHandedOff && currentCoroutineContext().isActive)"))
        assertTrue(finallyBlock.hasCode("performFallbackTriageHandoff()"))

        val heaps = SourceGuard.read("ui/screens/HomeInboxHeaps.kt")
        val fallback = heaps.let { KotlinAst.functionTail(it, "performFallbackTriageHandoff") }
        val gate = fallback.indexOf("isInboxTriageBlockingAiInsightInQueue(")
        val sync = fallback.indexOf("syncSkipLinksFromBuckets(")
        val handoff = fallback.indexOf("handoffAfterInboxTriage(")
        assertTrue("须先确认分流卡已出队，再同步 skip，最后 handoff", gate in 0 until sync && sync < handoff)
        assertTrue("兜底路径不得推进 lastAutoBumpKey", !fallback.hasCode("lastAutoBumpKey"))
    }
}
