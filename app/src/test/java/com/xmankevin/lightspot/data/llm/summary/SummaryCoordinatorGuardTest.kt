package com.xmankevin.lightspot.data.llm.summary

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SummaryCoordinatorGuardTest {

    @Test
    fun coordinator_hasNoAppContainerOrUiImport() {
        val text = readMain("data/llm/summary/SummaryCoordinator.kt")
        assertTrue(text.hasCode("class SummaryCoordinator("))
        assertTrue("SummaryCoordinator 须自持 SummaryState（Home 只订阅 state）", text.hasCode("val state: StateFlow<SummaryState>"))
        assertFalse("禁止再从外部注入 MutableStateFlow<SummaryState>", text.hasCode("_summary: MutableStateFlow<SummaryState>"))
        assertFalse(text.hasCode("AppContainer"))
        assertFalse(text.hasCode("import com.xmankevin.lightspot.ui."))
        assertFalse(text.hasCode("HomeUiState"))
    }

    @Test
    fun waitingBehindQueue_isDistinctFromGenerating() {
        val models = readMain("data/llm/summary/SummaryModels.kt")
        assertTrue(models.hasCode("val summaryWaiting: Boolean"))
        assertTrue(models.hasCode("val weeklySummaryWaiting: Boolean"))
        assertTrue(models.hasCode("val favoriteSummaryWaiting: Boolean"))
        val selection = readMain("data/llm/summary/SummarySourceSelectionTask.kt")
        assertTrue(KotlinAst.functionTail(selection, "begin").hasCode("inferenceTaskCoordinator.taskEnqueued("))
        val lease = KotlinAst.functionTail(selection, "runMultiSummaryForegroundTask")
        assertTrue("waiting 须在排到租约后才清", lease.hasCode("runWithLease"))
        val coordinator = readMain("data/llm/summary/SummaryCoordinator.kt")
        val begin = KotlinAst.functionTail(coordinator, "beginSelectionTask")
        assertTrue(begin.hasCode("syncQueue(inferenceTaskCoordinator.queueState.value, inferenceTaskCoordinator::isForegroundLeaseBlocked)"))
        val init = readMain("ui/screens/HomeViewModelInitFeed.kt")
        assertTrue(init.hasCode("foregroundLeaseInputs.collect { summaryHelper.syncTaskQueue() }"))
        assertTrue(KotlinAst.functionTail(coordinator, "syncTaskQueue").hasCode("syncQueue(inferenceTaskCoordinator.queueState.value, inferenceTaskCoordinator::isForegroundLeaseBlocked)"))
        val auto = KotlinAst.functionTail(coordinator, "checkAndGenerateYesterdaySummary")
        assertTrue(auto.hasCode("beginSelectionTask(MultiSummaryKind.DAILY, useOnDevice)"))
        assertTrue(auto.hasCode("generateAndPublish(MultiSummaryKind.DAILY, taskId, useOnDevice, yesterdayYmd"))
        assertTrue(auto.hasCode("apiKey = apiKey.ifBlank { null }, taskIdOverride = taskId"))
        val select = KotlinAst.functionTail(coordinator, "runSelection")
        assertTrue(select.hasCode("beginSelectionTask(kind, useOnDevice)"))
        assertTrue(select.hasCode("runMultiSummaryForegroundTask(selectionTaskId)"))
        val publish = KotlinAst.functionTail(coordinator, "generateAndPublish")
        assertTrue(publish.hasCode("onDeviceTaskQueue.run(ModelSlot.SUMMARY, kind.taskType, taskIdOverride = taskId)"))
        assertTrue(publish.hasCode("it.awaitResult(kind, taskId)"))
        assertTrue(publish.hasCode("val text = completeText(content.text, followUp)"))
        assertTrue("补结尾任务须登记到卡片", publish.hasCode("it.trackFollowUp(kind, taskId, id)"))
        assertTrue(coordinator.hasCode("onDeviceTaskQueue.run(ModelSlot.SUMMARY, \"总结补全\", taskIdOverride = followUp())"))
        assertTrue(publish.hasCode("it.finishTask(kind, taskId, result = result, topic = topic)"))
        for ((method, kind) in mapOf(
            "generateSummary" to "DAILY",
            "generateWeeklySummary" to "WEEKLY",
            "generateFavoriteSummary" to "FAVORITE",
        )) {
            val body = KotlinAst.functionTail(coordinator, method)
            assertTrue(body.hasCode("runSelection(MultiSummaryKind.$kind, useOnDevice)"))
            assertTrue(body.hasCode("generateAndPublish(MultiSummaryKind.$kind, selectionTaskId, useOnDevice"))
            assertTrue(body.hasCode("taskIdOverride = selectionTaskId"))
        }
        for (field in listOf("summaryWaiting", "weeklySummaryWaiting", "favoriteSummaryWaiting")) {
            assertFalse("入队前不得预置 waiting=true", coordinator.hasCode("$field = true"))
            assertTrue("不在生成就清 waiting", models.hasCode("$field = $field &&"))
        }
        assertTrue("所有状态写入都经等待位归一", KotlinAst.functionTail(coordinator, "emitSummary").hasCode("clearWaitingWhenIdle()"))
        assertTrue(KotlinAst.functionTail(models, "syncQueue").hasCode("clearWaitingWhenIdle()"))
        val card = readMain("ui/business/SummaryCard.kt")
        assertTrue(
            "转圈动画只在等待态挂载",
            KotlinAst.functionTail(card, "SummaryCardHeader")
                .hasCode("if (showWaiting) { val waitingSpin = rememberPullRefreshSpinDegrees()"),
        )
        assertTrue(card.hasCode("Icons.Filled.HourglassTop"))
        assertTrue(card.hasText("等待前序任务"))
        assertTrue(card.hasCode("latestGeneratedAt != previousGeneratedAt && latestSummaryText.isNotBlank()"))
        assertFalse("waiting 不得走 capsule Progress 环", card.hasCode("loading = isLoading && !justCompleted"))
    }

    private fun readMain(relative: String): String = SourceGuard.read(relative)

}
