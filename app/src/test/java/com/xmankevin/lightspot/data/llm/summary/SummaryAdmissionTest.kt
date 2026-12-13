package com.xmankevin.lightspot.data.llm.summary

import com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator
import com.xmankevin.lightspot.data.llm.LlmTaskRouter
import com.xmankevin.lightspot.data.llm.summary.SummaryCoordinator.YesterdayCheck
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.DeepSeekDataStore
import com.xmankevin.lightspot.data.prefs.InboxTriageDataStore
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import com.xmankevin.lightspot.data.remote.DeepSeekCallGuard.BalanceCheckResult
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.fakes.FakeFeedItem
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import retrofit2.HttpException
import retrofit2.Response
import java.net.SocketTimeoutException

@RunWith(RobolectricTestRunner::class)
class SummaryAdmissionTest {
    private val inference = InferenceTaskCoordinator(historyStore = null)
    private val runner = mockk<MultiSummaryRunner>()
    private val feed = mockk<FeedRepository>(relaxUnitFun = true)
    private val previous = SummaryState(dailySummary = "旧正文")
    private val messages = mutableListOf<String>()
    private val preflightIdle = mutableListOf<Boolean>()
    private val timeout = BalanceCheckResult.ApiError(SocketTimeoutException())
    private lateinit var coordinator: SummaryCoordinator

    private fun setup(check: suspend () -> BalanceCheckResult) {
        val item = FakeFeedItem.sample()
        coEvery { feed.getCachedSummary() } returns null
        coEvery { feed.getDailySourceItemsForDate(any(), any()) } returns listOf(item)
        val inbox = mockk<InboxTriageDataStore>()
        coEvery { inbox.loadHomeBucketsSnapshot() } returns null
        val cloud = mockk<DeepSeekDataStore>()
        coEvery { cloud.getEffectiveApiKey() } returns "test"
        val router = mockk<LlmTaskRouter>()
        val models = mockk<OnDeviceLlmDataStore>()
        every { router.dataStore } returns models
        coEvery { models.getCloudModelForCapability(any()) } returns null
        coEvery { router.isCapabilityDisabled(AiCapability.MULTI_SUMMARY) } returns false
        coEvery { router.willUseOnDeviceForMultiSummary() } returns false
        coordinator = SummaryCoordinator(
            initialState = previous,
            feedItems = { listOf(item) },
            favoriteLinks = { setOf(item.link) },
            aggregatedFavoriteTags = { emptyList() },
            onToast = { messages.add(it) },
            feedRepo = feed,
            llmTaskRouter = router,
            multiSummary = runner,
            onDeviceTaskQueue = mockk(),
            deepSeekDataStore = cloud,
            inferenceTaskCoordinator = inference,
            foregroundTaskExecutor = mockk(),
            inboxTriageDataStore = inbox,
            vectorStore = mockk(),
            onDeviceEmbedding = mockk(),
            checkBalanceAndSync = {
                preflightIdle += coordinator.state.value == previous && queueEmpty()
                check()
            },
        )
    }

    private fun queueEmpty() = inference.queueState.value.run { queuedTasks.isEmpty() && runningTasks.isEmpty() }

    private fun assertNoGeneration(checks: Int) {
        assertEquals(List(checks) { true }, preflightIdle)
        assertTrue(queueEmpty())
        assertEquals(previous, coordinator.state.value)
        coVerify(exactly = 0) { runner.generateDailySummary(any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { feed.saveSummaryCache(any()) }
    }

    @Test
    fun transientFailureRetriesOnlyBalanceAndPublishesOnce() = runBlocking {
        setup { if (preflightIdle.size == 1) timeout else BalanceCheckResult.CanProceed }
        var bound = false
        coEvery { runner.generateDailySummary(any(), any(), any(), any(), any()) } coAnswers {
            val id = arg<String>(4) // taskIdOverride，挂起函数最后还有 Continuation
            val state = coordinator.state.value
            bound = state.summaryLoading && state.taskIds[MultiSummaryKind.DAILY] == id &&
                inference.queueState.value.queuedTasks.singleOrNull()?.taskId == id
            Result.success(SummaryGeneration("总结：完成"))
        }
        assertEquals(YesterdayCheck.Handled, coordinator.checkAndGenerateYesterdaySummary())
        assertEquals(listOf(true, true), preflightIdle)
        assertTrue(bound)
        assertEquals("总结：完成", coordinator.state.value.dailySummary)
        assertFalse(coordinator.state.value.summaryLoading)
        assertTrue(messages.isEmpty() && queueEmpty())
        coVerify(exactly = 1) { runner.generateDailySummary(any(), any(), any(), any(), any()) }
        coVerify(exactly = 1) { feed.saveSummaryCache(any()) }
    }

    @Test
    fun temporaryFailureDefersWithoutFakeQueueOrLoadingAndCanRecover() = runBlocking {
        setup { if (preflightIdle.size <= 2) timeout else BalanceCheckResult.CanProceed }
        assertEquals(YesterdayCheck.RetryOnResume, coordinator.checkAndGenerateYesterdaySummary())
        assertNoGeneration(2)
        assertEquals(1, messages.size)
        coEvery { runner.generateDailySummary(any(), any(), any(), any(), any()) } returns
            Result.success(SummaryGeneration("总结：恢复"))
        assertEquals(YesterdayCheck.Handled, coordinator.checkAndGenerateYesterdaySummary())
        assertEquals("总结：恢复", coordinator.state.value.dailySummary)
        coVerify(exactly = 1) { runner.generateDailySummary(any(), any(), any(), any(), any()) }
    }

    @Test
    fun insufficientQuotaStopsAutomaticAndManualSummariesBeforeEnqueue() = runBlocking {
        setup { BalanceCheckResult.Insufficient }
        assertEquals(YesterdayCheck.Handled, coordinator.checkAndGenerateYesterdaySummary())
        coordinator.generateSummary()
        coordinator.generateWeeklySummary()
        coordinator.generateFavoriteSummary("技术")
        assertNoGeneration(4)
        assertEquals(List(4) { "API 额度已用完，请充值" }, messages)
    }

    @Test
    fun invalidKeyIsNotRetried() = runBlocking {
        setup { BalanceCheckResult.ApiError(HttpException(Response.error<Unit>(401, "".toResponseBody()))) }
        assertEquals(YesterdayCheck.Handled, coordinator.checkAndGenerateYesterdaySummary())
        assertNoGeneration(1)
        assertEquals(listOf("云端认证失败，请检查 API Key"), messages)
    }

    @Test
    fun rateLimitDefersUntilResumeWithoutImmediateRetry() = runBlocking {
        setup { BalanceCheckResult.ApiError(HttpException(Response.error<Unit>(429, "".toResponseBody()))) }
        assertEquals(YesterdayCheck.RetryOnResume, coordinator.checkAndGenerateYesterdaySummary())
        assertNoGeneration(1)
        assertEquals(listOf("云端请求过于频繁，请稍后重试"), messages)
    }

    @Test
    fun cancellingDuringPreflightLeavesNoTaskOrError() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        setup {
            entered.complete(Unit)
            awaitCancellation()
        }
        val job = launch { coordinator.checkAndGenerateYesterdaySummary() }
        withTimeout(5_000) { entered.await() }
        job.cancelAndJoin()
        assertNoGeneration(1)
        assertTrue(messages.isEmpty())
    }

    @Test
    fun generationTimeoutDoesNotRearmAutomaticCheck() = runBlocking {
        setup { BalanceCheckResult.CanProceed }
        coEvery { runner.generateDailySummary(any(), any(), any(), any(), any()) } returns
            Result.failure(SocketTimeoutException())
        assertEquals(YesterdayCheck.Handled, coordinator.checkAndGenerateYesterdaySummary())
        assertEquals(listOf(true), preflightIdle)
        assertTrue(coordinator.state.value.summaryLastFailed && queueEmpty())
        assertEquals(previous.dailySummary, coordinator.state.value.dailySummary)
        coVerify(exactly = 1) { runner.generateDailySummary(any(), any(), any(), any(), any()) }
    }
}
