package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.llm.inference.taskEnqueued
import com.xmankevin.lightspot.data.llm.inference.taskStarted
import com.xmankevin.lightspot.data.llm.summary.MultiSummaryKind
import com.xmankevin.lightspot.data.llm.summary.SummaryState
import com.xmankevin.lightspot.data.llm.summary.awaitResult
import com.xmankevin.lightspot.data.llm.summary.bindTask
import com.xmankevin.lightspot.data.llm.summary.finishTask
import com.xmankevin.lightspot.data.llm.summary.syncQueue
import com.xmankevin.lightspot.data.llm.summary.trackFollowUp
import com.xmankevin.lightspot.data.prefs.SummaryCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ForegroundTaskExecutorLeaseTest {

    private val coordinator = InferenceTaskCoordinator(historyStore = null)

    @Test
    fun engineExitDoesNotPublishCompletionBeforeTheFinalBody() {
        val cached = SummaryCache("最终正文", "当日", 123L)
        for (kind in MultiSummaryKind.entries) {
            val id = kind.name
            coordinator.taskEnqueued(id, kind.taskType, "云端", 0)
            assertTrue(coordinator.tryGrantForegroundLease(id))
            coordinator.taskStarted(id, "请求中")
            val running = SummaryState(dailySummary = "旧正文", weeklySummary = "旧正文", favoriteSummary = "旧正文")
                .bindTask(kind, id).awaitResult(kind, id).syncQueue(coordinator.queueState.value, coordinator::isForegroundLeaseBlocked)
            coordinator.taskCompletedNow(id)
            val closing = running.syncQueue(coordinator.queueState.value, coordinator::isForegroundLeaseBlocked)
            assertEquals(running, closing)
            val published = closing.finishTask(kind, id, result = cached)
            assertTrue(published.taskIds.isEmpty() && published.pendingResultIds.isEmpty())
            assertFalse(published.summaryLoading || published.weeklySummaryLoading || published.favoriteSummaryLoading)
            when (kind) {
                MultiSummaryKind.DAILY -> {
                    assertEquals(cached.text, published.dailySummary)
                    assertEquals(cached.generatedAt, published.summaryGeneratedAt)
                }
                MultiSummaryKind.WEEKLY -> {
                    assertEquals(cached.text, published.weeklySummary)
                    assertEquals(cached.generatedAt, published.weeklySummaryGeneratedAt)
                }
                MultiSummaryKind.FAVORITE -> {
                    assertEquals(cached.text, published.favoriteSummary)
                    assertEquals(cached.generatedAt, published.favoriteSummaryGeneratedAt)
                }
            }
        }
    }

    @Test
    fun publishingOneCardDoesNotClearAnotherCardsWait() {
        val daily = MultiSummaryKind.DAILY
        val weekly = MultiSummaryKind.WEEKLY
        coordinator.taskEnqueued("before", "AI 分流", "云端", 0)
        coordinator.taskStarted("before", "生成中")
        coordinator.taskEnqueued("weekly", weekly.taskType, "云端", 1)
        val cards = SummaryState().bindTask(daily, "daily").awaitResult(daily, "daily")
            .bindTask(weekly, "weekly").syncQueue(coordinator.queueState.value, coordinator::isForegroundLeaseBlocked)
        assertTrue(cards.summaryLoading && !cards.summaryWaiting && cards.weeklySummaryWaiting)
        val published = cards.finishTask(daily, "daily", result = SummaryCache("今日正文", "当日", 123L))
        assertFalse(published.summaryLoading)
        assertTrue(published.weeklySummaryLoading && published.weeklySummaryWaiting)
        assertEquals(mapOf(weekly to "weekly"), published.taskIds)
    }

    @Test
    fun closingFollowUpQueuedBehindAnotherTaskShowsWaiting() {
        val kind = MultiSummaryKind.DAILY
        coordinator.taskEnqueued("holder", "AI 分流", "端侧", 0)
        assertTrue(coordinator.tryGrantForegroundLease("holder"))
        coordinator.taskStarted("holder", "生成中")
        val pending = SummaryState().bindTask(kind, "daily").awaitResult(kind, "daily")
            .trackFollowUp(kind, "daily", "closing")
        coordinator.taskEnqueued("closing", "总结补全", "端侧", 1)
        val waiting = pending.syncQueue(coordinator.queueState.value, coordinator::isForegroundLeaseBlocked)
        assertTrue(waiting.summaryLoading && waiting.summaryWaiting)
        coordinator.releaseForegroundLease("holder")
        coordinator.taskCompletedNow("holder")
        val running = waiting.syncQueue(coordinator.queueState.value, coordinator::isForegroundLeaseBlocked)
        assertTrue(running.summaryLoading && !running.summaryWaiting)
        assertEquals(pending, pending.trackFollowUp(kind, "stale", "other"))
        assertTrue(running.bindTask(kind, "next").followUpIds.isEmpty())
        assertTrue(running.finishTask(kind, "daily").followUpIds.isEmpty())
        coordinator.taskCancelledNow("closing")
    }

    @Test
    fun cancelledFailedOrReplacedResultCannotOverwriteTheCard() {
        val kind = MultiSummaryKind.WEEKLY
        val old = SummaryState(weeklySummary = "旧正文", weeklySummaryGeneratedAt = 1L)
        val pending = old.bindTask(kind, "a").awaitResult(kind, "a")
        val late = SummaryCache("迟到正文", null, 2L)
        val cancelled = pending.finishTask(kind, "a")
        assertEquals(old, cancelled.finishTask(kind, "a", result = late))
        val failed = pending.finishTask(kind, "a", failed = true)
        assertEquals(old.copy(weeklySummaryLastFailed = true), failed)
        val next = pending.bindTask(kind, "b")
        assertTrue(next.pendingResultIds.isEmpty())
        assertEquals(next, next.finishTask(kind, "a", result = late))
        assertEquals(next, next.finishTask(kind, "a", failed = true))
    }

    @Test
    fun summaryFollowsTheQueuedIdUntilItActuallyStarts() {
        for (lane in listOf("端侧", "云端")) {
            val before = "$lane-before"
            val daily = "$lane-daily"
            coordinator.taskEnqueued(before, "AI 分流", lane, 0)
            assertTrue(coordinator.tryGrantForegroundLease(before))
            coordinator.taskStarted(before, "生成中")
            coordinator.taskEnqueued(daily, "每日简报", lane, 1)
            assertFalse(coordinator.tryGrantForegroundLease(daily))
            var card = SummaryState().bindTask(MultiSummaryKind.DAILY, daily).syncQueue(coordinator.queueState.value, coordinator::isForegroundLeaseBlocked)
            assertTrue(card.summaryLoading && card.summaryWaiting)
            coordinator.taskCompletedNow(before)
            // 等待态与租约门禁同源：前序离开后租约可授予，就不再显示等待。
            card = card.syncQueue(coordinator.queueState.value, coordinator::isForegroundLeaseBlocked)
            assertFalse(card.summaryWaiting)
            assertTrue(card.summaryLoading)
            assertTrue(coordinator.tryGrantForegroundLease(daily))
            coordinator.taskStarted(daily, "选材中")
            card = card.syncQueue(coordinator.queueState.value, coordinator::isForegroundLeaseBlocked)
            assertTrue(card.summaryLoading)
            assertFalse(card.summaryWaiting)
            coordinator.taskCancelledNow(daily)
            val other = "$lane-other"
            coordinator.taskEnqueued(other, "每日简报", lane, 0)
            card = card.syncQueue(coordinator.queueState.value, coordinator::isForegroundLeaseBlocked)
            assertFalse(card.summaryLoading || card.summaryWaiting)
            coordinator.taskCancelledNow(other)
        }
    }

    @Test
    fun independentLaneAndSearchDoNotBlockButASameLaneHolderDoes() {
        coordinator.taskEnqueued("cloud", "AI 分流", "云端", 0)
        coordinator.taskStarted("cloud", "生成中")
        coordinator.taskEnqueued("search", "AI 搜索", "端侧", 1)
        coordinator.taskStarted("search", "向量化")
        coordinator.taskEnqueued("weekly", "7 天档案", "端侧", 2)
        coordinator.taskEnqueued("favorite", "收藏摘要", "端侧", 3)
        val cards = SummaryState().bindTask(MultiSummaryKind.WEEKLY, "weekly")
            .bindTask(MultiSummaryKind.FAVORITE, "favorite").syncQueue(coordinator.queueState.value, coordinator::isForegroundLeaseBlocked)
        assertTrue(cards.weeklySummaryLoading && !cards.weeklySummaryWaiting)
        assertTrue(cards.favoriteSummaryLoading && !cards.favoriteSummaryWaiting)
        // 同车道任务拿到租约开工后，后来者才算等待。
        assertTrue(coordinator.tryGrantForegroundLease("weekly"))
        coordinator.taskStarted("weekly", "生成中")
        val behind = cards.syncQueue(coordinator.queueState.value, coordinator::isForegroundLeaseBlocked)
        assertTrue(behind.favoriteSummaryLoading && behind.favoriteSummaryWaiting)
        assertTrue(coordinator.isForegroundLeaseBlocked("favorite"))
        assertFalse(coordinator.isForegroundLeaseBlocked("weekly"))
        coordinator.taskCancelledNow("favorite")
        val cancelled = cards.syncQueue(coordinator.queueState.value, coordinator::isForegroundLeaseBlocked)
        assertFalse(cancelled.favoriteSummaryWaiting || cancelled.favoriteSummaryLoading)
        assertTrue(cancelled.weeklySummaryLoading)
    }

    /**
     * 云端 lane 同一时刻仅一个前台租约：用协调器同步 API 断言，避免 [ForegroundTaskExecutor.awaitTurn]
     * 在单测里真实 sleep + IO 轮询占满 CPU。
     */
    @Test
    fun onlyOneForegroundLeaseAtATime() {
        coordinator.taskEnqueued("insight-batch", InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT, "云端", 0)
        coordinator.taskEnqueued("daily-1", "每日简报", "云端", 1)

        assertTrue(coordinator.tryGrantForegroundLease("insight-batch"))
        coordinator.taskStarted("insight-batch", "生成中 1/3")
        assertTrue(coordinator.holdsForegroundLease("insight-batch"))
        assertFalse(coordinator.holdsForegroundLease("daily-1"))
        assertFalse(coordinator.tryGrantForegroundLease("daily-1"))

        coordinator.releaseForegroundLease("insight-batch")
        coordinator.taskCompletedNow("insight-batch")

        assertTrue(coordinator.tryGrantForegroundLease("daily-1"))
        coordinator.taskStarted("daily-1", "选材中")
        assertTrue(coordinator.holdsForegroundLease("daily-1"))
        coordinator.releaseForegroundLease("daily-1")
    }

    @Test
    fun cloudAndOnDeviceForegroundTasksCanRunInParallel() {
        coordinator.taskEnqueued("cloud-1", "AI 分流", "云端", 0)
        coordinator.taskStarted("cloud-1", "生成中")
        coordinator.tryGrantForegroundLease("cloud-1")

        coordinator.taskEnqueued("device-1", "每日简报", "端侧", 1)
        coordinator.taskStarted("device-1", "准备中")
        assertTrue(coordinator.tryGrantForegroundLease("device-1"))

        assertTrue(coordinator.holdsForegroundLease("cloud-1"))
        assertTrue(coordinator.holdsForegroundLease("device-1"))
    }
}
