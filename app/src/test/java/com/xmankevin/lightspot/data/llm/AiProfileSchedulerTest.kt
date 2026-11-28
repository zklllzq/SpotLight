package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.insight.profile.AiProfileRefreshTrigger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

import com.xmankevin.lightspot.data.llm.aiprofile.AiProfileScheduler
/** 调试变体下失败封顶会走 `Log.w`；本机 JVM 的 android.util.Log 是桩，须在 Robolectric 下跑。 */
@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalCoroutinesApi::class)
class AiProfileSchedulerTest {

    private fun testForegroundTaskExecutor(): ForegroundTaskExecutor =
        ForegroundTaskExecutor(InferenceTaskCoordinator(historyStore = null))

    @Test
    fun debounce_mergesTwoTriggersIntoSingleRun() = runTest {
        val triggers = mutableListOf<AiProfileRefreshTrigger>()
        val scheduler = AiProfileScheduler(
            foregroundTaskExecutor = testForegroundTaskExecutor(),
            runnerFactory = { error("unused in test") },
            debounceMs = 30_000L,
            scopeProvider = { this },
            isProfileCapabilityDisabledSync = { false },
            canStartRunCheck = { true },
            testExecuteRun = { trigger ->
                triggers += trigger
                true
            },
        )
        scheduler.enqueueAiProfileRefresh(AiProfileRefreshTrigger.IncrementalAfterClassification)
        scheduler.enqueueAiProfileRefresh(AiProfileRefreshTrigger.IncrementalNiConsolidation)
        advanceTimeBy(30_000L)
        advanceUntilIdle()
        assertEquals(1, triggers.size)
        assertEquals(AiProfileRefreshTrigger.IncrementalFollowAndNi, triggers.single())
    }

    @Test
    fun manualRefresh_skipsDebounceAndRunsImmediately() = runTest {
        val triggers = mutableListOf<AiProfileRefreshTrigger>()
        val scheduler = AiProfileScheduler(
            foregroundTaskExecutor = testForegroundTaskExecutor(),
            runnerFactory = { error("unused in test") },
            debounceMs = 30_000L,
            scopeProvider = { this },
            isProfileCapabilityDisabledSync = { false },
            canStartRunCheck = { true },
            testExecuteRun = { trigger ->
                triggers += trigger
                true
            },
        )
        scheduler.enqueueManualProfileRefresh()
        advanceUntilIdle()
        assertEquals(listOf(AiProfileRefreshTrigger.ManualRefresh), triggers)
    }

    @Test
    fun failedRun_requeuesPendingChanges() = runTest {
        var attempts = 0
        val scheduler = AiProfileScheduler(
            foregroundTaskExecutor = testForegroundTaskExecutor(),
            runnerFactory = { error("unused in test") },
            debounceMs = 100L,
            scopeProvider = { this },
            isProfileCapabilityDisabledSync = { false },
            canStartRunCheck = { true },
            testExecuteRun = {
                attempts++
                false
            },
        )
        scheduler.enqueueAiProfileRefresh(AiProfileRefreshTrigger.IncrementalAfterClassification)
        advanceTimeBy(100L)
        advanceUntilIdle()
        assertEquals(1, attempts)
        scheduler.enqueueAiProfileRefresh(AiProfileRefreshTrigger.IncrementalFavoriteRemoval)
        advanceTimeBy(100L)
        advanceUntilIdle()
        assertTrue(attempts >= 2)
    }

    @Test
    fun resumePendingIfAny_afterCapabilityReenabled_flushesRetainedPending() = runTest {
        var disabled = true
        val triggers = mutableListOf<AiProfileRefreshTrigger>()
        val scheduler = AiProfileScheduler(
            foregroundTaskExecutor = testForegroundTaskExecutor(),
            runnerFactory = { error("unused in test") },
            debounceMs = 30_000L,
            scopeProvider = { this },
            isProfileCapabilityDisabledSync = { disabled },
            canStartRunCheck = { true },
            testExecuteRun = { trigger ->
                triggers += trigger
                true
            },
        )
        scheduler.enqueueAiProfileRefresh(AiProfileRefreshTrigger.IncrementalAfterClassification)
        advanceUntilIdle()
        assertTrue(triggers.isEmpty())
        disabled = false
        scheduler.resumePendingIfAny()
        advanceTimeBy(30_000L)
        advanceUntilIdle()
        assertEquals(listOf(AiProfileRefreshTrigger.IncrementalAfterClassification), triggers)
    }

    @Test
    fun cancelRunningFromCleanup_stopsInFlightRunAndDiscardsDeferred() = runTest {
        val triggers = mutableListOf<AiProfileRefreshTrigger>()
        val enteredRun = CompletableDeferred<Unit>()
        val scheduler = AiProfileScheduler(
            foregroundTaskExecutor = testForegroundTaskExecutor(),
            runnerFactory = { error("unused in test") },
            debounceMs = 100L,
            scopeProvider = { this },
            isProfileCapabilityDisabledSync = { false },
            canStartRunCheck = { true },
            testExecuteRun = { trigger ->
                triggers += trigger
                enteredRun.complete(Unit)
                awaitCancellation()
                false
            },
        )
        scheduler.enqueueManualProfileRefresh()
        enteredRun.await()
        scheduler.enqueueAiProfileRefresh(AiProfileRefreshTrigger.IncrementalNiConsolidation)
        scheduler.cancelRunningFromCleanup()
        advanceUntilIdle()
        assertEquals(1, triggers.size)
        assertEquals(AiProfileRefreshTrigger.ManualRefresh, triggers.single())
    }

    @Test
    fun changesDuringRun_mergedIntoNextDebounceRun_notImmediateCatchUp() = runTest {
        val triggers = mutableListOf<AiProfileRefreshTrigger>()
        val enteredRun = CompletableDeferred<Unit>()
        val releaseFirstRun = CompletableDeferred<Unit>()
        val scheduler = AiProfileScheduler(
            foregroundTaskExecutor = testForegroundTaskExecutor(),
            runnerFactory = { error("unused in test") },
            debounceMs = 100L,
            scopeProvider = { this },
            isProfileCapabilityDisabledSync = { false },
            canStartRunCheck = { true },
            testExecuteRun = { trigger ->
                triggers += trigger
                if (triggers.size == 1) {
                    enteredRun.complete(Unit)
                    releaseFirstRun.await()
                }
                true
            },
        )
        scheduler.enqueueManualProfileRefresh()
        enteredRun.await()
        scheduler.enqueueAiProfileRefresh(AiProfileRefreshTrigger.IncrementalNiConsolidation)
        releaseFirstRun.complete(Unit)
        runCurrent()
        // 运行期间到达的变更不再立即补跑，须等统一防抖窗口
        assertEquals(1, triggers.size)
        advanceTimeBy(100L)
        advanceUntilIdle()
        assertEquals(2, triggers.size)
        assertEquals(AiProfileRefreshTrigger.ManualRefresh, triggers[0])
        assertEquals(AiProfileRefreshTrigger.IncrementalNiConsolidation, triggers[1])
    }

    @Test
    fun readingFactsCatchUp_skippedWhenAlreadySyncedAfterFirstRun() = runTest {
        val triggers = mutableListOf<AiProfileRefreshTrigger>()
        val enteredRun = CompletableDeferred<Unit>()
        val releaseFirstRun = CompletableDeferred<Unit>()
        val scheduler = AiProfileScheduler(
            foregroundTaskExecutor = testForegroundTaskExecutor(),
            runnerFactory = { error("unused in test") },
            debounceMs = 100L,
            scopeProvider = { this },
            isProfileCapabilityDisabledSync = { false },
            canStartRunCheck = { true },
            testExecuteRun = { trigger ->
                triggers += trigger
                if (triggers.size == 1) {
                    enteredRun.complete(Unit)
                    releaseFirstRun.await()
                }
                true
            },
            testShouldSkipProfileRefresh = { trigger ->
                trigger == AiProfileRefreshTrigger.IncrementalReadingFacts && triggers.isNotEmpty()
            },
        )
        scheduler.enqueueManualProfileRefresh()
        enteredRun.await()
        scheduler.enqueueAiProfileRefreshInternalForTest(
            AiProfileRefreshTrigger.IncrementalReadingFacts,
        )
        releaseFirstRun.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, triggers.size)
        assertEquals(AiProfileRefreshTrigger.ManualRefresh, triggers.single())
    }

    @Test
    fun incrementalReadingFacts_debounceSkipsWhenSyncedBeforeFlush() = runTest {
        val triggers = mutableListOf<AiProfileRefreshTrigger>()
        val scheduler = AiProfileScheduler(
            foregroundTaskExecutor = testForegroundTaskExecutor(),
            runnerFactory = { error("unused in test") },
            debounceMs = 100L,
            scopeProvider = { this },
            isProfileCapabilityDisabledSync = { false },
            canStartRunCheck = { true },
            testExecuteRun = { trigger ->
                triggers += trigger
                true
            },
            testShouldSkipProfileRefresh = { trigger ->
                trigger == AiProfileRefreshTrigger.IncrementalReadingFacts
            },
        )
        scheduler.enqueueAiProfileRefreshInternalForTest(
            AiProfileRefreshTrigger.IncrementalReadingFacts,
        )
        advanceTimeBy(100L)
        advanceUntilIdle()
        assertTrue(triggers.isEmpty())
    }

    @Test
    fun failedCatchUpRun_requeuesDeferredForLaterRetry() = runTest {
        val triggers = mutableListOf<AiProfileRefreshTrigger>()
        val enteredFirstRun = CompletableDeferred<Unit>()
        val releaseFirstRun = CompletableDeferred<Unit>()
        var attempts = 0
        val scheduler = AiProfileScheduler(
            foregroundTaskExecutor = testForegroundTaskExecutor(),
            runnerFactory = { error("unused in test") },
            debounceMs = 100L,
            scopeProvider = { this },
            isProfileCapabilityDisabledSync = { false },
            canStartRunCheck = { true },
            testExecuteRun = { trigger ->
                attempts++
                triggers += trigger
                when (attempts) {
                    1 -> {
                        enteredFirstRun.complete(Unit)
                        releaseFirstRun.await()
                        true
                    }
                    2 -> false
                    else -> true
                }
            },
        )
        scheduler.enqueueManualProfileRefresh()
        enteredFirstRun.await()
        scheduler.enqueueAiProfileRefresh(AiProfileRefreshTrigger.IncrementalNiConsolidation)
        releaseFirstRun.complete(Unit)
        advanceUntilIdle()
        assertEquals(2, attempts)
        scheduler.enqueueAiProfileRefresh(AiProfileRefreshTrigger.IncrementalFavoriteRemoval)
        advanceTimeBy(100L)
        advanceUntilIdle()
        assertTrue(attempts >= 3)
    }

    @Test
    fun consecutiveFailures_dropPendingAfterCap_noMoreResumeRetries() = runTest {
        var attempts = 0
        val scheduler = AiProfileScheduler(
            foregroundTaskExecutor = testForegroundTaskExecutor(),
            runnerFactory = { error("unused in test") },
            debounceMs = 100L,
            scopeProvider = { this },
            isProfileCapabilityDisabledSync = { false },
            canStartRunCheck = { true },
            testExecuteRun = {
                attempts++
                false
            },
        )
        scheduler.enqueueAiProfileRefresh(AiProfileRefreshTrigger.IncrementalAfterClassification)
        advanceTimeBy(100L)
        advanceUntilIdle()
        assertEquals(1, attempts)
        // 首次失败：pending 保留，resume 可再试一次
        scheduler.resumePendingIfAny()
        advanceTimeBy(100L)
        advanceUntilIdle()
        assertEquals(2, attempts)
        // 连续失败达上限：pending 已丢弃，后续 resume 不再重试（不再反复烧 token）
        scheduler.resumePendingIfAny()
        advanceTimeBy(100L)
        advanceUntilIdle()
        assertEquals(2, attempts)
    }
}
