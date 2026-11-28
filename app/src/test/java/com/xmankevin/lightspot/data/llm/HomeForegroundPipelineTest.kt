package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.orchestration.HomeForegroundPipeline
class HomeForegroundPipelineTest {

    private fun autoRunInputs(
        restoreFinished: Boolean = true,
        feedReady: Boolean = true,
        isRefreshing: Boolean = false,
        triageRunning: Boolean = false,
        runPending: Boolean = false,
        capabilityEnabled: Boolean = true,
        candidateKey: String = "a",
        lastAutoBumpKey: String? = null,
        candidatesEmpty: Boolean = false,
    ) = HomeForegroundPipeline.TriageAutoRunInputs(
        restoreFinished = restoreFinished,
        feedReady = feedReady,
        isRefreshing = isRefreshing,
        triageRunning = triageRunning,
        runPending = runPending,
        capabilityEnabled = capabilityEnabled,
        candidateKey = candidateKey,
        lastAutoBumpKey = lastAutoBumpKey,
        candidatesEmpty = candidatesEmpty,
    )

    private fun plan(inputs: HomeForegroundPipeline.TriageAutoRunInputs, suppressed: Boolean = false) =
        HomeForegroundPipeline.planTriageAutoRun(inputs, suppressed)

    @Test
    fun planTriageAutoRun_holdsOnEachGate() {
        val hold = HomeForegroundPipeline.TriageAutoRunPlan::Hold
        assertEquals(hold("capability-disabled"), plan(autoRunInputs(capabilityEnabled = false)))
        assertEquals(hold("auto-run-suppressed"), plan(autoRunInputs(), suppressed = true))
        assertEquals(hold("restore-pending"), plan(autoRunInputs(restoreFinished = false)))
        assertEquals(hold("feed-empty"), plan(autoRunInputs(feedReady = false)))
        assertEquals(hold("running"), plan(autoRunInputs(triageRunning = true, runPending = true)))
        assertEquals(hold("refreshing"), plan(autoRunInputs(isRefreshing = true)))
        assertEquals(hold("no-candidates"), plan(autoRunInputs(candidatesEmpty = true)))
        assertEquals(hold("already-enqueued"), plan(autoRunInputs(lastAutoBumpKey = "a")))
    }

    @Test
    fun planTriageAutoRun_resumesPendingEvenWithoutCandidates() {
        assertEquals(
            HomeForegroundPipeline.TriageAutoRunPlan.ResumePending,
            plan(autoRunInputs(runPending = true, candidatesEmpty = true, candidateKey = "", isRefreshing = true)),
        )
    }

    @Test
    fun planTriageAutoRun_runsNewCandidatesNotYetEnqueued() {
        assertEquals(
            HomeForegroundPipeline.TriageAutoRunPlan.RunNewCandidates,
            plan(autoRunInputs(candidateKey = "a\u0001b", lastAutoBumpKey = "a")),
        )
    }

    @Test
    fun evaluateTriageBump_timedRejectionsCarryRetryAfter() {
        val debounced = HomeForegroundPipeline.evaluateTriageBump(
            force = false,
            applyAutoCooldown = false,
            nowElapsedMs = 10_000L,
            lastBumpElapsedMs = 5_000L,
            lastAutoRunFinishedElapsedMs = 0L,
            triageCandidateKey = "a",
            lastAutoBumpKey = null,
        )
        assertEquals("debounce", debounced.rejectReason)
        assertEquals(HomeForegroundPipeline.TRIAGE_BUMP_DEBOUNCE_MS - 5_000L, debounced.retryAfterMs)
        val cooling = HomeForegroundPipeline.evaluateTriageBump(
            force = false,
            applyAutoCooldown = true,
            nowElapsedMs = 100_000L,
            lastBumpElapsedMs = 0L,
            lastAutoRunFinishedElapsedMs = 90_000L,
            triageCandidateKey = "a",
            lastAutoBumpKey = "a",
        )
        assertEquals("cooldown", cooling.rejectReason)
        assertEquals(HomeForegroundPipeline.TRIAGE_AUTO_COOLDOWN_AFTER_RUN_MS - 10_000L, cooling.retryAfterMs)
        val running = HomeForegroundPipeline.evaluateTriageBump(
            force = false,
            applyAutoCooldown = false,
            nowElapsedMs = 100_000L,
            lastBumpElapsedMs = 0L,
            lastAutoRunFinishedElapsedMs = 0L,
            triageCandidateKey = "a",
            lastAutoBumpKey = null,
            triageRunning = true,
        )
        assertEquals("running", running.rejectReason)
        assertEquals(null, running.retryAfterMs)
    }

    @Test
    fun evaluateTriageBump_blocksWhenAlreadyRunning() {
        val blocked = HomeForegroundPipeline.evaluateTriageBump(
            force = false,
            applyAutoCooldown = false,
            nowElapsedMs = 100_000L,
            lastBumpElapsedMs = 0L,
            lastAutoRunFinishedElapsedMs = 0L,
            triageCandidateKey = "a",
            lastAutoBumpKey = null,
            triageRunning = true,
        )
        assertFalse(blocked.shouldBump)
    }

    @Test
    fun evaluateTriageBump_forceBypassesRunningGate() {
        val allowed = HomeForegroundPipeline.evaluateTriageBump(
            force = true,
            applyAutoCooldown = false,
            nowElapsedMs = 100_000L,
            lastBumpElapsedMs = 0L,
            lastAutoRunFinishedElapsedMs = 0L,
            triageCandidateKey = "a",
            lastAutoBumpKey = null,
            triageRunning = true,
        )
        assertTrue(allowed.shouldBump)
    }

    @Test
    fun evaluateTriageBump_respectsDebounceAndCooldown() {
        val blocked = HomeForegroundPipeline.evaluateTriageBump(
            force = false,
            applyAutoCooldown = true,
            nowElapsedMs = 10_000L,
            lastBumpElapsedMs = 5_000L,
            lastAutoRunFinishedElapsedMs = 5_000L,
            triageCandidateKey = "a",
            lastAutoBumpKey = "a",
        )
        assertFalse(blocked.shouldBump)
    }

    @Test
    fun evaluateTriageBump_bypassesCooldownWhenCandidateKeyChanged() {
        val allowed = HomeForegroundPipeline.evaluateTriageBump(
            force = false,
            applyAutoCooldown = true,
            nowElapsedMs = 100_000L,
            lastBumpElapsedMs = 0L,
            lastAutoRunFinishedElapsedMs = 10_000L,
            triageCandidateKey = "a\u0001b",
            lastAutoBumpKey = "a",
        )
        assertTrue(allowed.shouldBump)
        assertTrue(allowed.bypassCooldownForNewCandidates)
    }

    @Test
    fun evaluateInsightSchedule_startsWorkerAfterTriageWhenCandidateKeyDrifted() {
        val decision = HomeForegroundPipeline.evaluateInsightSchedule(
            triageCandidateKey = "a\u0001b\u0001c",
            lastAutoBumpKey = "a\u0001b",
            triageRunning = false,
            triageCapabilityDisabled = false,
            triageBlockingWorker = false,
            insightWorkerActive = false,
            queueEmptyAfterMerge = false,
            shouldStartWorker = true,
            triageIdleSinceElapsedMs = 0L,
            nowElapsedMs = 5_000L,
        )
        assertFalse(decision.shouldWaitForTriage)
        assertTrue(decision.shouldRequestTriageBump)
        assertTrue(decision.shouldStartWorker)
    }

    @Test
    fun evaluateInsightSchedule_skipsMergeWhenWorkerActiveAndTriageBlocking() {
        val decision = HomeForegroundPipeline.evaluateInsightSchedule(
            triageCandidateKey = "a\u0001b",
            lastAutoBumpKey = "a",
            triageRunning = true,
            triageCapabilityDisabled = false,
            triageBlockingWorker = true,
            insightWorkerActive = true,
            queueEmptyAfterMerge = false,
            shouldStartWorker = true,
        )
        assertTrue(decision.shouldWaitForTriage)
        assertTrue(decision.shouldSkipQueueMerge)
        assertTrue(decision.shouldBumpBatchGeneration)
        assertTrue(decision.shouldPreemptInsightForIncomingTriage)
        assertFalse(decision.shouldStartWorker)
    }

    @Test
    fun evaluateInsightSchedule_preemptsLeaseWhenSkipMergeWithoutBump() {
        val decision = HomeForegroundPipeline.evaluateInsightSchedule(
            triageCandidateKey = "a",
            lastAutoBumpKey = "a",
            triageRunning = true,
            triageCapabilityDisabled = false,
            triageBlockingWorker = true,
            insightWorkerActive = true,
            queueEmptyAfterMerge = false,
            shouldStartWorker = true,
        )
        assertTrue(decision.shouldWaitForTriage)
        assertTrue(decision.shouldSkipQueueMerge)
        assertFalse(decision.shouldBumpBatchGeneration)
        assertTrue(decision.shouldPreemptInsightForIncomingTriage)
        assertFalse(decision.shouldStartWorker)
    }

    @Test
    fun evaluateInsightSchedule_doesNotPreemptWhenWorkerInactive() {
        val decision = HomeForegroundPipeline.evaluateInsightSchedule(
            triageCandidateKey = "a",
            lastAutoBumpKey = "a",
            triageRunning = true,
            triageCapabilityDisabled = false,
            triageBlockingWorker = true,
            insightWorkerActive = false,
            queueEmptyAfterMerge = false,
            shouldStartWorker = true,
        )
        assertTrue(decision.shouldWaitForTriage)
        assertFalse(decision.shouldSkipQueueMerge)
        assertFalse(decision.shouldPreemptInsightForIncomingTriage)
        assertFalse(decision.shouldStartWorker)
    }

    @Test
    fun shouldAllowInsightAfterTriageIdle_allowsAfter3sIdle() {
        assertTrue(
            HomeForegroundPipeline.shouldAllowInsightAfterTriageIdle(
                triageRunning = false,
                triageBlockingWorker = false,
                triageIdleSinceElapsedMs = 1_000L,
                nowElapsedMs = 4_000L,
                idleWindowMs = 3_000L,
            ),
        )
    }

    @Test
    fun shouldAllowInsightAfterTriageIdle_defersWithin3s() {
        assertFalse(
            HomeForegroundPipeline.shouldAllowInsightAfterTriageIdle(
                triageRunning = false,
                triageBlockingWorker = false,
                triageIdleSinceElapsedMs = 1_000L,
                nowElapsedMs = 3_500L,
                idleWindowMs = 3_000L,
            ),
        )
    }

    @Test
    fun shouldAllowInsightAfterTriageIdle_blocksWhenTriageRunning() {
        assertFalse(
            HomeForegroundPipeline.shouldAllowInsightAfterTriageIdle(
                triageRunning = true,
                triageBlockingWorker = false,
                triageIdleSinceElapsedMs = 1_000L,
                nowElapsedMs = 10_000L,
                idleWindowMs = 3_000L,
            ),
        )
    }

    @Test
    fun shouldAllowInsightAfterTriageIdle_blocksWhenTriageBlockingWorker() {
        assertFalse(
            HomeForegroundPipeline.shouldAllowInsightAfterTriageIdle(
                triageRunning = false,
                triageBlockingWorker = true,
                triageIdleSinceElapsedMs = 1_000L,
                nowElapsedMs = 10_000L,
                idleWindowMs = 3_000L,
            ),
        )
    }

    @Test
    fun shouldAllowInsightAfterTriageIdle_blocksWhenNeverIdle() {
        assertFalse(
            HomeForegroundPipeline.shouldAllowInsightAfterTriageIdle(
                triageRunning = false,
                triageBlockingWorker = false,
                triageIdleSinceElapsedMs = null,
                nowElapsedMs = 10_000L,
                idleWindowMs = 3_000L,
            ),
        )
    }
}
