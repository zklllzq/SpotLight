package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.llm.inference.taskEnqueued
import com.xmankevin.lightspot.data.llm.orchestration.AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 依赖链入队与前序出队的竞态：前序已出队时入队的后继不得挂上永远等不到的依赖，
 * 且必须走与「前序出队」相同的续跑通知（否则速览卡「排队中」无人执行）。
 */
@RunWith(RobolectricTestRunner::class)
class InferenceTaskCoordinatorDepartedPredecessorTest {

    private val released = mutableListOf<Pair<String, List<InferenceTaskState>>>()

    private val coordinator = InferenceTaskCoordinator(
        historyStore = null,
        dependencyReleaseNotifier = { predId, _, dependents -> released += predId to dependents },
    )

    private fun enqueueInsightWaitingFor(triageId: String) = coordinator.taskEnqueued(
        taskId = "insight-1",
        taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
        backend = "云端",
        queuePosition = 1,
        dependencyPhase = AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE,
        insertAfterTaskId = triageId,
        dependencyPredecessorTaskId = triageId,
    )

    private fun insightCard() =
        coordinator.queueState.value.queuedTasks.single { it.taskId == "insight-1" }

    private fun enqueueTriage(id: String) = coordinator.taskEnqueued(
        taskId = id,
        taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
        backend = "云端",
        queuePosition = 0,
    )

    @Test
    fun predecessorAlreadyDeparted_enqueuesWithoutDependency_andNotifiesResume() {
        enqueueTriage("triage-gone")
        coordinator.taskCancelledNow("triage-gone")
        released.clear()

        enqueueInsightWaitingFor("triage-gone")

        val card = insightCard()
        assertNull(card.dependencyPhase)
        assertNull(card.dependencyPredecessorTaskId)
        assertEquals("排队中", card.phase)
        assertEquals(listOf("triage-gone"), released.map { it.first })
        assertEquals(listOf("insight-1"), released.single().second.map { it.taskId })
    }

    /** 先声明后入队是合法顺序（拓扑重排负责摆正），不得误判为前序已出队。 */
    @Test
    fun predecessorNotYetEnqueued_keepsDependency() {
        enqueueInsightWaitingFor("triage-later")

        assertEquals(AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE, insightCard().dependencyPhase)
        assertEquals("triage-later", insightCard().dependencyPredecessorTaskId)
        assertEquals(emptyList<String>(), released.map { it.first })
    }

    @Test
    fun predecessorAlive_keepsDependency_untilPredecessorLeavesQueue() {
        enqueueTriage("triage-1")
        enqueueInsightWaitingFor("triage-1")
        assertEquals(AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE, insightCard().dependencyPhase)
        assertEquals(emptyList<String>(), released.map { it.first })

        coordinator.taskCancelledNow("triage-1")

        assertNull(insightCard().dependencyPhase)
        assertEquals(listOf("triage-1"), released.map { it.first })
    }
}
