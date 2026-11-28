package com.xmankevin.lightspot.data.llm.prevec

import com.xmankevin.lightspot.data.llm.BackgroundPreVectorizationStatus
import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotInterestedPreVecSupportTest {

    private fun item(link: String, pubDate: String = "2020-01-01") = FeedItem(
        title = link,
        link = link,
        description = "d",
        pubDate = pubDate,
        source = "s",
    )

    @Test
    fun resolveNotInterestedConsolidationUiPatch_pendingAwaiting_showsPausedCard() {
        val patch = resolveNotInterestedConsolidationUiPatch(
            pending = true,
            scopeCount = 2,
            awaitingEncodeNonEmpty = true,
            mainLaneRunning = false,
            preVectorizationQueuedOrRunning = false,
        )
        assertFalse(patch.resetToDefault)
        assertEquals(2, patch.totalCount)
        assertEquals(BackgroundPreVectorizationStatus.Paused, patch.status)
        assertEquals(NI_CONSOLIDATION_PAUSE_WAIT_PREVEC, patch.failureReason)
    }

    @Test
    fun resolveNotInterestedConsolidationUiPatch_pendingMainLaneRunning_noNiEncode_notBlocked() {
        val patch = resolveNotInterestedConsolidationUiPatch(
            pending = true,
            scopeCount = 1,
            awaitingEncodeNonEmpty = false,
            mainLaneRunning = true,
            preVectorizationQueuedOrRunning = false,
        )
        assertEquals(null, patch.failureReason)
        // v14810 QA：无待编码、无阻塞时不得显示「已暂停」；待运行（NotStarted）
        assertEquals(BackgroundPreVectorizationStatus.NotStarted, patch.status)
    }

    @Test
    fun resolveNotInterestedConsolidationUiPatch_awaitingWhilePrevecQueued_showsWaitLaneNotWaitPrevec() {
        val patch = resolveNotInterestedConsolidationUiPatch(
            pending = true,
            scopeCount = 1,
            awaitingEncodeNonEmpty = true,
            mainLaneRunning = false,
            preVectorizationQueuedOrRunning = true,
        )
        assertEquals(NI_CONSOLIDATION_PAUSE_WAIT_LANE, patch.failureReason)
    }

    @Test
    fun resolveNotInterestedConsolidationUiPatch_capabilityDisabled_showsUnavailable() {
        // v14810 QA：AI 搜索（Embedding）关闭时不得显示「已暂停」，须诚实显示不可用+原因
        val patch = resolveNotInterestedConsolidationUiPatch(
            pending = true,
            scopeCount = 3,
            awaitingEncodeNonEmpty = true,
            mainLaneRunning = false,
            preVectorizationQueuedOrRunning = false,
            capabilityDisabled = true,
        )
        assertEquals(BackgroundPreVectorizationStatus.Unavailable, patch.status)
        assertEquals(NI_CONSOLIDATION_UNAVAILABLE_CAPABILITY, patch.failureReason)
    }

    @Test
    fun resolveNotInterestedConsolidationUiPatch_notPending_resets() {        val patch = resolveNotInterestedConsolidationUiPatch(
            pending = false,
            scopeCount = 0,
            awaitingEncodeNonEmpty = false,
            mainLaneRunning = false,
            preVectorizationQueuedOrRunning = false,
        )
        assertTrue(patch.resetToDefault)
    }

    @Test
    fun canRunNotInterestedCpuConsolidation_onlyBlockedByAwaitingEncode() {
        assertTrue(canRunNotInterestedCpuConsolidation(awaitingEncodeEmpty = true))
        assertFalse(canRunNotInterestedCpuConsolidation(awaitingEncodeEmpty = false))
    }

    @Test
    fun sortStandardPreVectorizeBatch_favoriteThenNiThenOthers() {
        val favorite = setOf("fav")
        val ni = setOf("ni")
        val sorted = sortStandardPreVectorizeBatch(
            listOf(item("other"), item("ni"), item("fav")),
            favoriteLinks = favorite,
            niPriorityLinks = ni,
        )
        assertEquals(listOf("fav", "ni", "other"), sorted.map { it.link })
    }

    @Test
    fun buildNiBoostItems_allAwaitingLinks() {
        val cached = listOf(item("a"), item("b"))
        val boost = buildNiBoostItems(
            cached = cached,
            awaitingEncodeLinks = setOf("a", "old"),
        )
        assertEquals(setOf("a"), boost.map { it.link }.toSet())
    }

    @Test
    fun buildNiBoostItems_includesPinnedOutsideCache() {
        val oldNi = item("old-ni", pubDate = "2020-01-01")
        val boost = buildNiBoostItems(
            cached = listOf(item("today")),
            awaitingEncodeLinks = setOf("old-ni", "today"),
            pinnedFeedItems = mapOf("old-ni" to oldNi),
        )
        assertEquals(setOf("old-ni", "today"), boost.map { it.link }.toSet())
    }

    @Test
    fun mergeStandardBatchNarrowed_includesNiBoostOutsideEligibleWindow() {
        val today = item("today", pubDate = "2099-01-01")
        val oldNi = item("old-ni", pubDate = "2020-01-01")
        val base = listOf(today)
        val merged = mergeStandardBatchNarrowed(base, listOf(oldNi))
        assertEquals(setOf("today", "old-ni"), merged.map { it.link }.toSet())
    }

    @Test
    fun shouldSkipStandardLaneEmptyCandidatesExit_whenNiAwaitingOnly() {
        assertTrue(
            shouldSkipStandardLaneEmptyCandidatesExit(
                candidatesEmpty = true,
                cachedEmpty = false,
                niAwaitingCount = 1,
            ),
        )
        assertFalse(
            shouldSkipStandardLaneEmptyCandidatesExit(
                candidatesEmpty = true,
                cachedEmpty = false,
                niAwaitingCount = 0,
            ),
        )
    }

    @Test
    fun effectiveStandardPendingCount_includesNiAwaiting() {
        assertEquals(3, effectiveStandardPendingCount(computedFromCandidates = 0, niAwaitingCount = 3))
        assertEquals(5, effectiveStandardPendingCount(computedFromCandidates = 5, niAwaitingCount = 2))
    }

    @Test
    fun additionalNiSnapshotUnvectorizedCount_usesAllAwaiting() {
        val extra = additionalNiSnapshotUnvectorizedCount(
            awaitingEncodeLinks = setOf("a", "b"),
            alreadyCountedLinks = setOf("a"),
        )
        assertEquals(1, extra)
    }

    @Test
    fun resolveNiBatchTargetLinks_priorityOnlyWhenRepoAwaitingEmpty() {
        val links = resolveNiBatchTargetLinks(
            awaitingEncodeLinks = emptySet(),
            niPriorityLinks = setOf("ni-only"),
        )
        assertEquals(setOf("ni-only"), links)
    }

    @Test
    fun planStandardBatchVectorization_niAwaiting_usesNiOnlyBatch() {
        val oldNi = item("old-ni", pubDate = "2020-01-01")
        val today = item("today", pubDate = "2099-01-01")
        val plan = planStandardBatchVectorization(
            regularUnvectorized = listOf(today),
            niBoostItems = listOf(oldNi),
            effectiveNiEncodeLinks = setOf("old-ni"),
            favoriteLinks = emptySet(),
            batchLimit = 5,
        )
        assertEquals(StandardBatchVectorizationMode.NI_PRIORITY_ONLY, plan.mode)
        assertEquals(listOf("old-ni"), plan.toVectorize.map { it.link })
        assertEquals(1, plan.regularUnvectorizedCount)
    }

    @Test
    fun planStandardBatchVectorization_niAwaitingNoFeed_fallsBackToRegular() {
        val plan = planStandardBatchVectorization(
            regularUnvectorized = listOf(item("today", pubDate = "2099-01-01")),
            niBoostItems = emptyList(),
            effectiveNiEncodeLinks = setOf("missing-link"),
            favoriteLinks = emptySet(),
            batchLimit = 5,
        )
        assertEquals(StandardBatchVectorizationMode.REGULAR, plan.mode)
        assertEquals(listOf("today"), plan.toVectorize.map { it.link })
    }

    @Test
    fun planStandardBatchVectorization_noNiAwaiting_regularBatch() {
        val today = item("today", pubDate = "2099-01-01")
        val plan = planStandardBatchVectorization(
            regularUnvectorized = listOf(today),
            niBoostItems = emptyList(),
            effectiveNiEncodeLinks = emptySet(),
            favoriteLinks = emptySet(),
            batchLimit = 5,
        )
        assertEquals(StandardBatchVectorizationMode.REGULAR, plan.mode)
        assertEquals(listOf("today"), plan.toVectorize.map { it.link })
    }

    @Test
    fun shouldRetainNiPreVectorizationPriority_untilNiStoreHasCopy() {
        assertTrue(
            shouldRetainNiPreVectorizationPriority(
                link = "a",
                markedLinks = setOf("a"),
                niStoreHasLink = false,
            ),
        )
        assertFalse(
            shouldRetainNiPreVectorizationPriority(
                link = "a",
                markedLinks = setOf("a"),
                niStoreHasLink = true,
            ),
        )
        assertFalse(
            shouldRetainNiPreVectorizationPriority(
                link = "a",
                markedLinks = emptySet(),
                niStoreHasLink = false,
            ),
        )
    }

    @Test
    fun excludeNiPriorityFromRegularUnvectorized_removesPriorityLinks() {
        val regular = listOf(item("today"), item("ni-priority"))
        val filtered = excludeNiPriorityFromRegularUnvectorized(regular, setOf("ni-priority"))
        assertEquals(listOf("today"), filtered.map { it.link })
    }

    @Test
    fun computeStandardBatchPendingCount_excludesOldNonFavoriteArticles() {
        val todayCutoff = System.currentTimeMillis()
        val old = item("old", pubDate = "2020-01-01")
        val today = item("today", pubDate = "2099-06-01")
        val favOld = item("fav-old", pubDate = "2020-01-01")
        val count = computeStandardBatchPendingCount(
            candidates = listOf(old, today, favOld),
            favoriteLinks = setOf("fav-old"),
            todayCutoff = todayCutoff,
            existingIdsInMainStore = emptySet(),
            awaitingEncodeLinks = emptySet(),
            niPriorityLinks = emptySet(),
            niBoostItems = emptyList(),
            effectiveNiEncodeLinks = emptySet(),
        )
        assertEquals(2, count)
    }
}
