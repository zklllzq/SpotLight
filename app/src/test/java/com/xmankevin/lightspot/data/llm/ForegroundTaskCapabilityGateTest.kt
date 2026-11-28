package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.ui.screens.INBOX_TRIAGE_WAITING_FOR_PROFILE_PHASE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.orchestration.AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE
import com.xmankevin.lightspot.data.llm.orchestration.ForegroundTaskCapabilityGate
import com.xmankevin.lightspot.data.llm.orchestration.HomeForegroundPipeline
import com.xmankevin.lightspot.data.llm.orchestration.foregroundWorkSlotForCapability
class ForegroundTaskCapabilityGateTest {

    @Test
    fun capabilityForTaskType_mapsKnownLabels() {
        assertEquals(AiCapability.ARTICLE_QUICK_READ, ForegroundTaskCapabilityGate.capabilityForTaskType("AI 速览"))
        assertEquals(AiCapability.HOME_INBOX_TRIAGE, ForegroundTaskCapabilityGate.capabilityForTaskType("AI 分流"))
        assertEquals(AiCapability.PODCAST, ForegroundTaskCapabilityGate.capabilityForTaskType("每日播客"))
        assertNull(ForegroundTaskCapabilityGate.capabilityForTaskType("后台预向量化"))
    }

    @Test
    fun foregroundWorkSlotForCapability_mapsBatchSlots() {
        assertEquals(ForegroundWorkSlot.HomeAiInsight, foregroundWorkSlotForCapability(AiCapability.ARTICLE_QUICK_READ))
        assertEquals(ForegroundWorkSlot.HomeInboxTriage, foregroundWorkSlotForCapability(AiCapability.HOME_INBOX_TRIAGE))
        assertEquals(ForegroundWorkSlot.HomeAiProfile, foregroundWorkSlotForCapability(AiCapability.AI_USER_PROFILE))
        assertNull(foregroundWorkSlotForCapability(AiCapability.TRANSLATION))
    }

    @Test
    fun isTaskBlockedByDisabledCapability_blocksMappedTypes() {
        val disabled = setOf(AiCapability.ARTICLE_QUICK_READ)
        val checker: (AiCapability) -> Boolean = { it in disabled }
        assertTrue(
            ForegroundTaskCapabilityGate.isTaskBlockedByDisabledCapability(
                InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
                checker,
            ),
        )
        assertFalse(
            ForegroundTaskCapabilityGate.isTaskBlockedByDisabledCapability(
                InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
                checker,
            ),
        )
    }

    @Test
    fun filterEnabledChainTasks_removesDisabledInsight() {
        val profile = InferenceTaskState(
            taskId = "p1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE,
            status = InferenceTaskState.TaskStatus.Queued,
            phase = "排队中",
            backend = "云端",
        )
        val triage = InferenceTaskState(
            taskId = "t1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
            status = InferenceTaskState.TaskStatus.Queued,
            phase = INBOX_TRIAGE_WAITING_FOR_PROFILE_PHASE,
            backend = "云端",
            dependencyPredecessorTaskId = "p1",
        )
        val insight = InferenceTaskState(
            taskId = "i1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
            status = InferenceTaskState.TaskStatus.Queued,
            phase = AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE,
            backend = "端侧",
            dependencyPredecessorTaskId = "t1",
        )
        val filtered = ForegroundTaskCapabilityGate.filterEnabledChainTasks(
            listOf(profile, triage, insight),
        ) { it == AiCapability.ARTICLE_QUICK_READ }
        assertEquals(2, filtered.size)
        assertEquals(InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE, filtered.last().taskType)
    }

    @Test
    fun rewireDependencyPredecessors_linksTriageAfterProfileWhenInsightRemoved() {
        val profile = InferenceTaskState(
            taskId = "p1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_USER_PROFILE,
            status = InferenceTaskState.TaskStatus.Queued,
            phase = "排队中",
            backend = "云端",
        )
        val triage = InferenceTaskState(
            taskId = "t1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
            status = InferenceTaskState.TaskStatus.Queued,
            phase = AI_INSIGHT_WAITING_FOR_TRIAGE_PHASE,
            backend = "云端",
        )
        val rewired = ForegroundTaskCapabilityGate.rewireDependencyPredecessors(listOf(profile, triage))
        assertEquals("p1", rewired[1].dependencyPredecessorTaskId)
        assertEquals(INBOX_TRIAGE_WAITING_FOR_PROFILE_PHASE, rewired[1].dependencyPhase)
    }

    @Test
    fun homeInboxDependencyChainRequest_omitsInsightWhenNull() {
        val triage = InferenceTaskState(
            taskId = "t1",
            taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
            status = InferenceTaskState.TaskStatus.Queued,
            phase = "排队中",
            backend = "云端",
        )
        val request = HomeForegroundPipeline.homeInboxDependencyChainRequest(null, triage, insightTask = null)
        assertEquals(1, request.chain.size)
        assertFalse(ForegroundWorkSlot.HomeAiInsight in request.replaceSlots)
    }
}
