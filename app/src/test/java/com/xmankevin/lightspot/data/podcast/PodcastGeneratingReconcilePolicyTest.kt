package com.xmankevin.lightspot.data.podcast

import com.xmankevin.lightspot.data.llm.InterruptedTaskDescriptor
import com.xmankevin.lightspot.data.prefs.ModelSlot
import com.xmankevin.lightspot.data.prefs.PodcastEntry
import com.xmankevin.lightspot.data.prefs.PodcastStatus
import com.xmankevin.lightspot.data.prefs.PodcastStyle
import com.xmankevin.lightspot.data.prefs.PodcastType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastGeneratingReconcilePolicyTest {

    @Test
    fun activeCoordinatorTask_keepsGenerating() {
        val decision = PodcastGeneratingReconcilePolicy.decide(
            entry = generatingEntry(startedAt = 1_000L),
            activeTaskIds = setOf("pod-1"),
            interruptedByTaskId = emptyMap(),
            nowMs = 1_000L + PodcastGeneratingReconcilePolicy.GRACE_MS + 1,
        )
        assertFalse(decision.markFailed)
    }

    @Test
    fun interruptedSnapshot_marksFailedWithSameReasonWithoutWaitingGrace() {
        val decision = PodcastGeneratingReconcilePolicy.decide(
            entry = generatingEntry(startedAt = 5_000L),
            activeTaskIds = emptySet(),
            interruptedByTaskId = mapOf(
                "pod-1" to InterruptedTaskDescriptor(
                    taskId = "pod-1",
                    slot = ModelSlot.SUMMARY,
                    taskType = "文章播客",
                    articleTitle = "标题",
                    articleLink = "https://example.com/a",
                    failureType = "CRASH_RECOVERED",
                    failureReason = "应用异常退出或进程被杀，任务已中断",
                    failedAt = 5_100L,
                ),
            ),
            nowMs = 5_100L,
        )
        assertTrue(decision.markFailed)
        assertEquals("应用异常退出或进程被杀，任务已中断", decision.failureReason)
    }

    @Test
    fun missingQueueAndSnapshot_waitsGraceThenFails() {
        val startedAt = 10_000L
        val duringGrace = PodcastGeneratingReconcilePolicy.decide(
            entry = generatingEntry(startedAt = startedAt),
            activeTaskIds = emptySet(),
            interruptedByTaskId = emptyMap(),
            nowMs = startedAt + PodcastGeneratingReconcilePolicy.GRACE_MS - 1,
        )
        assertFalse(duringGrace.markFailed)

        val afterGrace = PodcastGeneratingReconcilePolicy.decide(
            entry = generatingEntry(startedAt = startedAt),
            activeTaskIds = emptySet(),
            interruptedByTaskId = emptyMap(),
            nowMs = startedAt + PodcastGeneratingReconcilePolicy.GRACE_MS,
        )
        assertTrue(afterGrace.markFailed)
        assertEquals(PodcastGeneratingReconcilePolicy.FALLBACK_REASON, afterGrace.failureReason)
    }

    private fun generatingEntry(startedAt: Long) = PodcastEntry(
        id = "pod-1",
        type = PodcastType.ARTICLE,
        style = PodcastStyle.SINGLE_NARRATE,
        title = "标题",
        status = PodcastStatus.GENERATING,
        createdAt = startedAt,
        generationStartedAt = startedAt,
        articleLink = "https://example.com/a",
    )
}
