package com.xmankevin.lightspot.data.insight.triage

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.KotlinAst
import com.xmankevin.lightspot.test.guard.SourceGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CleanupSkipAndCatalogLockTest {
    @Test
    fun cleanupRowMatchesOtherCardsAndWipesTriageBackToOrdinary() {
        val screen = SourceGuard.read("ui/screens/DataCleanupScreen.kt")
        val at = screen.indexOf("清理资讯分流缓存")
        val row = screen.substring((at - 800).coerceAtLeast(0), (at + 1600).coerceAtMost(screen.length))
        assertTrue(row.hasCode("UnifiedCard("))
        assertTrue(row.hasCode("UnifiedCardRow("))
        assertTrue(row.hasCode("UnifiedCapsuleButton("))
        assertTrue(row.hasText("data.cleanup.inbox_triage"))
        val dialogs = SourceGuard.read("ui/screens/DataCleanupDialogs.kt")
        assertTrue(dialogs.hasCode("confirmInboxTriageTarget"))
        assertTrue(dialogs.hasCode("clearInboxTriageCache()"))
        val store = SourceGuard.read("data/prefs/InboxTriageDataStore.kt")
        val clear = store.let { KotlinAst.functionTail(it, "clearUserTriageCache") }
        assertTrue(clear.hasCode("clearAll()"))
        assertTrue(clear.hasCode("HomeFeedListMode.ORDINARY"))
        assertTrue(clear.hasCode("markFullRerunPending()"))
        assertTrue(clear.hasCode("autoRunSuppressed.set(true)"))
        assertTrue(clear.hasCode("userCacheClearedFlow.tryEmit"))
        assertFalse(clear.hasCode("topicClassification"))
        assertFalse(clear.hasCode("tagToTopic"))
    }

    @Test
    fun firstAiSwitchAfterCleanupRunsOneFullTriageThenStopsReordering() {
        val store = SourceGuard.read("data/prefs/InboxTriageDataStore.kt")
        assertTrue(store.hasText("inbox_triage_full_rerun_pending"))
        val consume = store.let { KotlinAst.functionTail(it, "consumeFullRerunPending") }
        assertTrue(consume.hasCode("tx.delete(STATE_NS, ROW_FULL_RERUN_PENDING)"))
        val mode = SourceGuard.read("ui/screens/HomeInboxActions.kt")
            .let { KotlinAst.functionTail(it, "setHomeFeedListModeImpl") }
        assertTrue(mode.hasCode("awaitVisibleHeapsFromCurrentFeed(allowReorder = false)"))
        assertTrue(mode.hasCode("consumeFullRerunPending()"))
        assertTrue(mode.hasCode("clearAutoRunSuppression()"))
        assertTrue(mode.hasCode("inboxTriageIgnoreDoneNextRun.set(true)"))
        assertTrue(mode.hasCode("bumpInboxTriageTrigger(force = true, applyAutoCooldown = false)"))
        val consumeAt = mode.indexOf("consumeFullRerunPending()")
        val reorderAt = mode.indexOf("allowReorder = false")
        assertTrue(reorderAt in 0 until consumeAt)
        val clearUi = SourceGuard.read("ui/screens/HomeInboxActions.kt")
            .let { KotlinAst.functionTail(it, "applyClearedInboxTriageToUi") }
        assertTrue(clearUi.hasCode("HomeFeedListMode.ORDINARY"))
        assertTrue(clearUi.hasCode("heapRecords = emptyList()"))
        assertTrue(clearUi.hasCode("visibleHeaps = emptyList()"))
        assertFalse(clearUi.hasCode("bumpInboxTriageTrigger"))
        val coordinator = SourceGuard.read("data/llm/inboxtriage/InboxTriageCoordinator.kt")
        assertTrue(
            KotlinAst.functionTail(coordinator, "attemptBump")
                .hasCode("!force && inboxTriageDataStore.isAutoRunSuppressed() -> \"auto-run-suppressed\""),
        )
        assertTrue(
            KotlinAst.functionTail(coordinator, "driveAutoRun")
                .hasCode("autoRunSuppressed = inboxTriageDataStore.isAutoRunSuppressed()"),
        )
        val pipeline = SourceGuard.read("data/llm/orchestration/HomeForegroundPipeline.kt")
        assertTrue(
            KotlinAst.functionTail(pipeline, "planTriageAutoRun")
                .hasCode("autoRunSuppressed -> TriageAutoRunPlan.Hold(\"auto-run-suppressed\")"),
        )
    }

    @Test
    fun catalogSurgeSectionUsesUnifiedLabelAndFrozenChipMarginsStay() {
        val panel = SourceGuard.read("ui/business/panel/HeapIndexPanelContent.kt")
        val surge = panel.substringAfter("if (showAnomaly)").substringBefore("heapIndexCards(")
        assertTrue(surge.hasCode("UnifiedSectionLabelItem("))
        assertTrue(surge.hasText("话题骤增"))
        assertTrue(panel.hasCode("val showFollowedSpacer = showFollowed && showAll && showAnomaly"))
        assertTrue(panel.hasCode("val showOthersSpacer = showOthers && showAll && (showAnomaly || showFollowed)"))
        // 其他议题拆成 A–Z / 数字 / 符号组：每组标签仍走统一组标签，组间仍走统一间隔项，不手写 Spacer。
        val others = panel.substringAfter("letterGroups.forEachIndexed { index, group ->")
            .substringBefore("heapIndexCards(")
        assertTrue(others.hasCode("UnifiedSectionLabelSpacerItem("))
        assertTrue(others.hasCode("UnifiedSectionLabelItem("))
        assertTrue(others.hasCode("titleShowsJumpAffordance = true"))
        assertFalse(others.hasCode("Spacer(Modifier"))
        assertTrue(panel.hasCode("UnifiedSectionLabelSpacerItem(modifier = Modifier.heapIndexListItem(this, heapIndexItemMotion(\"spacer_heap_index_followed\")))"))
        assertTrue(SourceGuard.read("ui/unified/chrome/InteractiveChipOverflow.kt").hasCode("val TopBarChipRowContentPaddingHorizontal = 16.dp"))
        assertTrue(SourceGuard.read("ui/unified/UnifiedTopBar.kt").hasCode("internal val TopBarFilterChipSpacing = 8.dp"))
        assertTrue(SourceGuard.read("ui/unified/UnifiedTopBar.kt").hasCode("internal val TopBarToolbarBottomPaddingBeforeFilter = 6.dp"))
        assertTrue(SourceGuard.read("ui/unified/UnifiedTopBar.kt").hasCode("val TopBarHomeSearchRowHeight = 40.dp"))
        assertTrue(SourceGuard.read("ui/theme/Spacing.kt").hasCode("val FilterBottomSpacing = 10.dp"))
    }

    /** 可跳过升现在读后不得被后台重算的旧结果盖回，冷启动快照也要跟着改。 */
    @Test
    fun skipPromotion_isNotOverwrittenByInFlightHeapRecompute_andRewritesColdStartSnapshot() {
        val heaps = SourceGuard.read("ui/screens/HomeInboxHeaps.kt")
        val recompute = KotlinAst.functionTail(heaps, "awaitVisibleHeapsFromCurrentFeed")
        assertTrue(recompute.hasCode("visibleHeapsComputeSeq.incrementAndGet()"))
        assertTrue("落屏前须核对是否已有更晚的重算", recompute.hasCode("if (visibleHeapsComputeSeq.get() != seq) return"))
        assertTrue("落屏前须核对输入没被别处改过", recompute.hasCode("hasSameVisibleHeapInputsAs(cur)"))
        assertTrue("输入变了要按新输入重算，不得拿旧结果覆盖", recompute.hasCode("if (!inputsMoved) return"))
        val sameInputs = KotlinAst.functionTail(heaps, "hasSameVisibleHeapInputsAs")
        assertTrue(sameInputs.hasCode("heapRecords === other.heapRecords"))

        val coordinator = SourceGuard.read("data/insight/favorite/FavoriteSummaryCoordinator.kt")
        val keptAt = coordinator.indexOf("notifyFavoriteKept(link)\n                        refreshAggregatedFavoriteTags()")
        val classifyAt = coordinator.indexOf("host.runIncrementalTopicClassificationSuspending(newTags)")
        assertTrue("摘要落库即升档，不得等增量主题分类跑完", keptAt in 0 until classifyAt)
        assertTrue(coordinator.indexOf("host.favoriteAutoSummaryDataStore.set(\n                            link,\n                            FavoriteAutoSummaryEntry(\n                                oneLineSummary = summaryStored") in 0 until keptAt)

        val vm = SourceGuard.read("ui/screens/HomeViewModel.kt")
        assertTrue(vm.hasCode("skipPromotedToNow.collect { link -> applySkipPromotedToNow(link) }"))
        val apply = KotlinAst.functionTail(SourceGuard.read("ui/screens/HomeInboxActions.kt"), "applySkipPromotedToNow")
        assertTrue(apply.hasCode("applySkipPromotedToNowOnScreen(link)"))
        assertTrue("升档后须重写冷启动快照", apply.hasCode("persistDisplayedHomeSnapshot(feedItemsForWork())"))
    }

    @Test
    fun skipBecomesNowOnFavoriteAndArticlePodcastWithoutShorteningWords() {
        val favorite = SourceGuard.read("data/insight/favorite/FavoriteMutationService.kt")
        assertTrue(favorite.hasCode("onBecameFavorite(link)"))
        val podcast = SourceGuard.read("data/podcast/generation/PodcastService.kt")
        val save = podcast.let { KotlinAst.functionTail(it, "savePodcastEntry") }
        assertTrue(save.hasCode("PodcastStatus.SUCCESS"))
        assertTrue(save.hasCode("onArticlePodcastSaved("))
        val writer = SourceGuard.read("data/insight/profile/AiProfileReadingFactsWriter.kt")
        val record = writer.substringAfter("suspend fun recordPromotedNow").substringBefore("profileStore.setProfile")
        assertTrue(record.hasCode("triageLabel = InboxTriageLabelAtRead.NOW"))
        val update = record.substringAfter("if (index >= 0)").substringBefore("} else {")
        assertFalse(update.hasCode("wordCount"))
        val engagement = SourceGuard.read("data/insight/triage/SkipToNowPolicy.kt")
        assertTrue(engagement.hasCode("promoteSkipToNow(link)"))
        assertTrue(engagement.hasCode("recordPromotedNow("))
    }
}
