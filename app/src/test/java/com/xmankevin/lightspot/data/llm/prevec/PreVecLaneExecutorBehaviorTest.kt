package com.xmankevin.lightspot.data.llm.prevec

import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationStatus
import com.xmankevin.lightspot.data.llm.engine.OnDeviceEmbeddingSearchException
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.fakes.FakePreVecLaneRig
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * [PreVecLaneExecutor] 单车道行为（fake 端口驱动，不读源码）：
 * 执行顺序、成功/失败计数、进度事件、让路 / 暂停 / 看门狗中断分支。
 */
@RunWith(RobolectricTestRunner::class)
class PreVecLaneExecutorBehaviorTest {

    private val rfc1123 = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US)

    /** 候选须落在「当天」窗口：pubDate 相对 now 生成，禁止写死日历日。 */
    private fun recentItem(link: String, hoursAgo: Long = 1L): FeedItem = FeedItem(
        title = "t-$link",
        link = "https://lightspot.test/$link",
        description = "d",
        pubDate = rfc1123.format(Date(System.currentTimeMillis() - hoursAgo * 60L * 60L * 1000L)),
        source = "s",
    )

    private fun links(vararg names: String) = names.map { "https://lightspot.test/$it" }

    private fun runTestRig(
        cached: List<FeedItem>,
        favoriteLinks: Set<String> = emptySet(),
        capabilityDisabled: Boolean = false,
        block: suspend (FakePreVecLaneRig, PreVecLaneExecutor) -> Unit,
    ) = runTest {
        val rig = FakePreVecLaneRig.build(
            appContext = ApplicationProvider.getApplicationContext(),
            appScope = this,
            cached = { cached },
            favoriteLinks = { favoriteLinks },
            capabilityDisabled = { capabilityDisabled },
        )
        block(rig, PreVecLaneExecutor(rig.port))
    }

    @Test
    fun standardLane_encodesFavoriteFirst_thenCompletesAndFlushesHistory() = runTestRig(
        cached = listOf(recentItem("a"), recentItem("b"), recentItem("c")),
        favoriteLinks = links("b").toSet(),
    ) { rig, executor ->
        executor.runLaneToCompletion(PreVecLane.STANDARD, pendingAtStart = 3)

        // 执行顺序：收藏优先，其余保持候选顺序；一批写完
        assertEquals(listOf(links("b", "a", "c")), rig.encodedBatches)
        assertEquals(links("b", "a", "c").toSet(), rig.vectorStore.ids())
        assertEquals(listOf(PreVecLane.STANDARD), rig.port.embeddingEnsureLanes)

        // 成功计数：历史落盘一次，processed=3；无失败标记
        assertEquals(1, rig.port.historyFlushes.size)
        assertEquals(3, rig.port.historyFlushes.single().batchProcessedItemCount)
        assertEquals(setOf(PreVecLane.STANDARD), rig.port.historyFlushes.map { it.lane }.toSet())
        assertTrue(rig.port.failures.isEmpty())
        assertTrue(rig.port.encodeProgressTouches >= 1)

        // 进度事件：Running 0/3 → Running 3/3 → 车道复位 NotStarted 0/0
        val progress = rig.standardHistory.map { Triple(it.status, it.executedCount, it.totalCount) }
        val firstRunning = progress.indexOf(Triple(BackgroundPreVectorizationStatus.Running, 0, 3))
        val reached = progress.indexOf(Triple(BackgroundPreVectorizationStatus.Running, 3, 3))
        assertTrue("应先发布 Running 0/3：$progress", firstRunning >= 0)
        assertTrue("应推进到 Running 3/3：$progress", reached > firstRunning)
        assertEquals(Triple(BackgroundPreVectorizationStatus.NotStarted, 0, 0), progress.last())
        assertEquals(BackgroundPreVectorizationStatus.NotStarted, rig.standard.status)

        // 心跳：批前记「standard-batch」，且未走让路 / 暂停分支
        assertTrue(rig.port.heartbeats.contains("standard-batch"))
        assertFalse(rig.port.heartbeats.contains("standard-yield"))
        assertEquals(0, rig.port.yieldClearCalls)
        assertEquals(0, rig.port.pausedClearCalls)
        assertNull(rig.port.activePreVectorizationBatchJob)
    }

    @Test
    fun standardLane_capabilityDisabled_neverEncodes_andMarksFailedAfterNullRounds() = runTestRig(
        cached = listOf(recentItem("a"), recentItem("b")),
        capabilityDisabled = true,
    ) { rig, executor ->
        executor.runLaneToCompletion(PreVecLane.STANDARD, pendingAtStart = 2)

        assertTrue("能力关闭不得进入编码", rig.encodedBatches.isEmpty())
        assertTrue(rig.vectorStore.ids().isEmpty())
        assertTrue("能力关闭不应尝试加载 Embedding", rig.port.embeddingEnsureLanes.isEmpty())

        // 连续 NULL_ROUNDS_TO_EXIT 轮空批且 0 进度 → 标 Failed（不静默 reset），前 N-1 轮记 null-retry 心跳
        assertEquals(listOf(PreVecLane.STANDARD to PREVEC_NULL_BATCH_EXIT_REASON), rig.port.failures)
        assertEquals(BackgroundPreVectorizationStatus.Failed, rig.standard.status)
        assertEquals(PREVEC_NULL_BATCH_EXIT_REASON, rig.standard.failureReason)
        assertEquals(
            PreVecTimeouts.NULL_ROUNDS_TO_EXIT - 1,
            rig.port.heartbeats.count { it == "standard-null-retry" },
        )
        assertEquals(1, rig.port.historyFlushes.size)
        assertEquals(0, rig.port.historyFlushes.single().batchProcessedItemCount)
    }

    @Test
    fun standardLane_yieldsToOnDeviceWork_thenResumesEncodeAfterClear() = runTestRig(
        cached = listOf(recentItem("a"), recentItem("b")),
    ) { rig, executor ->
        rig.port.blockedByOnDeviceWork = true

        executor.runLaneToCompletion(PreVecLane.STANDARD, pendingAtStart = 2)

        // 先让路（等待端侧任务结束），阻塞解除后才进入批编码
        assertEquals(1, rig.port.yieldClearCalls)
        val yieldAt = rig.port.heartbeats.indexOf("standard-yield")
        val batchAt = rig.port.heartbeats.indexOf("standard-batch")
        assertTrue("让路心跳须先于批心跳：${rig.port.heartbeats}", yieldAt in 0 until batchAt)
        assertEquals(listOf(links("a", "b")), rig.encodedBatches)
        assertTrue(rig.port.failures.isEmpty())
        assertEquals(BackgroundPreVectorizationStatus.NotStarted, rig.standard.status)
        assertEquals(1, rig.port.historyFlushes.size)
        assertEquals(2, rig.port.historyFlushes.single().batchProcessedItemCount)
    }

    @Test
    fun standardLane_pausedInteractive_waitsForClear_thenRuns() = runTestRig(
        cached = listOf(recentItem("a")),
    ) { rig, executor ->
        rig.port.paused = true

        executor.runLaneToCompletion(PreVecLane.STANDARD, pendingAtStart = 1)

        assertEquals(1, rig.port.pausedClearCalls)
        assertTrue(rig.port.heartbeats.first().endsWith("-paused-wait"))
        assertTrue("暂停态须同步车道状态给 UI", rig.notifierEvents.contains("syncLaneStatuses"))
        assertEquals(listOf(links("a")), rig.encodedBatches)
        assertEquals(BackgroundPreVectorizationStatus.NotStarted, rig.standard.status)
    }

    @Test
    fun standardLane_encodeException_marksLaneFailedWithMessage_andFlushes() = runTestRig(
        cached = listOf(recentItem("a"), recentItem("b")),
    ) { rig, executor ->
        rig.encodeBehavior = { _, _ ->
            throw OnDeviceEmbeddingSearchException("向量编码失败（测试注入）", OnDeviceEmbeddingSearchException.Kind.ENCODE)
        }

        executor.runLaneToCompletion(PreVecLane.STANDARD, pendingAtStart = 2)

        assertEquals(listOf(PreVecLane.STANDARD to "向量编码失败（测试注入）"), rig.port.failures)
        assertEquals(BackgroundPreVectorizationStatus.Failed, rig.standard.status)
        assertEquals("向量编码失败（测试注入）", rig.standard.failureReason)
        assertTrue("失败批不得留下向量", rig.vectorStore.ids().isEmpty())
        assertEquals(1, rig.port.historyFlushes.size)
        assertNull(rig.port.activePreVectorizationBatchJob)
    }

    @Test
    fun standardLane_watchdogStallDuringBatch_cancelsBatch_andFailsWithTimeoutReason() = runTestRig(
        cached = listOf(recentItem("a")),
    ) { rig, executor ->
        rig.port.watchdogStall = { phase -> phase == "batch-${PreVecLane.STANDARD}" }
        rig.encodeBehavior = { _, _ -> delay(10 * 60_000L) }

        executor.runLaneToCompletion(PreVecLane.STANDARD, pendingAtStart = 1)

        assertEquals(1, rig.port.failures.size)
        val (lane, reason) = rig.port.failures.single()
        assertEquals(PreVecLane.STANDARD, lane)
        assertTrue(reason, reason.contains("Embedding 编码超过 ${PreVecTimeouts.NATIVE_FIRST_PROGRESS_TIMEOUT_MS / 1000} 秒"))
        assertEquals(BackgroundPreVectorizationStatus.Failed, rig.standard.status)
        assertTrue("被看门狗取消的批不得写入向量", rig.vectorStore.ids().isEmpty())
        assertTrue(rig.port.heartbeats.contains("batch-yield-wait"))
        assertNull(rig.port.activePreVectorizationBatchJob)
    }

    @Test
    fun firstBatch_doesNotCooldown_laterBatchDoes() = runTestRig(
        cached = listOf(recentItem("a"), recentItem("b")),
    ) { rig, executor ->
        rig.port.batchLimit = 1
        executor.runLaneToCompletion(PreVecLane.STANDARD, pendingAtStart = 2)
        assertEquals(2, rig.encodedBatches.size)
        assertEquals(1, rig.port.cooldownCalls)
    }
}
