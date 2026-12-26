package com.xmankevin.lightspot.data.llm.queue

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InterruptedTaskCoordinatorOwnershipGuardTest {

    @Test
    fun queue_doesNotOwnInterruptedLedger() {
        val queue = SourceGuard.repoFile(
            "app/src/main/java/com/xmankevin/lightspot/data/llm/OnDeviceTaskQueue.kt",
        ).readCode()
        assertFalse(queue.hasCode("OnDeviceInterruptedTaskLedger"))
        assertFalse(queue.hasCode("interruptedLedger"))
        assertFalse(queue.hasCode("markEnqueued"))
    }

    @Test
    fun coordinator_marksSnapshotOnEnqueueAndSettlesOnFinish() {
        val coordinator = SourceGuard.repoFile(
            "app/src/main/java/com/xmankevin/lightspot/data/llm/InferenceTaskCoordinator.kt",
        ).readCode()
        assertTrue(coordinator.hasCode("OnDeviceInterruptedTaskLedger"))
        assertTrue(KotlinAst.functionTail(coordinator, "taskCancelled").hasCode("interruptedLedger.removeAndAwait"))

        val interrupt = SourceGuard.repoFile(
            "app/src/main/java/com/xmankevin/lightspot/data/llm/inference/InferenceTaskCoordinatorInterrupt.kt",
        ).readCode()
        assertTrue(KotlinAst.functionTail(interrupt, "markInterruptedSnapshot").hasCode("markEnqueued"))
        assertTrue(KotlinAst.functionTail(interrupt, "settleInterruptedSnapshot").hasCode("persistFailureAndAwait"))

        val enqueue = SourceGuard.repoFile(
            "app/src/main/java/com/xmankevin/lightspot/data/llm/inference/InferenceTaskCoordinatorEnqueue.kt",
        ).readCode()
        assertTrue(KotlinAst.functionTail(enqueue, "taskEnqueued").hasCode("markInterruptedSnapshot"))

        val chain = SourceGuard.repoFile(
            "app/src/main/java/com/xmankevin/lightspot/data/llm/inference/InferenceTaskCoordinatorStart.kt",
        ).readCode()
        assertTrue(KotlinAst.functionTail(chain, "enqueueDependencyChain").hasCode("markInterruptedSnapshot"))

        val finish = SourceGuard.repoFile(
            "app/src/main/java/com/xmankevin/lightspot/data/llm/inference/InferenceTaskCoordinatorFinish.kt",
        ).readCode()
        val finishBody = KotlinAst.functionTail(finish, "finishForegroundWork")
        assertTrue(finishBody.hasCode("writePerItemForegroundHistory"))
        assertTrue(finishBody.hasCode("settleInterruptedSnapshot"))
        assertTrue(finishBody.hasCode("removeActiveTaskId"))
        val historyAt = finishBody.indexOf("writePerItemForegroundHistory")
        val settleAt = finishBody.indexOf("settleInterruptedSnapshot")
        val dequeueAt = finishBody.indexOf("removeActiveTaskId")
        assertTrue("成功历史须在出队前写完", historyAt in 0 until dequeueAt)
        assertTrue("中断快照须在出队前结算完", settleAt in 0 until dequeueAt)
    }
}
