package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.orchestration.AiInsightScheduleTrigger
import com.xmankevin.lightspot.data.llm.orchestration.HomeForegroundPipeline
import com.xmankevin.lightspot.data.llm.orchestration.isInboxTriageTerminalBatchResumeReason
import com.xmankevin.lightspot.data.llm.orchestration.mergeInsightPendingQueue
class AiInsightScheduleOrchestrationTest {

    private fun item(link: String) = FeedItem(
        title = link,
        link = link,
        description = "",
        pubDate = "",
        source = "test",
    )

    private fun itemWithFirstSeen(link: String, firstSeenAt: Long) = FeedItem(
        title = link,
        link = link,
        description = "",
        pubDate = "",
        source = "test",
        firstSeenAt = firstSeenAt,
    )

    @Test
    fun mergeInsightPendingQueue_doesNotPreserveSkipOnlyExisting() {
        val existing = listOf(item("a"), item("b"))
        val result = mergeInsightPendingQueue(
            existingPending = existing,
            newPending = emptyList(),
            skipLinks = setOf("a", "b"),
            processedLinks = emptySet(),
            preserveWhenEligibleEmpty = true,
        )
        assertFalse(result.preservedExisting)
        assertTrue(result.queueEmpty)
        assertTrue(result.merged.isEmpty())
    }

    @Test
    fun mergeInsightPendingQueue_newPendingFilteredBySkipBucket() {
        val pending = (1..3).map { item("link$it") }
        val result = mergeInsightPendingQueue(
            existingPending = pending,
            newPending = pending,
            skipLinks = pending.map { it.link }.toSet(),
            processedLinks = emptySet(),
            preserveWhenEligibleEmpty = true,
        )
        assertTrue(result.queueEmpty)
        assertTrue(result.merged.isEmpty())
    }

    @Test
    fun mergeInsightPendingQueue_filtersSkipFromExistingOnly() {
        val result = mergeInsightPendingQueue(
            existingPending = listOf(item("keep"), item("skip")),
            newPending = emptyList(),
            skipLinks = setOf("skip"),
            processedLinks = emptySet(),
            preserveWhenEligibleEmpty = true,
        )
        assertFalse(result.preservedExisting)
        assertFalse(result.queueEmpty)
        assertEquals(listOf("keep"), result.merged.map { it.link })
    }

    @Test
    fun mergeInsightPendingQueue_rebuildsWhenEligibleNonEmpty() {
        val result = mergeInsightPendingQueue(
            existingPending = listOf(item("old")),
            newPending = listOf(item("new")),
            skipLinks = emptySet(),
            processedLinks = emptySet(),
            preserveWhenEligibleEmpty = true,
        )
        assertFalse(result.preservedExisting)
        assertFalse(result.queueEmpty)
        assertEquals(setOf("old", "new"), result.merged.map { it.link }.toSet())
    }

    @Test
    fun triageHandoff_bypassesTriageQueueGateInPipeline() {
        val decision = HomeForegroundPipeline.evaluateInsightSchedule(
            triageCandidateKey = "a",
            lastAutoBumpKey = "b",
            triageRunning = true,
            triageCapabilityDisabled = false,
            triageBlockingWorker = true,
            insightWorkerActive = false,
            queueEmptyAfterMerge = false,
            shouldStartWorker = true,
            trigger = AiInsightScheduleTrigger.TriageHandoff,
        )
        assertFalse(decision.shouldWaitForTriage)
        assertTrue(decision.shouldStartWorker)
    }

    @Test
    fun triggerMerge_prefersTriageHandoff() {
        val merged = AiInsightScheduleTrigger.FeedUpdate.mergeWith(AiInsightScheduleTrigger.TriageHandoff)
        assertEquals(AiInsightScheduleTrigger.TriageHandoff, merged)
    }

    @Test
    fun terminalBatchReason_ignoredForTriageResume() {
        assertTrue(isInboxTriageTerminalBatchResumeReason("batch-foreground-stats"))
        assertTrue(isInboxTriageTerminalBatchResumeReason("finish-foreground-work-batch"))
        assertTrue(isInboxTriageTerminalBatchResumeReason("cloud-queue-task-end"))
        assertTrue(isInboxTriageTerminalBatchResumeReason("on-device-queue-task-end"))
        assertTrue(isInboxTriageTerminalBatchResumeReason("ai-summary-task-end"))
        assertFalse(isInboxTriageTerminalBatchResumeReason("dependency-released-from-x"))
        assertFalse(isInboxTriageTerminalBatchResumeReason("user-force"))
    }

    // --- R9: merge 重新过 24h 窗口 ---

    private val r9NowMs = 1_000_000_000_000L
    private val r9WindowMs = 24L * 60L * 60L * 1000L
    private val r9Within24h: (FeedItem) -> Boolean = { item ->
        val t = item.firstSeenAt
        t > 0L && r9NowMs - t in 0..r9WindowMs
    }

    @Test
    fun mergeInsightPendingQueue_r9_carriedOverAgedPast24hDropped() {
        val aged = itemWithFirstSeen("aged", r9NowMs - 25L * 60 * 60 * 1000)
        val result = mergeInsightPendingQueue(
            existingPending = listOf(aged),
            newPending = emptyList(),
            skipLinks = emptySet(),
            processedLinks = emptySet(),
            preserveWhenEligibleEmpty = true,
            withinTimeWindow = r9Within24h,
        )
        assertTrue(result.queueEmpty)
        assertTrue(result.merged.isEmpty())
    }

    @Test
    fun mergeInsightPendingQueue_r9_carriedOverWithin24hPreserved() {
        val fresh = itemWithFirstSeen("fresh", r9NowMs - 10L * 60 * 60 * 1000)
        val result = mergeInsightPendingQueue(
            existingPending = listOf(fresh),
            newPending = emptyList(),
            skipLinks = emptySet(),
            processedLinks = emptySet(),
            preserveWhenEligibleEmpty = true,
            withinTimeWindow = r9Within24h,
        )
        assertFalse(result.queueEmpty)
        assertEquals(listOf("fresh"), result.merged.map { it.link })
    }

    @Test
    fun mergeInsightPendingQueue_r9_newPendingAgedPast24hDropped() {
        val agedNew = itemWithFirstSeen("agedNew", r9NowMs - 25L * 60 * 60 * 1000)
        val result = mergeInsightPendingQueue(
            existingPending = emptyList(),
            newPending = listOf(agedNew),
            skipLinks = emptySet(),
            processedLinks = emptySet(),
            preserveWhenEligibleEmpty = false,
            withinTimeWindow = r9Within24h,
        )
        assertTrue(result.queueEmpty)
        assertTrue(result.merged.isEmpty())
    }

    @Test
    fun mergeInsightPendingQueue_r9_mixedAgedExistingAndFreshNew() {
        val aged = itemWithFirstSeen("aged", r9NowMs - 25L * 60 * 60 * 1000)
        val freshNew = itemWithFirstSeen("freshNew", r9NowMs - 1L * 60 * 60 * 1000)
        val result = mergeInsightPendingQueue(
            existingPending = listOf(aged),
            newPending = listOf(freshNew),
            skipLinks = emptySet(),
            processedLinks = emptySet(),
            preserveWhenEligibleEmpty = false,
            withinTimeWindow = r9Within24h,
        )
        assertFalse(result.queueEmpty)
        assertEquals(listOf("freshNew"), result.merged.map { it.link })
    }

    @Test
    fun mergeInsightPendingQueue_r9_nullWithinTimeWindowNoFilterBackwardCompat() {
        val noFirstSeen = item("legacy")
        val result = mergeInsightPendingQueue(
            existingPending = listOf(noFirstSeen),
            newPending = emptyList(),
            skipLinks = emptySet(),
            processedLinks = emptySet(),
            preserveWhenEligibleEmpty = true,
            withinTimeWindow = null,
        )
        assertFalse(result.queueEmpty)
        assertEquals(listOf("legacy"), result.merged.map { it.link })
    }

    // --- ArticleBodyCached trigger（全文落盘后驱动速览重判） ---

    @Test
    fun articleBodyCached_doesNotBypassTriageQueueGate() {
        // ArticleBodyCached 与 FeedUpdate 同语义：不绕过分流队列门控，triage blocking 时等待。
        val decision = HomeForegroundPipeline.evaluateInsightSchedule(
            triageCandidateKey = "a",
            lastAutoBumpKey = "b",
            triageRunning = true,
            triageCapabilityDisabled = false,
            triageBlockingWorker = true,
            insightWorkerActive = false,
            queueEmptyAfterMerge = false,
            shouldStartWorker = true,
            trigger = AiInsightScheduleTrigger.ArticleBodyCached,
        )
        assertTrue(decision.shouldWaitForTriage)
        assertFalse(decision.shouldStartWorker)
    }

    @Test
    fun triggerMerge_articleBodyCachedYieldsToTriageHandoff() {
        // TriageHandoff 优先级最高。
        val merged = AiInsightScheduleTrigger.ArticleBodyCached.mergeWith(AiInsightScheduleTrigger.TriageHandoff)
        assertEquals(AiInsightScheduleTrigger.TriageHandoff, merged)
    }

    @Test
    fun triggerMerge_articleBodyCachedBeatsFeedUpdate() {
        // ArticleBodyCached(priority=1) 高于 FeedUpdate(priority=0)，coalesce 时取 ArticleBodyCached。
        val merged = AiInsightScheduleTrigger.FeedUpdate.mergeWith(AiInsightScheduleTrigger.ArticleBodyCached)
        assertEquals(AiInsightScheduleTrigger.ArticleBodyCached, merged)
    }

    @Test
    fun fromResumeReason_mapsArticleBodyCachedReason() {
        assertEquals(
            AiInsightScheduleTrigger.ArticleBodyCached,
            AiInsightScheduleTrigger.fromResumeReason("article-body-cached:link=x"),
        )
    }

    @Test
    fun fromResumeReason_dependencyReleasedStillMapped() {
        assertEquals(
            AiInsightScheduleTrigger.DependencyReleased,
            AiInsightScheduleTrigger.fromResumeReason("dependency-released-from-y"),
        )
    }

    @Test
    fun mergeInsightPendingQueue_articleBodyCached_reconsiderBecomesPending() {
        // 模拟 belowThreshold→pending：之前因正文未缓存被跳过的 item，全文落盘后作为 newPending 进入 merge。
        val reconsidered = itemWithFirstSeen("reconsider", r9NowMs - 1L * 60 * 60 * 1000)
        val result = mergeInsightPendingQueue(
            existingPending = emptyList(),
            newPending = listOf(reconsidered),
            skipLinks = emptySet(),
            processedLinks = emptySet(),
            preserveWhenEligibleEmpty = false,
            withinTimeWindow = r9Within24h,
        )
        assertFalse(result.queueEmpty)
        assertEquals(listOf("reconsider"), result.merged.map { it.link })
    }
}
