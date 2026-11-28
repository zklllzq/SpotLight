package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

import com.xmankevin.lightspot.data.llm.orchestration.AiInsightBatchScheduler
import com.xmankevin.lightspot.data.llm.orchestration.shouldYieldInsightCloudLeaseWhileAwaitingTriage
class AiInsightCloudLeasePreemptGuardTest {

    @Test
    fun skipMergeWithoutBump_stillPreemptsCloudLease() {
        assertTrue(
            shouldYieldInsightCloudLeaseWhileAwaitingTriage(
                triageBlockingInQueue = true,
                holdsCloudLease = true,
            ),
        )
        assertFalse(
            shouldYieldInsightCloudLeaseWhileAwaitingTriage(
                triageBlockingInQueue = true,
                holdsCloudLease = false,
            ),
        )
        assertFalse(
            shouldYieldInsightCloudLeaseWhileAwaitingTriage(
                triageBlockingInQueue = false,
                holdsCloudLease = true,
            ),
        )
    }

    @Test
    fun scheduler_preemptsOnSkipMergeNotOnlyOnBump() {
        val scheduler = SourceGuard.readFamily("data/llm/orchestration/AiInsightBatchScheduler.kt")
        val bumpBlock = scheduler.substringAfter("if (scheduleDecision.shouldBumpBatchGeneration)")
            .substringBefore("if (scheduleDecision.shouldPreemptInsightForIncomingTriage)")
        assertFalse(
            "抢占不得再塞进 bump 代际分支，否则候选 key 未变时租约悬挂",
            bumpBlock.hasCode("preemptRunningInsightForIncomingTriage()"),
        )
        assertTrue(scheduler.hasCode("if (scheduleDecision.shouldPreemptInsightForIncomingTriage)"))
        val preemptBlock = scheduler.substringAfter("if (scheduleDecision.shouldPreemptInsightForIncomingTriage)")
            .substringBefore("if (scheduleDecision.shouldSkipQueueMerge)")
        assertTrue(preemptBlock.hasCode("preemptRunningInsightForIncomingTriage()"))
        val awaitFn = scheduler.let { KotlinAst.functionTail(it, "awaitTriageBeforeItem") }
        assertTrue(awaitFn.hasCode("shouldYieldInsightCloudLeaseWhileAwaitingTriage"))
        assertTrue(awaitFn.hasCode("foregroundTaskExecutor.releaseTurn(batchId)"))
    }

    private fun locate(relative: String): File {
        val candidates = listOf(File(relative), File("../$relative"))
        return candidates.firstOrNull { it.isFile } ?: error("找不到 $relative")
    }
}
