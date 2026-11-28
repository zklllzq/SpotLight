package com.xmankevin.lightspot.data.llm.inboxtriage

import com.xmankevin.lightspot.test.guard.hasCode
import android.os.SystemClock
import android.util.Log
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.orchestration.HomeForegroundPipeline
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.InboxTriageDataStore
import com.xmankevin.lightspot.test.guard.SourceGuard
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class InboxTriageCoordinatorTest {

    @Test
    fun coordinator_livesInInboxTriagePackage_withoutUiImports() {
        val src = SourceGuard.read("data/llm/inboxtriage/InboxTriageCoordinator.kt")
        assertTrue(src.hasCode("package com.xmankevin.lightspot.data.llm.inboxtriage"))
        assertTrue(src.hasCode("fun bump("))
        assertTrue(src.hasCode("HomeForegroundPipeline.evaluateTriageBump("))
        assertFalse(src.hasCode("import com.xmankevin.lightspot.ui."))
        assertFalse(src.hasCode("InboxTriageUiState"))
        assertFalse(SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/screens/home/InboxTriageCoordinator.kt").isFile)
    }

    private val logs = mutableListOf<String>()

    @Before
    fun mockLog() {
        mockkStatic(Log::class)
        every { Log.i(any(), capture(logs)) } returns 0
    }

    @After
    fun unmockLog() {
        unmockkStatic(Log::class)
    }

    private fun coordinator(
        capabilityEnabled: Boolean = true,
        triageRunning: Boolean = false,
        routerDisabled: Boolean = false,
        lastAutoBumpKey: String? = null,
        claimed: MutableList<String> = mutableListOf(),
    ): InboxTriageCoordinator {
        val router = mockk<LlmTaskRouter>(relaxed = true)
        every { router.isCapabilityDisabledNow(AiCapability.HOME_INBOX_TRIAGE) } returns routerDisabled
        val store = mockk<InboxTriageDataStore>(relaxed = true)
        every { store.isAutoRunSuppressed() } returns false
        return InboxTriageCoordinator(
            router,
            store,
            CoroutineScope(SupervisorJob()),
            CoroutineExceptionHandler { _, _ -> },
            { capabilityEnabled },
            { triageRunning },
            { lastAutoBumpKey },
            { claimed += it },
        )
    }

    private fun newCandidates(key: String) = HomeForegroundPipeline.TriageAutoRunInputs(
        restoreFinished = true,
        feedReady = true,
        isRefreshing = false,
        triageRunning = false,
        runPending = false,
        capabilityEnabled = true,
        candidateKey = key,
        lastAutoBumpKey = null,
        candidatesEmpty = false,
    )

    @Test
    fun bump_force_runsWhenCapabilityOn() {
        mockkStatic(SystemClock::class)
        every { SystemClock.elapsedRealtime() } returns 100_000L
        try {
            assertTrue(coordinator().bump(force = true))
        } finally {
            unmockkStatic(SystemClock::class)
        }
    }

    @Test
    fun bump_skipsWhenCapabilityOff() {
        assertFalse(coordinator(capabilityEnabled = false).bump(force = true))
        assertTrue(logs.any { it.contains("bump rejected: reason=capability-disabled") })
    }

    @Test
    fun bump_skipsWhenRouterDisablesCapability() {
        assertFalse(coordinator(routerDisabled = true).bump(force = true))
    }

    @Test
    fun bump_doesNotClaimCandidateKey_runSideClaimsAfterEnqueue() {
        mockkStatic(SystemClock::class)
        every { SystemClock.elapsedRealtime() } returns 100_000L
        try {
            val claimed = mutableListOf<String>()
            assertTrue(coordinator(claimed = claimed).bump(triageCandidateKey = "a\u0001b"))
            assertTrue("触发时不得记下候选键；入队后由运行侧记", claimed.isEmpty())
        } finally {
            unmockkStatic(SystemClock::class)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun driveAutoRun_retriesAfterDebounceRejection() = runTest {
        mockkStatic(SystemClock::class)
        every { SystemClock.elapsedRealtime() } answers { 100_000L + testScheduler.currentTime }
        try {
            val c = coordinator()
            assertTrue(c.bump(force = true))
            val acceptedBefore = logs.count { it.contains("bump accepted") }
            val job = launch { c.driveAutoRun(flowOf(newCandidates("a"))) }
            advanceTimeBy(HomeForegroundPipeline.TRIAGE_FEED_STABLE_DELAY_MS + 1)
            assertTrue(logs.any { it.contains("autoRun retry: reason=debounce") })
            assertEquals(acceptedBefore, logs.count { it.contains("bump accepted") })
            advanceTimeBy(HomeForegroundPipeline.TRIAGE_BUMP_DEBOUNCE_MS)
            assertEquals(acceptedBefore + 1, logs.count { it.contains("bump accepted") })
            job.cancel()
        } finally {
            unmockkStatic(SystemClock::class)
        }
    }

    @Test
    fun driveAutoRun_logsHoldGate() = runTest {
        val c = coordinator()
        c.driveAutoRun(flowOf(newCandidates("a").copy(lastAutoBumpKey = "a")))
        assertTrue(logs.any { it.contains("autoRun hold: reason=already-enqueued") })
    }
}
