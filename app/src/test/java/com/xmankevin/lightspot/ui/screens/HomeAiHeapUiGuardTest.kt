package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.ui.business.feed.swipeOffsetRevealed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.xmankevin.lightspot.test.guard.KotlinAst

class HomeAiHeapUiGuardTest {

    @Test
    fun refreshTip_listMotionAndIndicesShareOneSource() {
        val home = homeScreenFamilySource()
        assertFalse(
            "提示条显隐、动效 key、回顶和组定位下标不得再看 running（收尾交接先清 running，会让提示条先缩小停住再消失）",
            Regex("""showRefreshTip(ForMotion)?\s*=[^\n]*inboxTriageUi\.running""").containsMatchIn(home),
        )
        assertFalse(home.hasCode("inboxTriageUi.triageExecuting || inboxTriageUi.anotherTaskAhead"))
        assertTrue(home.hasCode("inboxTriageUi.refreshTip"))
        val state = locate("ui/screens/home/InboxTriageUiState.kt")
        assertTrue(state.hasCode("InboxTriageRefreshTipPolicy.listTip(triageExecuting, anotherTaskAhead)"))
        val vm = homeViewModelFamilySource()
        assertTrue(vm.hasCode("InboxTriageRefreshTipPolicy.stabilizeWaitingBehindOtherTasks("))
        assertTrue(vm.hasCode("triageListTipSession.set(false)"))
    }

    @Test
    fun homeScreen_aiModeUsesOrdinaryFeedCardsAndDcs() {
        val home = homeScreenFamilySource()
        assertTrue(home.hasCode("cliId = \"home.feed.mode\""))
        assertTrue(home.hasCode("UnifiedCircleButton"))
        assertTrue(home.hasCode("Icons.InboxTriage"))
        assertTrue(home.hasCode("showAiMode = inboxCapabilityEnabled") || home.hasCode("showAiMode = inboxTriageUi.capabilityEnabled"))
        assertTrue(home.hasCode("val aiListActive = inboxTriageUi.capabilityEnabled && inboxTriageUi.listMode == HomeFeedListMode.AI"))
        assertFalse(home.hasCode("listIdentity = searchState.isSearchMode"))
        assertFalse(home.hasCode("listIdentity = searchState.isSearchMode to aiListActive"))
        assertTrue(home.hasCode("titleShowsJumpAffordance = true"))
        assertTrue(home.hasCode("homeFeedCardLazyKey("))
        assertTrue(home.hasCode("inboxTriageUi.refreshTip"))
        assertTrue(home.hasCode("HomeFeedListItem("))
        assertTrue(home.hasCode("heap.previewArticles()"))
        assertTrue(home.hasCode("heap.shouldShowMoreCard()"))
        assertTrue(home.hasText("查看更多"))
        val heaps = locate("ui/screens/HomeScreenHeapsAndFeed.kt")
        assertTrue(heaps.hasCode("padding(top = 12.dp)"))
        assertFalse(
            "查看更多不得上下都留 12.dp，否则到下一组标题比资讯卡多一截",
            heaps.hasCode("vertical = 12.dp"),
        )
        assertTrue(home.hasText("home.heap.more."))
        assertTrue(home.hasCode("inboxTriageBucket = article.bucket"))
        assertTrue(home.hasCode("onOpenTopicHeap"))
        assertTrue(home.hasCode("UnifiedCardRow"))
        assertTrue(home.hasCode("val feedCardCopy = LocalFeedDisplayCopy.current.rememberForLink(feedItem.link)"))
        assertTrue(home.hasCode("formattedTitle = feedCardCopy.formattedTitle"))
        assertTrue(home.hasCode("formattedDescSnippet = feedCardCopy.formattedDescSnippet"))
        assertTrue(home.hasCode("UnifiedSectionLabelItem("))
        assertTrue(home.hasText("home.heap.title."))
        assertFalse(home.hasCode("home.anomaly.open"))
        assertFalse(home.hasCode("home.anomaly.expand"))
        assertFalse(home.hasCode("extraTitleCliId"))
        assertTrue(home.hasText("home.anomaly.evidence."))
        assertFalse(home.hasCode("HomeTopicHeapCard"))
        assertFalse(home.hasCode("UnifiedTopicHeapCard"))
        assertFalse(home.hasCode("cliId = \"home.inbox.triage\""))
        assertFalse(home.hasCode("InboxTriageContentArea"))
        assertFalse(home.hasCode("leadingCard ="))
        assertFalse(home.hasCode("AnomalyStrip"))
        assertTrue(home.hasText("home.anomaly.mark_read") || home.hasCode("onMarkRead"))
        assertTrue(home.hasCode("leadingIcon = if (heap.isAnomaly)"))
        assertTrue(home.hasCode("Icons.InboxAnomaly"))
        assertTrue(home.hasCode("leadingIconTint = if (heap.isAnomaly)"))
        assertTrue(home.hasCode("inboxAnomalyIconTint()"))
        assertTrue(home.hasCode("isAnomaly = it.isAnomaly"))
        assertTrue(home.hasText("忽略"))
        assertTrue(home.hasCode("\"合并\""))
        assertTrue(home.hasText("home.heap.merge."))
        assertTrue(home.hasCode("renameHeap(pending.heapId, next, mergeIfTaken = true)"))
        assertTrue(home.hasCode("viewModel.renameHeap(sourceId, title)"))
        assertTrue(home.hasText("home.heap.ignore."))
        assertTrue(home.hasCode("secondaryTrailingText"))
        assertFalse(home.hasText("标已读"))
        assertTrue(home.hasCode("heap.isAnomaly && !heap.anomalyRead -> \"已读\""))
        assertFalse(home.hasCode("home.anomaly.ignore"))
        assertFalse(home.hasCode("dismissAnomalyAlert"))
        val vm = homeViewModelFamilySource()
        val persistRules = vm.indexOf("fun HomeViewModel.persistUserRulesAndRefresh")
        assertTrue(persistRules >= 0)
        val persistWindow = vm.substring(persistRules, persistRules + 900)
        assertTrue(
            "用户合并/忽略是显式改组，冻组序不得把源组留在原位",
            persistWindow.hasCode("allowReorder = true"),
        )
        val collectors = locate("app/src/main/java/com/xmankevin/lightspot/ui/screens/HomeViewModelInitTriageCollectors.kt")
        assertTrue(collectors.hasCode("to it.userRules"))
        assertTrue(collectors.hasCode("userRules = userRules"))
        val heapsSrc = locate("app/src/main/java/com/xmankevin/lightspot/ui/screens/HomeInboxHeaps.kt")
        val mark = vm.indexOf("fun HomeViewModel.markAnomalyReadImpl")
        val follow = vm.indexOf("fun HomeViewModel.followHeapTopicImpl")
        assertTrue(mark >= 0 && follow > mark)
        val markWindow = vm.substring(mark, follow)
        assertTrue(markWindow.hasCode("filter { it.signature != signature }"))
        assertTrue(markWindow.hasCode("anomalyAlerts = remaining"))
        assertTrue(markWindow.hasCode("saveHomeDisplaySnapshot"))
        assertTrue(markWindow.hasCode("persistDisplayedHomeSnapshot"))
        assertTrue(heapsSrc.hasCode("shouldDropSeatedAnomalyHeap"))
        assertTrue(heapsSrc.hasCode("readSignatures = readSignatures"))
    }

    @Test
    fun inferenceHistory_hostsInboxTriageRerun() {
        val screen = inferenceTaskListFamilySource()
        val vm = locate("app/src/main/java/com/xmankevin/lightspot/ui/screens/InferenceTaskListViewModel.kt")
        assertTrue(screen.hasCode("cliId = \"home.inbox.triage\""))
        assertTrue(screen.hasText("重新分流"))
        assertTrue(screen.hasCode("TASK_TYPE_INBOX_TRIAGE"))
        assertTrue(vm.hasCode("fun forceInboxTriageFromUser"))
        assertTrue(vm.hasCode("InboxTriageResumeGate.REASON_USER_FORCE"))
        assertTrue(vm.hasCode("inboxTriageCapabilityEnabled"))
        assertTrue(vm.hasCode("isCapabilityDisabledNow(AiCapability.HOME_INBOX_TRIAGE)"))
        assertTrue(screen.hasCode("inboxTriageCapabilityEnabled"))
    }

    @Test
    fun capabilityDisabled_cannotSwitchModeOrTriggerTriage() {
        val vm = homeViewModelFamilySource()
        val lifecycle = locate("app/src/main/java/com/xmankevin/lightspot/data/llm/orchestration/ForegroundCapabilityLifecycle.kt")
        val home = homeScreenFamilySource()
        assertTrue(vm.hasCode("fun isInboxTriageCapabilityEnabledNow"))
        assertTrue(vm.hasCode("if (!isInboxTriageCapabilityEnabledNow())"))
        assertTrue(vm.hasCode("mode == HomeFeedListMode.AI && !enabled"))
        assertTrue(vm.hasCode("HOME_INBOX_TRIAGE.disabledActionToast()"))
        assertTrue(vm.hasText("inbox triage trigger skipped: capability disabled"))
        val skipStart = vm.indexOf("inbox triage trigger skipped: capability disabled")
        val skipWindow = vm.substring(skipStart, (skipStart + 280).coerceAtMost(vm.length))
        assertFalse(skipWindow.hasCode("claimInboxTriageCandidateKey"))
        assertTrue(vm.hasCode("setHomeListMode(HomeFeedListMode.ORDINARY)"))
        assertTrue(lifecycle.hasCode("setHomeListMode(HomeFeedListMode.ORDINARY)"))
        assertTrue(home.hasCode("leading = if (showAiMode)"))
    }

    @Test
    fun triageBump_usesStableCandidateKeyAndBlocksWhileRunning() {
        val vm = homeViewModelFamilySource()
        val pipeline = locate("app/src/main/java/com/xmankevin/lightspot/data/llm/orchestration/HomeForegroundPipeline.kt")
        val scheduler = locate("app/src/main/java/com/xmankevin/lightspot/data/llm/orchestration/AiInsightBatchScheduler.kt")
        val apply = vm.indexOf("fun HomeViewModel.applyDeferredFeedRefreshToUi")
        assertTrue(apply >= 0)
        val applyEnd = vm.indexOf("fun HomeViewModel.applyPendingFeedRefreshForUserSwitch", apply)
        val applyWindow = vm.substring(apply, if (applyEnd > apply) applyEnd else (apply + 2200).coerceAtMost(vm.length))
        assertTrue(applyWindow.hasCode("buildInboxTriagePendingForLlm("))
        assertTrue(applyWindow.hasCode("inboxTriageCandidateKey(pending)"))
        assertTrue(applyWindow.hasCode("awaitVisibleHeapsFromCurrentFeed(allowReorder = true)"))
        assertTrue(applyWindow.hasCode("persistDisplayedHomeSnapshot(ui)"))
        assertFalse(applyWindow.hasCode("joinToString("))
        assertTrue(pipeline.hasCode("if (!force && triageRunning)"))
        assertTrue(vm.hasCode("triageRunning = running"))
        assertTrue(vm.hasCode("ignoreAssigned = ignoreDoneThisRun"))
        assertTrue(vm.hasCode("mergeInboxTriageHeapRecords("))
        assertTrue(vm.hasCode("mergeInboxTriageAnomalyAlerts("))
        assertFalse(vm.hasCode("anomalyAlerts = incomingAlerts"))
        assertTrue(scheduler.hasCode("buildInboxTriagePendingForLlm("))
        assertTrue(scheduler.hasCode("assignedLinks = ctx.triageAssignedLinks"))
        assertFalse(scheduler.hasCode("inboxTriageCandidateKey(buildInboxTriageHeapCandidates(ctx.feedItems))"))
        assertFalse(scheduler.hasCode("buildInboxTriageCandidates("))
    }

    @Test
    fun topicHeaps_sortByNewestArticleNotNowRank() {
        val coordinator = locate("app/src/main/java/com/xmankevin/lightspot/data/insight/triage/InboxTriageHeapCoordinator.kt")
        assertTrue(coordinator.hasCode("fun sortNamedTopicHeaps"))
        assertTrue(coordinator.hasCode("thenByDescending { heapNewestPubMs(it) }"))
        assertTrue(coordinator.hasCode("if (it.isUncategorized) 1 else 0"))
        assertTrue(coordinator.hasCode("fun heapRecencyBand"))
        assertTrue(coordinator.hasCode("followedTitles"))
        assertTrue(coordinator.hasCode("HeapFollowPromoteMaxTopics"))
        val sortNow = coordinator.indexOf("compareBy<HomeTopicVisibleHeap> { it.bestRank.ordinal }")
        assertTrue(sortNow < 0)
    }

    @Test
    fun mergeRules_surviveFullRerun_seedAndBindByTitle() {
        val follow = locate("app/src/main/java/com/xmankevin/lightspot/data/llm/inboxtriage/InboxTriageFollowContext.kt")
        val seedFn = follow.substringAfter("internal suspend fun loadInboxTriageHeapSeedCatalog(")
        assertTrue("重新分流也要把合并规则两头的组放进种子", seedFn.hasCode("seedTopicCatalogFromMergeRules("))
        assertFalse("禁止重新分流时直接返回空种子", seedFn.hasCode("if (!reuseExisting) return emptyList()"))
        val policy = locate("app/src/main/java/com/xmankevin/lightspot/data/insight/triage/InboxTriageHeapUserPolicy.kt")
        listOf("fun applyMergesToRecords(", "fun applyMergesToVisible(").forEach { anchor ->
            val body = policy.substringAfter(anchor).substringBefore("val present =")
            assertTrue("$anchor 必须先按组 ID / 组名绑定规则", body.hasCode("bindMergesToHeaps("))
        }
        val actions = locate("app/src/main/java/com/xmankevin/lightspot/ui/screens/HomeInboxActions.kt")
        val merge = actions.let { KotlinAst.functionTail(it, "mergeHeapImpl") }
        assertTrue("新建合并规则必须存两头组名", merge.hasCode("sourceTitle = source.title") && merge.hasCode("targetTitle = target.title"))
    }

    @Test
    fun heapMemberOrder_singleOwnerPolicy_forDisplayAndPersistence() {
        val coordinator = locate("app/src/main/java/com/xmankevin/lightspot/data/insight/triage/InboxTriageHeapCoordinator.kt")
        assertTrue(coordinator.hasCode("InboxTriageHeapMemberOrderPolicy.orderArticles(articles)"))
        assertFalse(coordinator.hasCode("compareBy<HomeTopicHeapArticle> { it.rank.ordinal }"))
        val anomalyBody = coordinator.let { KotlinAst.functionTail(it, "prependAnomalyHeaps") }
        assertTrue("异常组组内也走同一口径", anomalyBody.hasCode("orderHeapArticles("))
        val store = locate("app/src/main/java/com/xmankevin/lightspot/data/prefs/InboxTriageDataStore.kt")
        val save = store.let { KotlinAst.functionTail(it, "saveHomeDisplaySnapshot") }
        assertTrue("落库前必须按口径排组内", save.hasCode("InboxTriageHeapMemberOrderPolicy.orderRecords("))
        assertTrue(save.hasCode("memberItems: List<FeedItem>,"))
        val coldStart = locate("app/src/main/java/com/xmankevin/lightspot/core/startup/ColdStartFirstScreenStore.kt")
        val write = coldStart.let { KotlinAst.functionTail(it, "write") }
        assertTrue("首屏快照写入同样按口径排组内", write.hasCode("InboxTriageHeapMemberOrderPolicy.orderRecords("))
    }

    @Test
    fun followHeapTopic_writesTriageFollowNotTopicPage() {
        val vm = homeViewModelFamilySource()
        val start = vm.indexOf("fun HomeViewModel.followHeapTopicImpl")
        assertTrue(start >= 0)
        val end = vm.indexOf("fun HomeViewModel.forceInboxTriageFromUser", start)
        val window = vm.substring(start, if (end > start) end else (start + 900).coerceAtMost(vm.length))
        assertTrue(window.hasCode("withFollowedHeap"))
        assertTrue(window.hasCode("withoutFollowedHeap"))
        assertFalse(window.hasCode("addCustomTopic"))
        assertFalse(window.hasCode("removeCustomTopic"))
        assertFalse(window.hasCode("tagToTopic"))
        assertFalse(window.hasCode("mergeTagToTopic"))
        val home = homeScreenFamilySource()
        assertTrue(home.hasCode("viewModel.followHeapTopic(heap.title)"))
        assertFalse(home.hasCode("trailingEnabled = !(showFollow && followed)"))
        assertFalse(home.hasCode("Modifier.animateContentSize"))
    }

    @Test
    fun coldStart_doesNotPublishUncategorizedBeforeRestore() {
        val vm = homeViewModelFamilySource()
        val home = homeScreenFamilySource()
        assertTrue(vm.hasCode("includeUncategorizedLeftover = (restoreFinished || records.isNotEmpty())"))
        assertFalse(vm.hasCode("includeUncategorizedLeftover = reorder &&"))
        assertTrue(vm.hasCode("completeItemCount = itemsForHeaps.size"))
        assertTrue(vm.hasCode("if (!restoreFinished && records.isEmpty())"))
        assertTrue(vm.hasCode("if (cur.heapRecords != records)"))
        assertTrue(vm.hasCode("async(Dispatchers.IO)"))
        assertTrue(vm.hasCode("shouldRestoreToHomeUi()"))
        assertTrue(home.hasCode("!inboxTriageUi.restoreFinished"))
        assertTrue(home.hasCode("heaps.all { it.isUncategorized }"))
        assertTrue(home.hasCode("shouldAnimateHeapScrollAnchor("))
        assertFalse(home.hasCode("inboxRestoreDone"))
        assertTrue(vm.hasCode("summaryHelper.loadSummaryCache()"))
        assertTrue(vm.hasCode("coldStartHomeListMode"))
        assertTrue(vm.hasCode("coldStartHeapRecords"))
        assertTrue(vm.hasCode("coldStartAnomalyAlerts"))
        assertTrue(vm.hasCode("coldStartAnomalyReadSignatures"))
        assertTrue(vm.hasCode("coldStartSummary"))
        assertTrue(vm.hasCode("coldStartHomeFeedFilter"))
        assertTrue(vm.hasCode("withSavedHomeFilter"))
        assertTrue(vm.hasCode("selectedDateLabels = emptySet()"))
        assertTrue(vm.hasCode("homeFeedFilter.collect"))
        assertTrue(vm.hasCode("persistDisplayedHomeSnapshot"))
        val restoreStart = vm.indexOf("val snapDeferred = async(Dispatchers.IO)")
        assertTrue(restoreStart >= 0)
        val restoreWindow = vm.substring(restoreStart, (restoreStart + 1600).coerceAtMost(vm.length))
        assertFalse(restoreWindow.hasCode("15_000"))
        assertTrue(vm.hasCode("launch { summaryHelper.loadSummaryCache() }"))
        assertTrue(home.hasCode("homeColdStartListPinned"))
        assertTrue(home.hasCode("requestScrollToItem(0)"))
        assertTrue(home.hasCode("visibleHeaps.isEmpty() && inboxTriageUi.restoreFinished"))
        val heapEmpty = home.indexOf("key = \"heap_empty\"")
        assertTrue(heapEmpty >= 0)
        val heapEmptyWindow = home.substring(heapEmpty, (heapEmpty + 500).coerceAtMost(home.length))
        assertFalse(heapEmptyWindow.hasCode("fillParentMaxHeight"))
        val filterEmpty = home.indexOf("key = \"filter_empty\"")
        assertTrue(filterEmpty >= 0)
        val filterEmptyWindow = home.substring(filterEmpty, (filterEmpty + 500).coerceAtMost(home.length))
        assertFalse(
            "普通列表筛空不得 fillParentMaxHeight 把摘要顶走或盖住",
            filterEmptyWindow.hasCode("fillParentMaxHeight"),
        )
        assertTrue(filterEmptyWindow.hasCode("UnifiedEmptyState"))
        assertTrue(
            "普通列表筛空须按资讯全集判断首帧，禁止绑 effectiveSections",
            home.hasCode("homeVisibleHeaps.isNotEmpty(), feedState.items.isNotEmpty()"),
        )
        assertFalse(
            home.hasCode("homeVisibleHeaps.isNotEmpty(), effectiveSections.any { it.second.isNotEmpty() }"),
        )
    }

    @Test
    fun applyHeapSnapshot_doesNotClearOpenArticle() {
        val vm = homeViewModelFamilySource()
        val start = vm.indexOf("fun HomeViewModel.applyInboxTriageHomeSnapshotToUi")
        assertTrue(start >= 0)
        val end = vm.indexOf("fun HomeViewModel.performPostTriageHandoff", start)
        val window = vm.substring(start, if (end > start) end else (start + 1600).coerceAtMost(vm.length))
        assertFalse(window.hasCode("selectedArticle"))
        assertTrue(window.hasCode("visibleHeaps"))
    }

    @Test
    fun modeSwitch_reusesListIdentityMotion_withoutPaddingRewrite() {
        val home = homeScreenFamilySource()
        assertFalse(home.hasCode("listIdentity = searchState.isSearchMode"))
        assertFalse(home.hasCode("listIdentity = searchState.isSearchMode to aiListActive"))
        assertTrue(home.hasCode("titleShowsJumpAffordance = true"))
        assertTrue(home.hasCode("homeFeedCardLazyKey("))
        assertTrue(home.hasCode("animateItem("))
        assertTrue(home.hasCode("modeSwitchStagger"))
        assertFalse(home.hasCode("homeFeedItemModifier(feedMotionForKey(\"inbox_refresh_tip\")"))
        assertTrue(home.hasCode("triageTip = inboxTriageUi.refreshTip"))
        assertFalse(home.hasCode("inference_tip"))
        assertTrue(home.hasCode("withLiteScroll"))
        assertFalse(home.hasCode("overflow gutter"))
        assertFalse(home.hasCode("scale gutter"))
        val helpers = locate("app/src/main/java/com/xmankevin/lightspot/data/llm/inboxtriage/InboxTriageOnDeviceHelpers.kt")
        val catalog = locate("app/src/main/java/com/xmankevin/lightspot/data/llm/inboxtriage/InboxTriageTopicCatalog.kt")
        val runner = locate("app/src/main/java/com/xmankevin/lightspot/data/llm/inboxtriage/InboxTriageRunner.kt")
        assertTrue(helpers.hasCode("parseOnDeviceInboxTriageAssignments"))
        assertTrue(helpers.hasCode("buildOnDeviceInboxTriageBatchUserPrompt"))
        assertTrue(catalog.hasCode("assembleInboxTriageHeapRecordsFromCatalog"))
        assertTrue(catalog.hasCode("materializeInboxTriageHeapsFromAssignments"))
        assertTrue(catalog.hasCode("buildInboxTriageTopicCatalogUserPrompt"))
        assertTrue(catalog.hasCode("seedTopicCatalogFromFollowedTitles"))
        assertTrue(catalog.hasCode("priorityCatalog"))
        assertTrue(catalog.hasCode("unionInboxTriageTopicCatalogPreservingLead"))
        assertTrue(catalog.hasCode("InboxTriageNovelHeapMinMembers"))
        assertTrue(catalog.hasCode("allowCreate = false"))
        assertTrue(runner.hasCode("structuredJsonDecode = false"))
        assertFalse(runner.hasCode("structuredJsonDecode = true"))
        assertFalse(runner.hasCode("inboxTriageExpectedBuckets"))
        assertFalse(runner.hasCode("constrainJsonBuckets"))
        assertTrue(runner.hasCode("materializeInboxTriageHeapsFromAssignments"))
        assertTrue(runner.hasCode("inferInboxTriageTopicCatalogCloud("))
        assertTrue(runner.hasCode("INBOX_TRIAGE_CLASSIFIER_SYSTEM_PROMPT"))
        assertTrue(runner.hasCode("ONDEVICE_READLATER_ORDER_SYSTEM_PROMPT"))
        assertFalse(runner.hasText("仅输出一个 JSON 数组"))
        assertFalse(catalog.hasCode("fun parseInboxTriageTopicAssignments"))
        assertFalse(runner.hasCode("inboxTriageCatalogItemsForLlm("))
        assertFalse(runner.hasCode("InboxTriageLlmWindowMs"))
        assertFalse(helpers.hasText("索引|类别|堆id|堆名"))
        assertFalse(catalog.hasText("索引|类别|堆id|堆名"))
        assertFalse(runner.hasText("索引|类别|堆id|堆名"))
    }

    @Test
    fun newArticleTriage_doesNotMarkLastLoadedBeforeUiApply() {
        val vm = homeViewModelFamilySource()
        val home = homeScreenFamilySource()
        // 刷新后的新资讯分流由 VM 触发（刷新跟随 + 协调器自动驱动），不在页面组合里
        assertTrue(
            KotlinAst.functionTail(SourceGuard.read("ui/screens/HomeFeedRefresh.kt"), "schedulePullTriageFollowAfterRefresh")
                .hasCode("notifyInboxTriageAfterFeedRefresh(inboxTriageCandidateKey(pending))"),
        )
        assertTrue(
            KotlinAst.functionTail(SourceGuard.read("ui/screens/HomeViewModelInitTriageRun.kt"), "installHomeInitTriageRun")
                .hasCode("inboxTriage.driveAutoRun("),
        )
        assertTrue(
            home.hasCode("inboxTriageUi.refreshTip") &&
                SourceGuard.read("ui/screens/home/InboxTriageUiState.kt").hasCode("InboxTriageRefreshTipPolicy.listTip") &&
                SourceGuard.read("data/insight/triage/InboxTriageRefreshTipPolicy.kt").hasText("正在刷新分流"),
        )
        val defer = vm.indexOf("pendingFeedRefreshItems = filtered")
        assertTrue(defer >= 0)
        val deferEnd = vm.indexOf("scheduleFeedUiDiskReconcile(\"refreshFeeds-deferred-pending\")", defer)
        assertTrue(deferEnd > defer)
        val deferWindow = vm.substring(defer, deferEnd)
        assertFalse(deferWindow.hasCode("lastLoadedFeedCacheRevision"))
        assertFalse(deferWindow.hasCode("lastLoadedFeedCacheSignature"))
        assertTrue(SourceGuard.readRaw("ui/screens/HomeFeedRefreshApply.kt").contains("禁止在 UI 应用前标记 lastLoaded"))
        assertTrue(SourceGuard.readRaw("ui/screens/HomeFeedCache.kt").contains("defer 期间禁止把 lastLoaded 提前标成新签名"))
        val persist = vm.indexOf("mergedBucketsForPersistence?.let { mergedBuckets ->")
        assertTrue(persist >= 0)
        val persistEnd = vm.indexOf("upsertTriageLabels", persist)
        assertTrue(persistEnd > persist)
        val persistWindow = vm.substring(persist, persistEnd)
        assertTrue(persistWindow.hasCode("publishedHeapRecords ?: publishIncomingTriageHeaps("))
        assertTrue(persistWindow.hasCode("saveHomeDisplaySnapshot"))
        assertTrue(persistWindow.hasCode("replaceAll = ignoreDoneThisRun"))
        val publish = KotlinAst.functionTail(vm, "publishIncomingTriageHeaps")
        assertTrue(publish.hasCode("visibleHeaps = visible"))
        assertTrue(publish.hasCode("absorbUncategorizedIntoIncomingHeaps("))
        assertFalse(publish.hasCode("leftoverItems = _state.value.feed.items,"))
        assertTrue(publish.hasCode("leftoverItems = _state.value.feed.items.filter"))
        assertTrue(publish.hasCode("item.link in candidateLinks"))
        assertTrue(
            "分流结果须在 markTriageDone 之前发布到列表",
            vm.indexOf("publishedHeapRecords = publishIncomingTriageHeaps(") in 0 until vm.indexOf("markTriageDone(batchLinks)"),
        )
        assertTrue(vm.hasCode("persistColdStartFirstScreen"))
        assertTrue(vm.hasCode("persistedInboxHeapsThisRun"))
        assertTrue(vm.hasCode("persistFirstScreenSnapshotWithItems(items, wait = true)"))
    }

    @Test
    fun heapIndexPanel_usesGroupedUnifiedCards() {
        val panel = locate("app/src/main/java/com/xmankevin/lightspot/ui/business/panel/HeapIndexPanelContent.kt")
        val start = panel.indexOf("fun HeapIndexPanelContent")
        assertTrue(start >= 0)
        val cards = panel.indexOf("fun LazyListScope.heapIndexCards", start)
        assertTrue(cards > start)
        val window = panel.substring(start)
        assertTrue(window.hasCode("groupPositionOf"))
        assertTrue(window.hasCode("Icons.InboxAnomaly"))
        assertTrue(window.hasCode("inboxAnomalyIconTint()"))
        assertTrue(window.hasCode("entry.isAnomaly"))
        assertTrue(window.hasCode("UnifiedCardRow"))
        assertTrue(window.hasText("取消关注"))
        assertTrue(window.hasText("已关注"))
        assertTrue(window.hasText("其他议题"))
        assertTrue(window.hasText("合并到这里"))
        assertTrue(window.hasText("合并规则"))
        assertTrue(window.hasText("已忽略的骤增话题"))
        assertTrue(window.hasText("取消合并"))
        assertTrue(window.hasText("取消忽略"))
        assertTrue(window.hasText("panel.heap.unfollow."))
        assertTrue(window.hasText("panel.heap.merge_here."))
        assertTrue(window.hasText("panel.heap.cancel_merge."))
        assertTrue(window.hasText("panel.heap.cancel_ignore."))
        assertTrue(window.hasCode("Modifier.heapIndexListItem(this, heapIndexItemMotion("))
        assertTrue(window.hasCode("ListItemPlacementAnimationSpec"))
        assertTrue(window.hasCode("cardListSoftAnimateItemModifier("))
        assertFalse(window.hasCode("LocalUnifiedCardElevatedShadow provides true"))
        assertFalse(window.hasCode("spacedBy(12.dp)"))
    }

    @Test
    fun portraitTopicHeapL2_coversTabBarLikeSettingsL2() {
        val main = locate("app/src/main/java/com/xmankevin/lightspot/MainActivity.kt")
        val layers = locate("app/src/main/java/com/xmankevin/lightspot/ui/LightSpotHomeTabPagerLayers.kt")
        val vis = locate("app/src/main/java/com/xmankevin/lightspot/ui/adaptive/PortraitOverlayVisibility.kt")
        val l2Block = main.substringAfter("竖屏资讯 L2")
            .substringBefore("PortraitForegroundPageCaptureHost (settings L2 / home news L2)")
        assertTrue(l2Block.hasCode("PortraitHomeNewsL2Overlay("))
        assertTrue(main.hasCode(".zIndex(4f)"))
        assertTrue(main.hasCode("rememberHomeNewsL2Slots("))
        val overlay = locate("app/src/main/java/com/xmankevin/lightspot/ui/HomeNewsL2Overlay.kt")
        val portraitL2 = KotlinAst.functionTail(overlay, "PortraitHomeNewsL2Overlay")
        assertTrue("竖屏资讯 L2 与设置 L2 同一套：从入口长出、收回入口", portraitL2.hasCode("FluxGrowPage("))
        assertFalse(
            "竖屏资讯 L2 不得再叠一层居中缩放：退场先结束会把页提前拿掉，收不回入口",
            portraitL2.hasCode("NavTransitions.detailEnter()"),
        )
        assertFalse(
            "竖屏资讯 L2 不得再藏在 Pager 内容树里（底栏 zIndex 会盖住进场）",
            layers.hasCode("homeAiSearchPortraitTransition"),
        )
        assertFalse(vis.hasCode("homeNewsL2Open"))
        assertFalse(vis.hasCode("homeNewsL2PortraitChildOverlayActive"))
        val hides = vis.substringAfter("portraitChildOverlayHidesTabBar =")
            .substringBefore("settingsChildOverlayActive =")
        assertFalse(
            "资讯 L2 禁止 tabBarVisible=false 抢在进场前卸底栏",
            hides.hasCode("homeNewsL2"),
        )
    }

    @Test
    fun summaryPager_keepsHostAndDate_andRailsWithContentPadding() {
        val home = homeScreenFamilySource()
        val summary = locate("app/src/main/java/com/xmankevin/lightspot/ui/business/UnifiedSummarySection.kt")
        val icons = locate("app/src/main/java/com/xmankevin/lightspot/ui/unified/icon/AppIconStore.kt")
        val tint = locate("app/src/main/java/com/xmankevin/lightspot/ui/unified/icon/InboxAnomalyIconTint.kt")
        val card = locate("app/src/main/java/com/xmankevin/lightspot/ui/unified/UnifiedSectionLabel.kt")
        val summaryWrap = home.substringAfter("val summaryModifier = Modifier")
            .substringBefore("if (!searchState.isSearchMode && !aiListActive)")
        assertTrue(summaryWrap.hasCode("UnifiedAnimateUnclippedContentHeight("))
        assertTrue(summaryWrap.hasCode("clipVerticalAllowHorizontalOverflow()"))
        assertFalse(summaryWrap.hasCode("Column(modifier = summaryModifier)"))
        assertTrue(summary.hasCode("pageSpacing = 0.dp"))
        assertTrue(summary.hasCode("startViewportExtra = summaryPagerStartExtra"))
        assertTrue(summary.hasCode("var selectedDailyDateYmd by rememberSaveable"))
        assertTrue(icons.hasCode("val InboxTriage = Spark"))
        assertTrue(icons.hasCode("private val Spark = Icons.Outlined.AutoAwesome"))
        assertTrue(icons.hasCode("val InboxAnomaly = Icons.Outlined.Bolt"))
        assertTrue(tint.hasCode("fun inboxAnomalyIconTint"))
        assertTrue(card.hasCode("titleShowsJumpAffordance"))
        assertTrue(card.hasCode("KeyboardArrowRight"))
        assertTrue(card.hasCode("displayCopyForUi"))
        val label = card.substringAfter("fun UnifiedSectionLabelItem(")
        assertTrue(label.hasCode("leadingIcon: ImageVector?"))
        assertTrue(label.hasCode("leadingIconTint: Color?"))
        assertTrue(label.hasCode("leadingIconTint ?: labelColor"))
        assertTrue(label.hasCode("SectionLabelTitleCluster("))
        assertTrue(label.hasCode("append(\" · \")"))
        assertTrue(label.hasCode("appendInlineContent"))
        assertTrue(label.hasCode("DisplayAnnotatedText("))
        assertFalse(
            "组标题簇须走 DisplayAnnotatedText，不得裸 Text",
            Regex("""(?<![\w])Text\(""").containsMatchIn(
                card.let { KotlinAst.functionTail(it, "SectionLabelTitleCluster") },
            ),
        )
        assertFalse(
            "组名不得 weight 把篇数和箭头顶到行尾",
            label.hasCode("Modifier.weight(1f, fill = true)"),
        )
        assertFalse(label.contains(" · \${countText"))
        val countIdx = label.indexOf("append(countDisplay)")
        val arrowIdx = label.indexOf("KeyboardArrowRight")
        assertTrue(countIdx >= 0)
        assertTrue(arrowIdx > countIdx)
    }

    @Test
    fun moveOutOfHeap_isLeadingSwipeOnOrdinaryCardsOnly() {
        val home = homeScreenFamilySource()
        assertTrue(home.hasCode("label = \"更换分组\""))
        assertTrue(home.hasCode("leadingSwipeAction = if (heap.isAnomaly)"))
        assertTrue(home.hasCode("showHeapIndex("))
        assertTrue(home.hasCode("moveArticleToHeap("))
        val move = homeViewModelFamilySource()
        val moveFn = move.substringAfter("fun HomeViewModel.moveArticleToHeapImpl")
        val moveBody = moveFn.substringBefore("fun HomeViewModel.persistDisplayedHomeSnapshot")
        val persistEdit = KotlinAst.functionTail(move, "persistUserHeapEdit")
        assertTrue(persistEdit.hasCode("saveHomeDisplaySnapshot("))
        assertTrue(persistEdit.hasCode("persistDisplayedHomeSnapshot("))
        assertTrue(persistEdit.hasCode("heaps = heaps"))
        assertTrue(moveBody.hasCode("replaceMembersKeepOrder = true"))
        assertFalse(moveBody.hasCode("allowReorder = true"))
        assertTrue(moveBody.hasCode("orderHeapRecordsToMatchHeaps("))
        assertTrue(moveBody.hasCode("persistUserHeapEdit(cur, orderedRecords, placedRules)"))
        assertTrue(moveBody.hasCode("memberMoveHeapOrderEpoch"))
        assertTrue(home.hasCode("memberMoveHeapOrderEpoch"))
        assertTrue(home.hasCode("memberMoveReorder"))
        assertTrue(home.hasCode("moveSourceHeapId = fromHeapId"))
        assertTrue(home.hasCode("onMoveHere"))
        assertTrue("目标判断归 Policy", moveBody.hasCode("targetIsAnomaly = target.isAnomaly"))
        assertFalse("Screen 不得自己判断异常组/原组", home.hasCode("target.isAnomaly || target.heapId == fromHeapId"))
        assertFalse("禁止再写一套保序函数", move.hasCode("fun keepHeapGroupOrder"))
        assertTrue(move.hasCode("memberMove = replaceMembersKeepOrder"))
        assertTrue(move.hasCode("realignNamedHeapsAfterMembershipChange("))
        val panel = locate("ui/business/panel/HeapIndexPanelContent.kt")
        assertTrue(panel.hasCode("InboxTriageHeapUserPolicy.canMoveMember("))
        assertTrue(panel.hasCode("text = \"更换到这里\""))
        assertTrue(panel.hasText("panel.heap.move_here."))
        assertTrue(panel.hasCode("Icons.AutoMirrored.Outlined.CallMerge"))
        assertFalse(home.hasCode("fun HeapMoveArticleDialog"))
        val swipe = locate("ui/business/feed/SwipeActionCard.kt")
        val click = swipe.indexOf("home.article.move_out.")
        assertTrue(click > 0)
        val window = swipe.substring(click, (click + 700).coerceAtMost(swipe.length))
        assertTrue(window.hasCode("offsetX.animateTo(0f, closeSpec)"))
        assertTrue(window.hasCode("leading.onAction()"))
        assertTrue(window.indexOf("offsetX.animateTo(0f, closeSpec)") < window.indexOf("leading.onAction()"))
        assertTrue(swipe.hasCode("fun swipeOffsetRevealed"))
        assertTrue(swipe.hasCode("snapshotFlow { swipeOffsetRevealed(offsetX.value) }"))
        assertFalse(swipe.hasCode("snapshotFlow { offsetX.value < -4f }"))
    }

    @Test
    fun swipeOffsetRevealed_treatsBothDirectionsAsExpanded() {
        assertEquals(false, swipeOffsetRevealed(0f))
        assertEquals(false, swipeOffsetRevealed(-4f))
        assertEquals(false, swipeOffsetRevealed(4f))
        assertEquals(true, swipeOffsetRevealed(-5f))
        assertEquals(true, swipeOffsetRevealed(5f))
    }

    private fun locate(relative: String): String {
        val rel = relative
            .removePrefix("app/src/main/java/com/xmankevin/lightspot/")
            .removePrefix("src/main/java/com/xmankevin/lightspot/")
        return SourceGuard.readFamily(rel)
    }

    private fun homeViewModelFamilySource(): String =
        SourceGuard.readFamily("ui/screens/HomeViewModel.kt")

    private fun homeScreenFamilySource(): String =
        SourceGuard.readFamily("ui/screens/HomeScreen.kt")

    private fun inferenceTaskListFamilySource(): String =
        SourceGuard.readFamily("ui/screens/InferenceTaskListScreen.kt")
}
