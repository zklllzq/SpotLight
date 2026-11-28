package com.xmankevin.lightspot.data.insight

import com.xmankevin.lightspot.data.insight.triage.InboxTriageRefreshTipPolicy
import com.xmankevin.lightspot.ui.screens.home.InboxTriageUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InboxTriageRefreshTipPolicyTest {
    @Test
    fun waitingBehindAnotherTask_usesQueueSentence() {
        assertEquals(
            "将在其他任务完成后刷新分流",
            InboxTriageRefreshTipPolicy.listTip(triageRunning = false, anotherTaskAhead = true),
        )
    }

    @Test
    fun nothingAheadAndNotRunning_showsNothing() {
        assertNull(InboxTriageRefreshTipPolicy.listTip(triageRunning = false, anotherTaskAhead = false))
    }

    @Test
    fun handoffClearedRunningButTriageStillExecuting_tipStays() {
        val state = InboxTriageUiState(running = false, triageExecuting = true)
        assertEquals("正在刷新分流", state.refreshTip)
    }

    @Test
    fun runningAloneDoesNotShowTip() {
        assertNull(InboxTriageUiState(running = true).refreshTip)
    }

    @Test
    fun running_usesRefreshSentence() {
        assertEquals(
            "正在刷新分流",
            InboxTriageRefreshTipPolicy.listTip(triageRunning = true, anotherTaskAhead = true),
        )
    }

    @Test
    fun blockerHandoffGap_keepsWaitingSentence() {
        val stillWaiting = InboxTriageRefreshTipPolicy.stabilizeWaitingBehindOtherTasks(
            wasWaiting = true,
            triageExecuting = false,
            snapshotAhead = false,
            triageCardPresent = true,
        )
        assertEquals(
            "将在其他任务完成后刷新分流",
            InboxTriageRefreshTipPolicy.listTip(triageRunning = false, anotherTaskAhead = stillWaiting),
        )
    }

    @Test
    fun triageActuallyStarts_switchesWaitingSentenceToRunning() {
        val ahead = InboxTriageRefreshTipPolicy.stabilizeWaitingBehindOtherTasks(
            wasWaiting = true,
            triageExecuting = true,
            snapshotAhead = false,
            triageCardPresent = true,
        )
        assertEquals(
            "正在刷新分流",
            InboxTriageRefreshTipPolicy.listTip(triageRunning = true, anotherTaskAhead = ahead),
        )
    }

    @Test
    fun triageCardLeftQueue_endsWaitingSentence() {
        val ahead = InboxTriageRefreshTipPolicy.stabilizeWaitingBehindOtherTasks(
            wasWaiting = true,
            triageExecuting = false,
            snapshotAhead = false,
            triageCardPresent = false,
        )
        assertNull(InboxTriageRefreshTipPolicy.listTip(triageRunning = false, anotherTaskAhead = ahead))
    }

    @Test
    fun notYetWaiting_doesNotInventQueueSentenceDuringGap() {
        val ahead = InboxTriageRefreshTipPolicy.stabilizeWaitingBehindOtherTasks(
            wasWaiting = false,
            triageExecuting = false,
            snapshotAhead = false,
            triageCardPresent = true,
        )
        assertNull(InboxTriageRefreshTipPolicy.listTip(triageRunning = false, anotherTaskAhead = ahead))
    }

    @Test
    fun snapshotStillAhead_keepsWaitingEvenWithoutPriorHold() {
        val ahead = InboxTriageRefreshTipPolicy.stabilizeWaitingBehindOtherTasks(
            wasWaiting = false,
            triageExecuting = false,
            snapshotAhead = true,
            triageCardPresent = true,
        )
        assertEquals(
            "将在其他任务完成后刷新分流",
            InboxTriageRefreshTipPolicy.listTip(triageRunning = false, anotherTaskAhead = ahead),
        )
    }
}
