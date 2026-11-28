package com.xmankevin.lightspot.core.migration

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * RED→GREEN：进度从 0 起步、扩容不回退、100% 仅在终态提交后。
 *
 * mem：mem-042 不对照 HEAD。
 */
class MigrationProgressMonotonicTest {

    @Test
    fun planning_staysAtZeroUntilPlanFrozen() {
        val tracker = MigrationProgressTracker()
        tracker.enterPlanning(checkedSteps = 1, totalSteps = 4, label = "正在检查 1/4")
        assertEquals(0, tracker.overallPercent)
        assertTrue(tracker.state is MigrationUiState.Planning)
        tracker.enterPlanning(checkedSteps = 4, totalSteps = 4, label = "正在检查 4/4")
        assertEquals(0, tracker.overallPercent)
    }

    @Test
    fun running_startsFromZero_notHistoricalLadder() {
        val tracker = MigrationProgressTracker()
        tracker.freezePlan(totalDeclaredUnits = 100)
        tracker.reportCompletedUnits(0)
        assertEquals(0, tracker.overallPercent)
        tracker.reportCompletedUnits(10)
        assertEquals(9, tracker.overallPercent)
        assertTrue(tracker.overallPercent < 80)
    }

    @Test
    fun expandingTotal_doesNotRetreatDisplayedPercent() {
        val tracker = MigrationProgressTracker()
        tracker.freezePlan(totalDeclaredUnits = 10)
        tracker.reportCompletedUnits(5)
        val before = tracker.overallPercent
        assertEquals(49, before)
        tracker.expandTotal(newTotalDeclaredUnits = 20)
        assertEquals(before, tracker.overallPercent)
        tracker.reportCompletedUnits(15)
        assertTrue(tracker.overallPercent >= before)
    }

    @Test
    fun oneHundred_onlyAfterTerminalCommit() {
        val tracker = MigrationProgressTracker()
        tracker.freezePlan(totalDeclaredUnits = 10)
        tracker.reportCompletedUnits(10)
        assertEquals(99, tracker.overallPercent)
        assertTrue(tracker.state !is MigrationUiState.Succeeded)
        tracker.markTerminalCommitComplete()
        assertEquals(100, tracker.overallPercent)
        assertTrue(tracker.state is MigrationUiState.Succeeded)
    }

    @Test
    fun fail_keepsLastCompletedAndTotalUnits() {
        val tracker = MigrationProgressTracker()
        tracker.enterPlanning(checkedSteps = 2, totalSteps = 4, label = "正在检查 2/4")
        assertEquals(2, tracker.completedUnits)
        assertEquals(4, tracker.totalUnits)
        tracker.freezePlan(totalDeclaredUnits = 10)
        tracker.reportCompletedUnits(3)
        tracker.fail(stepId = "podcast_settings_v14807", attempt = 1, recoverable = true, message = "step 失败")
        assertEquals(3, tracker.completedUnits)
        assertEquals(10, tracker.totalUnits)
        assertTrue(tracker.state is MigrationUiState.Failed)
    }
}
