package com.xmankevin.lightspot.data.llm.inboxtriage

import com.xmankevin.lightspot.test.guard.hasCode
import android.os.SystemClock
import android.util.Log
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.orchestration.HomeForegroundPipeline
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.InboxTriageDataStore
import com.xmankevin.lightspot.test.guard.SourceGuard
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
        unclaimed: MutableList<String> = mutableListOf(),
        store: InboxTriageDataStore? = null,
    ): Pair<InboxTriageCoordinator, InboxTriageDataStore> {
        val router = mockk<LlmTaskRouter>(relaxed = true)
        every { router.isCapabilityDisabledNow(AiCapability.HOME_INBOX_TRIAGE) } returns routerDisabled
        val ds = store ?: mockk<InboxTriageDataStore>(relaxed = true)
        every { ds.isAutoRunSuppressed() } returns false
        val c = InboxTriageCoordinator(
            router,
            ds,
            CoroutineScope(SupervisorJob()),
            CoroutineExceptionHandler { _, _ -> },
            { capabilityEnabled },
            { triageRunning },
            { lastAutoBumpKey },
            { claimed += it },
            { key -> unclaimed += key },
            // 写库走真实后台线程时，虚拟时间推进管不到它，断言会偶发抢跑。
            ioDispatcher = Dispatchers.Unconfined,
        )
        return c to ds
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
            assertTrue(coordinator().first.bump(force = true))
        } finally {
            unmockkStatic(SystemClock::class)
        }
    }

    @Test
    fun bump_skipsWhenCapabilityOff() {
        assertFalse(coordinator(capabilityEnabled = false).first.bump(force = true))
        assertTrue(logs.any { it.contains("bump rejected: reason=capability-disabled") })
    }

    @Test
    fun bump_skipsWhenRouterDisablesCapability() {
        assertFalse(coordinator(routerDisabled = true).first.bump(force = true))
    }

    @Test
    fun bump_doesNotClaimCandidateKey_runSideClaimsAfterEnqueue() {
        mockkStatic(SystemClock::class)
        every { SystemClock.elapsedRealtime() } returns 100_000L
        try {
            val claimed = mutableListOf<String>()
            assertTrue(coordinator(claimed = claimed).first.bump(triageCandidateKey = "a\u0001b"))
            assertTrue("触发时不得记下候选键；入队后由运行侧记", claimed.isEmpty())
        } finally {
            unmockkStatic(SystemClock::class)
        }
    }

    @Test
    fun claimCandidateKey_memoryOnly_doesNotWriteDurableStore() = runTest {
        val claimed = mutableListOf<String>()
        val store = mockk<InboxTriageDataStore>(relaxed = true)
        every { store.isAutoRunSuppressed() } returns false
        val (c, _) = coordinator(claimed = claimed, store = store)
        c.claimCandidateKey("a\u0001b")
        assertEquals(listOf("a\u0001b"), claimed)
        coVerify(exactly = 0) { store.setLastTriagedCandidateKey(any()) }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun unclaimIncomplete_clearsMemoryAndDirtyDurable_keepsAfterPersistMark() = runTest {
        val claimed = mutableListOf<String>()
        val unclaimed = mutableListOf<String>()
        val store = mockk<InboxTriageDataStore>(relaxed = true)
        every { store.isAutoRunSuppressed() } returns false
        coEvery { store.getLastTriagedCandidateKey() } returns "a\u0001b"
        val (c, _) = coordinator(claimed = claimed, unclaimed = unclaimed, store = store)
        c.claimCandidateKey("a\u0001b")
        c.unclaimIncomplete("a\u0001b")
        assertEquals(listOf("a\u0001b"), unclaimed)
        advanceTimeBy(1)
        coVerify(exactly = 1) { store.setLastTriagedCandidateKey(null) }

        unclaimed.clear()
        c.claimCandidateKey("a\u0001b")
        c.markCandidatePersisted("a\u0001b")
        advanceTimeBy(1)
        c.unclaimIncomplete("a\u0001b")
        assertEquals(listOf("a\u0001b"), unclaimed)
        // 已 markCandidatePersisted：不得再清 durable（仍只有上面那一次 dirty 回滚）
        coVerify(exactly = 1) { store.setLastTriagedCandidateKey(null) }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun driveAutoRun_retriesAfterDebounceRejection() = runTest {
        mockkStatic(SystemClock::class)
        every { SystemClock.elapsedRealtime() } answers { 100_000L + testScheduler.currentTime }
        try {
            val c = coordinator().first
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
        val c = coordinator().first
        c.driveAutoRun(flowOf(newCandidates("a").copy(lastAutoBumpKey = "a")))
        assertTrue(logs.any { it.contains("autoRun hold: reason=already-enqueued") })
    }
}
