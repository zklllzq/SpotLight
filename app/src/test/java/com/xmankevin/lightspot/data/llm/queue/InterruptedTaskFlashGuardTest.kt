package com.xmankevin.lightspot.data.llm.queue

import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import org.junit.Assert.assertTrue
import org.junit.Test

class InterruptedTaskFlashGuardTest {

    @Test
    fun removeAll_doesNotClearPendingImmediatelyAfterStoreWrite() {
        val source = SourceGuard.repoFile(
            "app/src/main/java/com/xmankevin/lightspot/data/llm/queue/OnDeviceInterruptedTaskLedger.kt",
        ).readCode()
        val body = KotlinAst.functionTail(source, "removeAllAndAwait")
        assertTrue(body.hasCode("InterruptedTaskPendingRemovalStore.mark"))
        assertTrue(
            "落盘成功后须等中断列表流确认消失，不得立刻撤销隐藏",
            body.hasCode("removed.isFailure"),
        )
    }

    @Test
    fun listViewModel_acksPendingOnlyAfterInterruptedFlowUpdates() {
        val source = SourceGuard.repoFile(
            "app/src/main/java/com/xmankevin/lightspot/ui/screens/InferenceTaskListViewModel.kt",
        ).readCode()
        assertTrue(source.hasCode("acknowledgeAbsent"))
    }
}
