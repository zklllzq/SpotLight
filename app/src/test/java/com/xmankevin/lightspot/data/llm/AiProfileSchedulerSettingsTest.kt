package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.insight.profile.AiProfileRefreshTrigger
import com.xmankevin.lightspot.data.prefs.AiProfileDailyCapTier
import com.xmankevin.lightspot.data.prefs.AiProfileDebounceTier
import com.xmankevin.lightspot.data.prefs.AiProfileSettingsSnapshot
import com.xmankevin.lightspot.data.prefs.shouldBlockAutoProfileRefreshForSettings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.aiprofile.AiProfileScheduler
@OptIn(ExperimentalCoroutinesApi::class)
class AiProfileSchedulerSettingsTest {

    private fun testForegroundTaskExecutor(): ForegroundTaskExecutor =
        ForegroundTaskExecutor(InferenceTaskCoordinator(historyStore = null))

    @Test
    fun capBlocksThirdAutoIncrementalWhenStandardCapIsThree() {
        assertTrue(
            shouldBlockAutoProfileRefreshForSettings(
                AiProfileRefreshTrigger.IncrementalAfterClassification,
                AiProfileSettingsSnapshot(
                    dailyCapTier = AiProfileDailyCapTier.STANDARD,
                    autoIncrementsToday = 3,
                ),
            ),
        )
    }

    @Test
    fun manualRefresh_neverBlockedByCapOrManualOnlyDebounce() {
        assertEquals(
            false,
            shouldBlockAutoProfileRefreshForSettings(
                AiProfileRefreshTrigger.ManualRefresh,
                AiProfileSettingsSnapshot(
                    debounceTier = AiProfileDebounceTier.MANUAL_ONLY,
                    dailyCapTier = AiProfileDailyCapTier.MINIMAL,
                    autoIncrementsToday = 99,
                ),
            ),
        )
    }

    @Test
    fun manualOnly_debounceSkipsAutoEnqueue() = runTest {
        val triggers = mutableListOf<AiProfileRefreshTrigger>()
        val scheduler = AiProfileScheduler(
            foregroundTaskExecutor = testForegroundTaskExecutor(),
            runnerFactory = { error("unused") },
            debounceMs = 0L,
            scopeProvider = { this },
            isProfileCapabilityDisabledSync = { false },
            canStartRunCheck = { true },
            testExecuteRun = { trigger ->
                triggers += trigger
                true
            },
            settingsProvider = {
                AiProfileSettingsSnapshot(debounceTier = AiProfileDebounceTier.MANUAL_ONLY)
            },
        )
        scheduler.enqueueAiProfileRefreshInternalForTest(
            AiProfileRefreshTrigger.IncrementalAfterClassification,
        )
        advanceUntilIdle()
        assertTrue(triggers.isEmpty())
    }

    @Test
    fun capReached_skipsAutoRunAndInvokesCallback() = runTest {
        val triggers = mutableListOf<AiProfileRefreshTrigger>()
        var capHits = 0
        val scheduler = AiProfileScheduler(
            foregroundTaskExecutor = testForegroundTaskExecutor(),
            runnerFactory = { error("unused") },
            debounceMs = 0L,
            scopeProvider = { this },
            isProfileCapabilityDisabledSync = { false },
            canStartRunCheck = { true },
            testExecuteRun = { trigger ->
                triggers += trigger
                true
            },
            settingsProvider = {
                AiProfileSettingsSnapshot(
                    dailyCapTier = AiProfileDailyCapTier.MINIMAL,
                    autoIncrementsToday = 1,
                )
            },
            onDailyCapReached = { capHits++ },
        )
        scheduler.enqueueAiProfileRefreshInternalForTest(
            AiProfileRefreshTrigger.IncrementalAfterClassification,
        )
        advanceUntilIdle()
        assertTrue(triggers.isEmpty())
        assertEquals(1, capHits)
    }

    @Test
    fun catchUpAfterRun_routesThroughDebounceAndRespectsDailyCap() = runTest {
        val triggers = mutableListOf<AiProfileRefreshTrigger>()
        val enteredRun = CompletableDeferred<Unit>()
        val releaseFirstRun = CompletableDeferred<Unit>()
        var capHits = 0
        val scheduler = AiProfileScheduler(
            foregroundTaskExecutor = testForegroundTaskExecutor(),
            runnerFactory = { error("unused") },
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
            settingsProvider = {
                AiProfileSettingsSnapshot(
                    dailyCapTier = AiProfileDailyCapTier.MINIMAL,
                    autoIncrementsToday = 1,
                )
            },
            onDailyCapReached = { capHits++ },
        )
        scheduler.enqueueManualProfileRefresh()
        enteredRun.await()
        scheduler.enqueueAiProfileRefreshInternalForTest(
            AiProfileRefreshTrigger.IncrementalNiConsolidation,
        )
        releaseFirstRun.complete(Unit)
        advanceUntilIdle()
        // 运行期间到达的增量不再绕过 cap 立即补跑：合回 pending 走防抖，被每日上限拦截
        assertEquals(listOf(AiProfileRefreshTrigger.ManualRefresh), triggers)
        assertEquals(1, capHits)
    }

    @Test
    fun immediateDebounce_runsWithoutThirtySecondWait() = runTest {
        val triggers = mutableListOf<AiProfileRefreshTrigger>()
        val scheduler = AiProfileScheduler(
            foregroundTaskExecutor = testForegroundTaskExecutor(),
            runnerFactory = { error("unused") },
            debounceMs = 30_000L,
            scopeProvider = { this },
            isProfileCapabilityDisabledSync = { false },
            canStartRunCheck = { true },
            testExecuteRun = { trigger ->
                triggers += trigger
                true
            },
            settingsProvider = {
                AiProfileSettingsSnapshot(debounceTier = AiProfileDebounceTier.IMMEDIATE)
            },
        )
        scheduler.enqueueAiProfileRefreshInternalForTest(
            AiProfileRefreshTrigger.IncrementalAfterClassification,
        )
        advanceTimeBy(0L)
        advanceUntilIdle()
        assertEquals(1, triggers.size)
    }
}
