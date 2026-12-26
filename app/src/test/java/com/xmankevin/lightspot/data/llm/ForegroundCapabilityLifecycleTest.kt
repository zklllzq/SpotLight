package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.prefs.ModelChoice
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

import com.xmankevin.lightspot.data.llm.orchestration.ForegroundCapabilityLifecycle
import com.xmankevin.lightspot.data.llm.orchestration.ForegroundWorkResumeProvider
import com.xmankevin.lightspot.data.llm.orchestration.ForegroundWorkResumeRegistry
import com.xmankevin.lightspot.data.llm.inference.taskEnqueued
import com.xmankevin.lightspot.data.llm.inference.taskStarted
@RunWith(RobolectricTestRunner::class)
class ForegroundCapabilityLifecycleTest {

    private var insightStopCalled = false
    private var insightResumeCalled = false
    private var triageStopCalled = false
    private var profileStopCalled = false

    @Before
    fun setUp() {
        ForegroundWorkResumeRegistry.clearForTest()
        insightStopCalled = false
        insightResumeCalled = false
        triageStopCalled = false
        profileStopCalled = false
        registerTrackingProviders()
    }

    @After
    fun tearDown() {
        ForegroundWorkResumeRegistry.clearForTest()
    }

    private fun registerTrackingProviders() {
        ForegroundWorkResumeRegistry.register(
            object : ForegroundWorkResumeProvider {
                override val slot = ForegroundWorkSlot.HomeAiInsight
                override suspend fun hasPendingWork(): Boolean = false
                override suspend fun resumePendingAfterBlockingWork(reason: String) = Unit
                override suspend fun stopForCapabilityDisabled() {
                    insightStopCalled = true
                }
                override suspend fun resumeAfterCapabilityReEnabled() {
                    insightResumeCalled = true
                }
            },
        )
        ForegroundWorkResumeRegistry.register(
            object : ForegroundWorkResumeProvider {
                override val slot = ForegroundWorkSlot.HomeInboxTriage
                override suspend fun hasPendingWork(): Boolean = false
                override suspend fun resumePendingAfterBlockingWork(reason: String) = Unit
                override suspend fun stopForCapabilityDisabled() {
                    triageStopCalled = true
                }
            },
        )
        ForegroundWorkResumeRegistry.register(
            object : ForegroundWorkResumeProvider {
                override val slot = ForegroundWorkSlot.HomeAiProfile
                override suspend fun hasPendingWork(): Boolean = false
                override suspend fun resumePendingAfterBlockingWork(reason: String) = Unit
                override suspend fun stopForCapabilityDisabled() {
                    profileStopCalled = true
                }
            },
        )
    }

    @Test
    fun onModelChoiceApplied_toDisabled_invokesBatchStopForInsight() = runTest {
        ForegroundCapabilityLifecycle.onModelChoiceApplied(
            capability = AiCapability.ARTICLE_QUICK_READ,
            previousChoice = ModelChoice.ON_DEVICE_WHEN_OFFLINE,
            newChoice = ModelChoice.DISABLED,
        )
        assertTrue(insightStopCalled)
        assertFalse(insightResumeCalled)
    }

    @Test
    fun onModelChoiceApplied_reEnable_invokesBatchResumeForInsight() = runTest {
        ForegroundCapabilityLifecycle.onModelChoiceApplied(
            capability = AiCapability.ARTICLE_QUICK_READ,
            previousChoice = ModelChoice.DISABLED,
            newChoice = ModelChoice.ON_DEVICE_WHEN_OFFLINE,
        )
        assertTrue(insightResumeCalled)
        assertFalse(insightStopCalled)
    }

    @Test
    fun onModelChoiceApplied_sameChoice_noOp() = runTest {
        ForegroundCapabilityLifecycle.onModelChoiceApplied(
            capability = AiCapability.ARTICLE_QUICK_READ,
            previousChoice = ModelChoice.DISABLED,
            newChoice = ModelChoice.DISABLED,
        )
        ForegroundCapabilityLifecycle.onModelChoiceApplied(
            capability = AiCapability.ARTICLE_QUICK_READ,
            previousChoice = ModelChoice.CLOUD_ONLY,
            newChoice = ModelChoice.ON_DEVICE_WHEN_OFFLINE,
        )
        assertFalse(insightStopCalled)
        assertFalse(insightResumeCalled)
    }

    @Test
    fun onCapabilityDisabled_routesToCorrectBatchSlot() = runTest {
        ForegroundCapabilityLifecycle.onCapabilityDisabled(AiCapability.HOME_INBOX_TRIAGE)
        assertTrue(triageStopCalled)
        assertFalse(insightStopCalled)
        assertFalse(profileStopCalled)

        triageStopCalled = false
        ForegroundCapabilityLifecycle.onCapabilityDisabled(AiCapability.AI_USER_PROFILE)
        assertTrue(profileStopCalled)
        assertFalse(triageStopCalled)
    }

    @Test
    fun onCapabilityDisabled_perItemCapability_doesNotStopBatchProviders() = runTest {
        ForegroundCapabilityLifecycle.onCapabilityDisabled(AiCapability.TRANSLATION)
        assertFalse(insightStopCalled)
        assertFalse(triageStopCalled)
        assertFalse(profileStopCalled)
    }

    @Test
    fun evictPerItemTasksForDisabledCapability_removesTranslationNotBatchInsight() {
        val coordinator = InferenceTaskCoordinator(historyStore = null)
        coordinator.taskEnqueued(
            taskId = "insight-batch",
            taskType = InferenceTaskCoordinator.TASK_TYPE_AI_INSIGHT,
            backend = "端侧",
            queuePosition = 1,
        )
        coordinator.taskEnqueued(
            taskId = "translate-1",
            taskType = "翻译",
            backend = "云端",
            queuePosition = 2,
        )
        coordinator.evictPerItemTasksForDisabledCapabilityNow(AiCapability.ARTICLE_QUICK_READ)
        val afterInsightEvict = coordinator.queueState.value.queuedTasks.map { it.taskId }
        assertEquals(listOf("insight-batch", "translate-1"), afterInsightEvict)

        coordinator.evictPerItemTasksForDisabledCapabilityNow(AiCapability.TRANSLATION)
        val afterTranslationEvict = coordinator.queueState.value.queuedTasks.map { it.taskId }
        assertEquals(listOf("insight-batch"), afterTranslationEvict)
    }

    @Test
    fun stopInboxTriageBatchForCapabilityDisabled_queuedOnly_clearsCard() = runTest {
        val coordinator = InferenceTaskCoordinator(historyStore = null)
        coordinator.taskEnqueued(
            taskId = "triage-queued",
            taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
            backend = "云端",
            queuePosition = 1,
        )
        stopInboxTriageBatchForCapabilityDisabledWith(coordinator)
        assertTrue(coordinator.queueState.value.queuedTasks.isEmpty())
        assertTrue(coordinator.queueState.value.runningTasks.isEmpty())
    }

    @Test
    fun stopInboxTriageBatchForCapabilityDisabled_running_marksCancellingWithoutImmediateEvict() = runTest {
        val coordinator = InferenceTaskCoordinator(historyStore = null)
        coordinator.taskEnqueued(
            taskId = "triage-running",
            taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
            backend = "云端",
            queuePosition = 0,
        )
        coordinator.taskStarted("triage-running", "生成中")
        stopInboxTriageBatchForCapabilityDisabledWith(coordinator)
        val task = coordinator.queueState.value.runningTasks.firstOrNull()
            ?: coordinator.queueState.value.queuedTasks.firstOrNull()
        assertEquals("triage-running", task?.taskId)
        assertEquals("停止中", task?.phase)
    }

    @Test
    fun updatePhase_doesNotOverwriteCancellingInboxTriage() {
        val coordinator = InferenceTaskCoordinator(historyStore = null)
        coordinator.taskEnqueued(
            taskId = "triage-cancel-phase",
            taskType = InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE,
            backend = "云端",
            queuePosition = 0,
        )
        coordinator.taskStarted("triage-cancel-phase", "分流中 3/19")
        coordinator.markForegroundTaskCancelling("triage-cancel-phase")
        coordinator.updatePhase("triage-cancel-phase", "分流中 4/19")
        coordinator.updatePhase("triage-cancel-phase", "整理专题")
        val task = coordinator.queueState.value.runningTasks.firstOrNull()
            ?: coordinator.queueState.value.queuedTasks.firstOrNull()
        assertEquals(InferenceTaskState.PHASE_CANCELLING, task?.phase)
        assertTrue(coordinator.isForegroundTaskCancelling("triage-cancel-phase"))
    }

    /**
     * 测试专用：复刻 [stopInboxTriageBatchForCapabilityDisabled] 协调器分支，避免单测依赖 [AppContainer] init。
     */
    private suspend fun stopInboxTriageBatchForCapabilityDisabledWith(coordinator: InferenceTaskCoordinator) {
        val targets = coordinator.queueState.value.let { q ->
            (q.runningTasks + q.queuedTasks).filter {
                it.taskType == InferenceTaskCoordinator.TASK_TYPE_INBOX_TRIAGE
            }
        }
        if (targets.isEmpty()) return
        val activeIds = coordinator.snapshotActiveTaskIds()
        for (task in targets) {
            coordinator.ensureWorkTerminalSnapshot(task.taskId)
            val isRunning = task.taskId in activeIds ||
                task.status == InferenceTaskState.TaskStatus.Running
            if (isRunning) {
                coordinator.markForegroundTaskCancelling(task.taskId)
            } else {
                coordinator.taskCancelledNow(task.taskId)
            }
        }
    }
}
