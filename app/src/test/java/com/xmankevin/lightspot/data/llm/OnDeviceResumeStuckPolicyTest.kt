package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.policy.OnDeviceResumeStuckPolicy
class OnDeviceResumeStuckPolicyTest {

    private val nowMs = 1_700_000_000_000L

    @Test
    fun openClChunkCompile_isNotStuckAfterMinutesWithoutPhase() {
        val decision = OnDeviceResumeStuckPolicy.decide(
            residencyEnabled = false,
            taskType = InferenceTaskCoordinator.TASK_TYPE_OPENCL_CHUNK_COMPILE,
            lastProgressUpdateMs = nowMs - 196_000L,
            nowMs = nowMs,
        )
        assertEquals(OnDeviceResumeStuckPolicy.Decision.SKIP_LONG_NATIVE_COMPILE, decision)
        assertFalse(OnDeviceResumeStuckPolicy.shouldCancelCurrent(decision))
    }

    @Test
    fun generateTask_stillCancelledWhenProgressFrozenPastThreshold() {
        val decision = OnDeviceResumeStuckPolicy.decide(
            residencyEnabled = false,
            taskType = "文章翻译",
            lastProgressUpdateMs = nowMs - 196_000L,
            nowMs = nowMs,
        )
        assertEquals(OnDeviceResumeStuckPolicy.Decision.CANCEL_STUCK, decision)
        assertTrue(OnDeviceResumeStuckPolicy.shouldCancelCurrent(decision))
    }

    @Test
    fun generateTask_withinThreshold_isNotCancelled() {
        val decision = OnDeviceResumeStuckPolicy.decide(
            residencyEnabled = false,
            taskType = "文章摘要",
            lastProgressUpdateMs = nowMs - 30_000L,
            nowMs = nowMs,
        )
        assertEquals(OnDeviceResumeStuckPolicy.Decision.SKIP_WITHIN_THRESHOLD, decision)
        assertFalse(OnDeviceResumeStuckPolicy.shouldCancelCurrent(decision))
    }

    @Test
    fun residencyEnabled_skipsCancelEvenIfProgressFrozen() {
        val decision = OnDeviceResumeStuckPolicy.decide(
            residencyEnabled = true,
            taskType = "文章摘要",
            lastProgressUpdateMs = nowMs - 196_000L,
            nowMs = nowMs,
        )
        assertEquals(OnDeviceResumeStuckPolicy.Decision.SKIP_RESIDENCY, decision)
        assertFalse(OnDeviceResumeStuckPolicy.shouldCancelCurrent(decision))
    }

    @Test
    fun heartbeatShorterThanStuckThreshold() {
        assertTrue(
            OnDeviceResumeStuckPolicy.OPENCL_CHUNK_COMPILE_HEARTBEAT_MS <
                OnDeviceResumeStuckPolicy.APP_RESUMED_STUCK_THRESHOLD_MS,
        )
    }

    @Test
    fun queueResumeUsesPolicy_importWarmupDoesNotFailDeploy() {
        val queue = readMain("data/llm/OnDeviceTaskQueue.kt")
        val onAppResumed = queue.let { KotlinAst.functionTail(it, "onAppResumed") }
        assertTrue(
            "onAppResumed 须走 OnDeviceResumeStuckPolicy",
            onAppResumed.hasCode("OnDeviceResumeStuckPolicy.decide("),
        )
        assertTrue(
            onAppResumed.hasCode("OnDeviceResumeStuckPolicy.shouldCancelCurrent("),
        )
        assertFalse(
            "阈值不得再在 Queue 内单独硬判",
            onAppResumed.hasCode("APP_RESUMED_STUCK_THRESHOLD_MS"),
        )

        val router = readMain("data/llm/engine/LlmOpenClWarmup.kt")
        val warmup = router.let { KotlinAst.functionTail(it, "openClSerialChunkWarmupForImport") }
        assertTrue(warmup.hasCode("warmupOpenClChunkSizeWithHeartbeat"))
        assertTrue(warmup.hasText("error:cancelled:"))
        assertFalse(
            "导入预编译取消不得再 throw CancellationException 打崩 deploy",
            warmup.hasCode("throw e"),
        )

        val manager = readMain("data/llm/OnDeviceLlmManager.kt")
        val bestEffort = manager.let { KotlinAst.functionTail(it, "runOpenClChunkWarmupBestEffortForSummaryImport") }
        assertTrue(bestEffort.hasCode("CancellationException"))
        assertTrue(bestEffort.hasText("import continues"))
        assertTrue(
            "编译失败/取消不得阻断导入",
            bestEffort.hasText("导入仍应成功") || bestEffort.hasText("import continues"),
        )
    }

    private fun readMain(relative: String): String = SourceGuard.read(relative)

}
