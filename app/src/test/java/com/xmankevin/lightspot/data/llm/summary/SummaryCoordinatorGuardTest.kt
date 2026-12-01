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
        assertTrue(selection.hasCode("waitingBehindOtherTasks"))
        val lease = KotlinAst.functionTail(selection, "runMultiSummaryForegroundTask")
        assertTrue("waiting 须在排到租约后才清", lease.hasCode("runWithLease"))
        assertTrue(lease.hasCode("onTurnAcquired()"))
        val coordinator = readMain("data/llm/summary/SummaryCoordinator.kt")
        assertTrue(
            KotlinAst.functionTail(coordinator, "beginSelectionTask")
                .hasCode("it.withWaiting(kind, begin.waitingBehindOtherTasks)"),
        )
        for (kind in listOf("DAILY", "WEEKLY", "FAVORITE")) {
            assertTrue(coordinator.hasCode("beginSelectionTask(MultiSummaryKind.$kind, useOnDevice)"))
            assertTrue(
                "排到租约才清 waiting",
                coordinator.hasCode(
                    "runMultiSummaryForegroundTask(selectionTaskId, { emitSummary { it.withWaiting(MultiSummaryKind.$kind, false) } })",
                ),
            )
        }
        for (field in listOf("summaryWaiting", "weeklySummaryWaiting", "favoriteSummaryWaiting")) {
            assertFalse("入队前不得预置 waiting=true", coordinator.hasCode("$field = true"))
            assertTrue("不在生成就清 waiting", models.hasCode("$field = $field &&"))
        }
        assertTrue("所有状态写入都经等待位归一", KotlinAst.functionTail(coordinator, "emitSummary").hasCode("clearWaitingWhenIdle()"))
        assertTrue(KotlinAst.functionTail(coordinator, "releaseLoadingForIdleTaskTypes").hasCode("clearWaitingWhenIdle()"))
        val card = readMain("ui/business/SummaryCard.kt")
        assertTrue(
            "转圈动画只在等待态挂载",
            KotlinAst.functionTail(card, "SummaryCardHeader")
                .hasCode("if (showWaiting) { val waitingSpin = rememberPullRefreshSpinDegrees()"),
        )
        assertTrue(card.hasCode("Icons.Filled.HourglassTop"))
        assertTrue(card.hasText("等待前序任务"))
        assertFalse("waiting 不得走 capsule Progress 环", card.hasCode("loading = isLoading && !justCompleted"))
    }

    private fun readMain(relative: String): String = SourceGuard.read(relative)

}
