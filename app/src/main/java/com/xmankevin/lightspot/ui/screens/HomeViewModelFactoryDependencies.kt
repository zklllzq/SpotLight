package com.xmankevin.lightspot.ui.screens

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.core.startup.ColdStartFeedBootstrap
import com.xmankevin.lightspot.core.startup.ColdStartInboxLayout
import com.xmankevin.lightspot.core.startup.mergeStoreMembersIntoSeatedOrder
import com.xmankevin.lightspot.core.startup.seatedOnCompleteFeed
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
import com.xmankevin.lightspot.data.insight.anomaly.liveAnomalyAlerts
import com.xmankevin.lightspot.data.insight.triage.HomeFeedListMode
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.HomeFeedFilterPeek
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord
import com.xmankevin.lightspot.data.llm.summary.SummaryState
import com.xmankevin.lightspot.data.llm.summary.summaryStateFromCaches
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking

private data class HomeFactorySeed(
    val bootstrap: ColdStartFeedBootstrap,
    val formattedTitles: Map<String, String>,
    val listMode: HomeFeedListMode,
    val heapRecords: List<InboxTriageHeapRecord>,
    val summaryState: SummaryState,
    val anomalyAlerts: List<AnomalyAlert>,
    val anomalyReadSignatures: Set<String>,
    val lastAutoBumpKey: String? = null,
    val heapMemberItems: List<FeedItem> = emptyList(),
    val userRules: com.xmankevin.lightspot.data.insight.triage.InboxTriageUserRules =
        com.xmankevin.lightspot.data.insight.triage.InboxTriageUserRules.Empty,
)

private fun overlayInboxLayoutWithStore(
    snapshot: ColdStartInboxLayout?,
    store: Triple<HomeFeedListMode, List<InboxTriageHeapRecord>, List<AnomalyAlert>>?,
    lastAutoBumpKey: String?,
): ColdStartInboxLayout? {
    val fromStore = store?.let { layoutFromPeekedInbox(it, lastAutoBumpKey) }
    if (snapshot == null) return fromStore?.copy(heapRecords = fromStore.cleanedHeapRecords())
    val storeHeaps = fromStore?.cleanedHeapRecords().orEmpty()
    val snapHeaps = snapshot.trustedHeapRecords()
    val reuseSeated = com.xmankevin.lightspot.core.startup.ColdStartWorkPolicy.shouldReuseSnapshotSeatedHeapRecords(
        snapshotTriageKey = snapshot.lastAutoBumpKey,
        storeTriageKey = lastAutoBumpKey ?: fromStore?.lastAutoBumpKey,
        snapshotHeapIds = snapHeaps.map { it.heapId },
        storeHeapIds = storeHeaps.map { it.heapId },
        ignoreHeapIds = setOf(com.xmankevin.lightspot.data.insight.triage.UNCATEGORIZED_HEAP_ID),
    )
    val rulesAlreadyInSnapshot = snapshot.seated &&
        (snapshot.userRules.merges.isNotEmpty() || snapshot.userRules.ignoredSurgeTopics.isNotEmpty())
    val seatedSnapshot = snapshot.seated && snapHeaps.isNotEmpty()
    val heaps = if (seatedSnapshot) {
        snapHeaps
    } else if (reuseSeated) {
        mergeStoreMembersIntoSeatedOrder(snapHeaps, storeHeaps)
    } else when {
        storeHeaps.isNotEmpty() -> storeHeaps
        snapHeaps.isNotEmpty() -> snapHeaps
        else -> emptyList()
    }
    return snapshot.copy(
        listMode = if (seatedSnapshot) snapshot.listMode else fromStore?.listMode ?: snapshot.listMode,
        heapRecords = heaps,
        anomalyAlerts = if (seatedSnapshot || rulesAlreadyInSnapshot) {
            snapshot.anomalyAlerts
        } else {
            fromStore?.anomalyAlerts ?: snapshot.anomalyAlerts
        },
        lastAutoBumpKey = fromStore?.lastAutoBumpKey ?: snapshot.lastAutoBumpKey,
        memberItems = snapshot.memberItems.ifEmpty { fromStore?.memberItems.orEmpty() },
        seated = if (seatedSnapshot) true else reuseSeated && snapshot.seated,
    )
}

private fun layoutFromPeekedInbox(
    inbox: Triple<HomeFeedListMode, List<InboxTriageHeapRecord>, List<AnomalyAlert>>,
    lastAutoBumpKey: String?,
): ColdStartInboxLayout = ColdStartInboxLayout(
    listMode = inbox.first,
    heapRecords = inbox.second,
    anomalyAlerts = inbox.third,
    lastAutoBumpKey = lastAutoBumpKey,
)

private fun bootstrapForInboxLayout(
    peeked: ColdStartFeedBootstrap,
    layout: ColdStartInboxLayout,
): ColdStartFeedBootstrap {
    if (layout.listMode != HomeFeedListMode.AI) {
        val pinLinks = layout.anomalyAlerts.asSequence()
            .flatMap { it.evidenceLinks.asSequence() }
            .filter { it.isNotBlank() }
            .toSet()
        if (pinLinks.isEmpty()) return peeked.copy(inboxLayout = layout)
        return peeked.withPinnedItems(
            AppContainer.coldStartFeed.peekColdStartFeedItemsForFactory()
                .filter { it.link in pinLinks },
        ).copy(inboxLayout = layout)
    }
    val members = layout.memberItems.ifEmpty { peeked.inboxLayout?.memberItems.orEmpty() }
    val withMembers = layout.copy(memberItems = members)
    if (withMembers.seated) {
        return peeked.copy(inboxLayout = withMembers)
    }
    val complete = mergeFeedItemsByLink(peeked.items, members)
    return peeked.copy(
        inboxLayout = withMembers.seatedOnCompleteFeed(
            items = complete,
            followedTitles = com.xmankevin.lightspot.core.startup.ColdStartFeedGate.persistFollowedTitles,
            includeLeftover = true,
        ),
    )
}

private fun resolveColdStartAnomaly(
    rawAlerts: List<AnomalyAlert>,
    items: List<FeedItem>,
    signatures: Set<String>,
): Pair<List<AnomalyAlert>, Set<String>> {
    return liveAnomalyAlerts(
        alerts = rawAlerts,
        feedItems = items,
        readSignatures = signatures,
        nowMs = System.currentTimeMillis(),
    ) to signatures
}

internal fun createHomeViewModel(
    savedStateHandle: SavedStateHandle,
    articleSession: com.xmankevin.lightspot.ui.article.ArticleSessionViewModel,
    homeSearch: HomeSearchViewModel,
): HomeViewModel {
    // 有预热 items+sections 时零等待；禁止为 prune 空转等待 feedRepository（会拖慢冷启动 数百 ms~数秒）
    val cached = AppContainer.coldStartFeed.peekColdStartFeedBootstrap()
    val sections = cached?.sections ?: AppContainer.coldStartFeed.peekColdStartFeedSectionsForFactory()
    val peekedBootstrap = when {
        cached == null -> null
        cached.items.isEmpty() -> cached
        sections != null ->
            if (cached.sections != null) cached else cached.copy(sections = sections)
        else -> null
    }
    val inboxStore = AppContainer.inboxTriageDataStore
    val peekedMode = inboxStore.peekHomeListMode()
    val peekedHeaps = inboxStore.peekHomeHeapRecords()
    val peekedAlerts = inboxStore.peekHomeAnomalyAlerts()
    val signaturesReady = AppContainer.anomalyDismissStore.peekReadSignatures()
    val peekedInbox = if (peekedMode != null && peekedHeaps != null) {
        Triple(peekedMode, peekedHeaps, peekedAlerts.orEmpty())
    } else {
        null
    }
    val summaryPeek = AppContainer.feedCacheStore.peekSummaryCaches()
    val titlesNeedIo = peekedBootstrap != null &&
        peekedBootstrap.items.isNotEmpty() &&
        peekedBootstrap.formattedTitles.size < peekedBootstrap.items.size
    val peekedLayout = peekedBootstrap?.inboxLayout
    val lastBumpPeek = inboxStore.peekLastTriagedCandidateKey()
    val seed =
        if (peekedBootstrap != null &&
            (peekedLayout != null || (peekedInbox != null && signaturesReady != null))
        ) {
            val layout = overlayInboxLayoutWithStore(
                snapshot = peekedLayout,
                store = peekedInbox,
                lastAutoBumpKey = lastBumpPeek,
            ) ?: layoutFromPeekedInbox(peekedInbox!!, lastBumpPeek)
            val summary = if (summaryPeek != null) {
                summaryStateFromCaches(summaryPeek.first, summaryPeek.second, summaryPeek.third)
            } else {
                SummaryState()
            }
            val boot = bootstrapForInboxLayout(peekedBootstrap, layout).withoutRawExtraTitles()
            android.util.Log.i(
                "AppContainer",
                "homeFactory peek-ready items=${boot.items.size} " +
                    "members=${boot.inboxLayout?.memberItems?.size ?: layout.memberItems.size} " +
                    "titles=${boot.formattedTitles.size} titlesNeedIo=$titlesNeedIo " +
                    "inboxLayout=${boot.inboxLayout != null} summary=${summaryPeek != null} " +
                    "heaps=${layout.heapRecords.size}",
            )
            val signatures = signaturesReady ?: emptySet()
            val heapMemberItems = boot.inboxLayout?.memberItems.orEmpty().ifEmpty { layout.memberItems }
            val (alerts, resolvedSignatures) = if (signaturesReady != null) {
                resolveColdStartAnomaly(
                    layout.anomalyAlerts,
                    mergeFeedItemsByLink(boot.items, heapMemberItems),
                    signatures,
                )
            } else {
                layout.anomalyAlerts to signatures
            }
            HomeFactorySeed(
                boot,
                boot.formattedTitles,
                layout.listMode,
                layout.heapRecords,
                summary,
                alerts,
                resolvedSignatures,
                layout.lastAutoBumpKey ?: lastBumpPeek,
                heapMemberItems,
                inboxStore.peekUserRules()
                    ?: layout.userRules,
            )
        } else {
            android.util.Log.i(
                "AppContainer",
                "homeFactory runBlocking feedPeek=${peekedBootstrap != null} inbox=${peekedInbox != null} summary=${summaryPeek != null} sig=${signaturesReady != null}",
            )
            runBlocking(Dispatchers.IO) {
                coroutineScope {
                    val bootstrapDef = async {
                        peekedBootstrap ?: AppContainer.coldStartFeed.awaitColdStartFeedReadyForHome()
                    }
                    val inboxDef = async {
                        peekedInbox ?: run {
                            inboxStore.preloadHomeDisplaySnapshot()
                            Triple(
                                inboxStore.peekHomeListMode() ?: HomeFeedListMode.ORDINARY,
                                inboxStore.peekHomeHeapRecords().orEmpty(),
                                inboxStore.peekHomeAnomalyAlerts().orEmpty(),
                            )
                        }
                    }
                    val signaturesDef = async {
                        signaturesReady ?: AppContainer.anomalyDismissStore.readSignatures()
                    }
                    val summaryDef = async {
                        if (summaryPeek != null) {
                            summaryStateFromCaches(
                                summaryPeek.first,
                                summaryPeek.second,
                                summaryPeek.third,
                            )
                        } else {
                            AppContainer.feedCacheStore.preloadSummaryCaches()
                            val triple = AppContainer.feedCacheStore.peekSummaryCaches()
                            summaryStateFromCaches(triple?.first, triple?.second, triple?.third)
                        }
                    }
                    val ready = bootstrapDef.await()
                    val titles = if (
                        ready.items.isNotEmpty() &&
                        ready.formattedTitles.size < ready.items.size
                    ) {
                        AppContainer.coldStartFeed.readColdStartFormattedTitles(ready.items)
                            .ifEmpty { ready.formattedTitles }
                    } else {
                        ready.formattedTitles
                    }
                    val inbox = inboxDef.await()
                    val lastBump = ready.inboxLayout?.lastAutoBumpKey
                        ?: lastBumpPeek
                        ?: inboxStore.peekLastTriagedCandidateKey()
                        ?: inboxStore.getLastTriagedCandidateKey()
                    val layout = overlayInboxLayoutWithStore(
                        snapshot = ready.inboxLayout,
                        store = inbox,
                        lastAutoBumpKey = lastBump,
                    ) ?: layoutFromPeekedInbox(inbox, lastBump)
                    val boot = bootstrapForInboxLayout(ready, layout).withoutRawExtraTitles()
                    val heapMemberItems = boot.inboxLayout?.memberItems.orEmpty().ifEmpty { layout.memberItems }
                    val (alerts, signatures) = resolveColdStartAnomaly(
                        layout.anomalyAlerts,
                        mergeFeedItemsByLink(boot.items, heapMemberItems),
                        signaturesDef.await(),
                    )
                    HomeFactorySeed(
                        boot,
                        if (boot.formattedTitles.isNotEmpty()) boot.formattedTitles else titles,
                        layout.listMode,
                        layout.heapRecords,
                        summaryDef.await(),
                        alerts,
                        signatures,
                        layout.lastAutoBumpKey ?: lastBump,
                        heapMemberItems,
                        inboxStore.peekUserRules()
                            ?: inboxStore.getUserRules(),
                    )
                }
            }
        }
    return HomeViewModel(
        HomeViewModelDependencies.fromAppContainer(
            coldStartFeedItems = seed.bootstrap.items,
            coldStartFeedSectionsSeed = seed.bootstrap.sections,
            coldStartFormattedTitles = seed.formattedTitles,
            coldStartHomeListMode = seed.listMode,
            coldStartHeapRecords = seed.heapRecords,
            coldStartAnomalyAlerts = seed.anomalyAlerts,
            coldStartAnomalyReadSignatures = seed.anomalyReadSignatures,
            // 工厂已拿到首页分流快照（含空堆）。禁止把 restoreFinished 绑成「堆非空」，
            // 否则摘要先上屏、列表等 collector 再插进来。
            coldStartInboxRestoreReady = true,
            coldStartLastAutoBumpKey = seed.lastAutoBumpKey,
            coldStartSummary = seed.summaryState,
            coldStartHeapMemberItems = seed.heapMemberItems,
            coldStartHomeFeedFilter = HomeFeedFilterPeek(),
            coldStartUserRules = seed.userRules,
        ),
        savedStateHandle = savedStateHandle,
        articleSession = articleSession,
        homeSearch = homeSearch,
    )
}

internal fun homeViewModelFactory(
    articleSession: com.xmankevin.lightspot.ui.article.ArticleSessionViewModel,
    homeSearch: HomeSearchViewModel,
): ViewModelProvider.Factory =
    object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            error("HomeViewModel.Factory 须通过 CreationExtras 创建")
        }

        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
            return createHomeViewModel(extras.createSavedStateHandle(), articleSession, homeSearch) as T
        }
    }
