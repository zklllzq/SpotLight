package com.xmankevin.lightspot.core.startup

import android.util.Log
import com.xmankevin.lightspot.core.lifecycle.ProcessLifecycleCoordinator
import com.xmankevin.lightspot.data.feed.FeedDisplayCopySidecarStore
import com.xmankevin.lightspot.data.feed.FeedDisplayCopySidecarSync
import com.xmankevin.lightspot.data.insight.triage.HomeFeedListMode
import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMergeRule
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.FeedCacheDataStore
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.data.source.feedLinkSetsEqual
import com.xmankevin.lightspot.data.source.isFeedUnchangedForRefresh
import com.xmankevin.lightspot.ui.screens.FeedState
import com.xmankevin.lightspot.ui.screens.HomeSectionInputs
import com.xmankevin.lightspot.ui.screens.SearchState
import com.xmankevin.lightspot.ui.screens.computeHomeFeedSections
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 冷启动 Feed 预热 / prune / 首屏分组。从 [com.xmankevin.lightspot.AppContainer] 抽出，避免再堆公开方法。
 */
class ColdStartFeedHost(
    private val warmup: FeedCacheWarmupCoordinator,
    private val processLifecycle: ProcessLifecycleCoordinator,
    private val feedRepository: () -> FeedRepository?,
    private val feedCacheStore: () -> FeedCacheDataStore?,
    private val favoritesReady: () -> Boolean,
    private val filesDir: () -> File?,
    private val inboxLayoutProvider: () -> ColdStartInboxLayout? = { null },
    private val preloadHomeFeedFilter: suspend () -> Unit = {},
    private val peekReadSignatures: () -> Set<String> = { emptySet() },
) {
    private val coldStartBootstrapMutex = Mutex()
    private val feedCacheWarmupLoadMutex = Mutex()

    @Volatile
    private var coldStartBootstrapResult: ColdStartFeedBootstrap? = null

    @Volatile
    private var coldStartHomePruneDone: Boolean = false

    @Volatile
    private var homeFeedFiltersResetAfterCleanup: Boolean = false

    private val _homePeekReady = MutableStateFlow(false)
    val homePeekReady: StateFlow<Boolean> = _homePeekReady.asStateFlow()

    @Volatile
    private var fullFeedItemsLoaded: Boolean = false

    @Volatile
    private var firstScreenPeekAttempted: Boolean = false

    private val firstScreenStore = ColdStartFirstScreenStore(filesDirProvider = filesDir)

    fun isColdStartHomePruneDone(): Boolean = coldStartHomePruneDone

    fun peekColdStartFeedBootstrap(): ColdStartFeedBootstrap? = coldStartBootstrapResult

    fun peekColdStartFeedItemsForFactory(): List<FeedItem> =
        peekColdStartFeedBootstrap()?.items?.takeIf { it.isNotEmpty() }
            ?: warmup.warmedSnapshot().orEmpty()

    fun peekColdStartFeedSectionsForFactory(): Pair<List<Pair<String, List<FeedItem>>>, List<String>>? =
        peekColdStartFeedBootstrap()?.sections
            ?: warmup.precomputedHomeSections()

    fun markHomeFeedFiltersResetAfterCleanup() {
        homeFeedFiltersResetAfterCleanup = true
    }

    fun consumeHomeFeedFiltersResetAfterCleanup(): Boolean {
        val reset = homeFeedFiltersResetAfterCleanup
        homeFeedFiltersResetAfterCleanup = false
        return reset
    }

    fun clearFeedCacheWarmupAfterCleanup() {
        warmup.clear()
        coldStartBootstrapResult = ColdStartFeedBootstrap(emptyList(), null)
        coldStartHomePruneDone = false
        fullFeedItemsLoaded = false
        firstScreenPeekAttempted = false
        firstScreenStore.clear()
        refreshHomePeekReady()
        Log.i(LOG, "clearFeedCacheWarmupAfterCleanup: warmup + bootstrap cleared")
    }

    fun publishFeedCacheWarmup(items: List<FeedItem>, revision: Long = 0L) {
        warmup.publish(items, revision)
        val boot = coldStartBootstrapResult ?: return
        if (boot.items.isEmpty()) return
        if (isFeedUnchangedForRefresh(boot.items, items)) return
        coldStartBootstrapResult = boot.copy(items = items)
        refreshHomePeekReady()
    }

    fun refreshFeedCacheWarmup() {
        val repo = feedRepository() ?: return
        processLifecycle.launchIo {
            runCatching {
                repo.recoverMissingFavoriteFeedItemsFromSideCaches()
                val items = repo.getCachedOnly()
                if (items.isNotEmpty()) publishFeedCacheWarmup(items)
            }
        }
    }

    suspend fun awaitColdStartFeedItems(): List<FeedItem> {
        if (fullFeedItemsLoaded) {
            return coldStartBootstrapResult?.items.orEmpty()
        }
        return coldStartBootstrapMutex.withLock {
            if (fullFeedItemsLoaded) {
                return@withLock coldStartBootstrapResult?.items.orEmpty()
            }
            val started = android.os.SystemClock.elapsedRealtime()
            val items = loadFeedCacheForBootstrap()
            fullFeedItemsLoaded = true
            if (items.isNotEmpty()) {
                ColdStartFeedGate.launchedWithWarmFeedCache = true
            }
            val previousTitles = coldStartBootstrapResult?.formattedTitles.orEmpty()
            coldStartBootstrapResult = ColdStartFeedBootstrap(
                items = items,
                sections = coldStartBootstrapResult?.sections,
                formattedTitles = formattedTitlesForBootstrap(items, previousTitles),
                inboxLayout = coldStartBootstrapResult?.inboxLayout,
            )
            refreshHomePeekReady()
            Log.i(LOG, "fullFeedLoaded items=${items.size} elapsedMs=${android.os.SystemClock.elapsedRealtime() - started}")
            items
        }
    }

    suspend fun awaitColdStartFeedBootstrap(): ColdStartFeedBootstrap {
        awaitColdStartFeedItems()
        return peekColdStartFeedBootstrap() ?: ColdStartFeedBootstrap(emptyList(), null)
    }

    suspend fun awaitColdStartFeedReadyForHome(): ColdStartFeedBootstrap {
        awaitColdStartFeedItems()
        check(!ColdStartWorkPolicy.shouldPruneFeedCacheOnHomeReadyPath())
        val items = peekColdStartFeedBootstrap()?.items?.takeIf { it.isNotEmpty() }
            ?: warmup.warmedSnapshot().orEmpty()
        if (items.isEmpty()) {
            if (coldStartBootstrapResult == null) {
                coldStartBootstrapResult = ColdStartFeedBootstrap(emptyList(), null)
            }
            refreshHomePeekReady()
            return ColdStartFeedBootstrap(emptyList(), null)
        }
        val ready = peekColdStartFeedBootstrap()
            ?.takeIf { it.sections != null && feedLinkSetsEqual(it.items, items) }
            ?.let {
                it.copy(
                    items = items,
                    formattedTitles = formattedTitlesForBootstrap(items, it.formattedTitles),
                )
            }
            ?: warmup.precomputedHomeSections()?.let { sections ->
                val boot = ColdStartFeedBootstrap(
                    items = items,
                    sections = sections,
                    formattedTitles = formattedTitlesForBootstrap(
                        items,
                        peekColdStartFeedBootstrap()?.formattedTitles.orEmpty(),
                    ),
                    inboxLayout = peekColdStartFeedBootstrap()?.inboxLayout,
                )
                coldStartBootstrapMutex.withLock {
                    coldStartBootstrapResult = boot
                }
                boot
            }
            ?: run {
                val sections = withContext(Dispatchers.Default) {
                    computeHomeFeedSections(
                        HomeSectionInputs.from(
                            SearchState(),
                            FeedState(items = items),
                        ),
                    )
                }
                coldStartBootstrapMutex.withLock {
                    val boot = ColdStartFeedBootstrap(
                        items = items,
                        sections = sections,
                        formattedTitles = formattedTitlesForBootstrap(
                            items,
                            coldStartBootstrapResult?.formattedTitles.orEmpty(),
                        ),
                        inboxLayout = coldStartBootstrapResult?.inboxLayout,
                    )
                    coldStartBootstrapResult = boot
                    warmup.setPrecomputedHomeSections(sections)
                    boot
                }
            }
        refreshHomePeekReady()
        return ready
    }

    fun readColdStartFormattedTitles(items: List<FeedItem>): Map<String, String> =
        formattedTitlesForBootstrap(items, emptyMap())

    suspend fun ensureFeedCacheWarmedForUi(): List<FeedItem> {
        warmup.warmedSnapshot()?.let { return it }
        if (fullFeedItemsLoaded) {
            coldStartBootstrapResult?.items?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        return feedCacheWarmupLoadMutex.withLock {
            warmup.warmedSnapshot()?.let { return it }
            if (fullFeedItemsLoaded) {
                coldStartBootstrapResult?.items?.takeIf { it.isNotEmpty() }?.let { return it }
            }
            loadFeedCacheFromDiskForWarmup()
        }
    }

    suspend fun getFeedCacheForUi(): List<FeedItem> = ensureFeedCacheWarmedForUi()

    suspend fun pruneFeedCacheAfterHomeReady(): List<FeedItem> = pruneFeedCacheBeforeHomeReady()

    /** 覆盖安装 / 配置导入后迁移用：首屏快照里分组的组内次序是否需要清洗。 */
    fun firstScreenInboxHeapsNeedReorder(): Boolean = firstScreenStore.reorderInboxHeapMembers(dryRun = true) > 0

    /** 覆盖安装 / 配置导入后迁移用：清洗首屏快照里分组的组内次序并落盘，返回改动的组数。 */
    fun reorderFirstScreenInboxHeapMembers(): Int = firstScreenStore.reorderInboxHeapMembers(dryRun = false)

    /** 覆盖安装 / 配置导入后迁移用：首屏快照里的合并规则副本是否缺能补上的组名。[authority] 为分流库里的规则。 */
    fun firstScreenMergeRulesNeedTitles(authority: List<InboxTriageHeapMergeRule>): Boolean =
        firstScreenStore.fillInboxMergeRuleTitles(dryRun = true, authority = authority) > 0

    /** 覆盖安装 / 配置导入后迁移用：给首屏快照里的合并规则副本补组名并落盘，返回补上的条数。 */
    fun fillFirstScreenMergeRuleTitles(authority: List<InboxTriageHeapMergeRule>): Int =
        firstScreenStore.fillInboxMergeRuleTitles(dryRun = false, authority = authority)

    fun persistFirstScreenSnapshotWithItems(items: List<FeedItem>, wait: Boolean = false) {
        persistDisplayedHomeSnapshot(items, layout = null, wait = wait)
    }

    /** 把当前已上屏的资讯和已有分组原样写入快照。不重算组序。 */
    fun persistDisplayedHomeSnapshot(
        items: List<FeedItem>,
        layout: ColdStartInboxLayout?,
        wait: Boolean = false,
    ) {
        val boot = peekColdStartFeedBootstrap() ?: return
        val layoutToKeep = layout ?: boot.inboxLayout
        coldStartBootstrapResult = boot.copy(inboxLayout = layoutToKeep)
        val full = boot.copy(
            items = items.ifEmpty { boot.items },
            inboxLayout = layoutToKeep,
        )
        if (wait) {
            persistFirstScreenSnapshotNow(full)
        } else {
            persistFirstScreenSnapshot(full)
        }
    }

    fun persistFirstScreenSnapshot(full: ColdStartFeedBootstrap) {
        val slice = firstScreenSnapshotSlice(full, requireFullFeed = true) ?: return
        processLifecycle.launchIo {
            writeFirstScreenSnapshot(full, slice)
        }
    }

    fun persistFirstScreenSnapshotNow(
        full: ColdStartFeedBootstrap,
        requireFullFeed: Boolean = false,
    ) {
        val slice = firstScreenSnapshotSlice(full, requireFullFeed) ?: return
        writeFirstScreenSnapshot(full, slice)
    }

    private fun firstScreenSnapshotSlice(
        full: ColdStartFeedBootstrap,
        requireFullFeed: Boolean,
    ): ColdStartFeedBootstrap? {
        if (requireFullFeed && !fullFeedItemsLoaded) return null
        if (full.items.isEmpty() || full.sections == null) return null
        val complete = withCompleteDateSections(full)
        val peekLimit = ColdStartWorkPolicy.firstScreenPeekItemLimit()
        val knownComplete = maxOf(
            complete.persistedFullItemCount,
            complete.inboxLayout?.memberItems?.size ?: 0,
            warmup.warmedSnapshot()?.size ?: 0,
        )
        val inboxLayout = complete.inboxLayout
        val seatedGroups = inboxLayout != null &&
            inboxLayout.seated &&
            inboxLayout.heapRecords.isNotEmpty()
        if (!seatedGroups &&
            complete.items.size <= peekLimit &&
            knownComplete > complete.items.size
        ) {
            return null
        }
        check(ColdStartWorkPolicy.shouldSliceFirstScreenSnapshotToPeekLimit())
        val limit = peekLimit
        val passed = complete.inboxLayout
        val live = coldStartBootstrapResult?.inboxLayout
        val layout = when {
            live != null && live.seated && live.heapRecords.isNotEmpty() -> live
            passed != null && passed.seated && passed.heapRecords.isNotEmpty() -> passed
            else -> inboxLayoutProvider() ?: passed ?: live
        }
        val sliced = if (layout != null && layout.listMode == HomeFeedListMode.AI) {
            if (layout.seated) {
                complete.firstScreenSlice(limit).copy(inboxLayout = layout)
                    .withRetainedExtraTitles(complete.formattedTitles)
                    .withoutRawExtraTitles()
            } else {
                complete.withAiFirstScreen(
                    limit,
                    layout,
                    ColdStartFeedGate.persistFollowedTitles,
                )
            }
        } else {
            val pinLinks = layout?.anomalyAlerts.orEmpty()
                .asSequence()
                .flatMap { it.evidenceLinks.asSequence() }
                .filter { it.isNotBlank() }
                .toSet()
            val pinItems = if (pinLinks.isEmpty()) {
                emptyList()
            } else {
                complete.items.filter { it.link in pinLinks }
            }
            complete.firstScreenSlice(limit).withPinnedItems(pinItems, complete.formattedTitles)
                .copy(inboxLayout = layout)
        }
        return sliced.copy(datePrefixOfComplete = true)
    }

    private fun withCompleteDateSections(full: ColdStartFeedBootstrap): ColdStartFeedBootstrap {
        val grouped = full.groupedItemCount()
        if (grouped >= full.items.size && grouped > 0) {
            return full.copy(persistedFullItemCount = maxOf(full.persistedFullItemCount, full.items.size))
        }
        val sections = computeHomeFeedSections(
            HomeSectionInputs.from(
                SearchState(),
                FeedState(items = full.items),
            ),
        )
        return full.copy(
            sections = sections,
            persistedFullItemCount = maxOf(full.persistedFullItemCount, full.items.size),
        )
    }

    private fun writeFirstScreenSnapshot(
        full: ColdStartFeedBootstrap,
        slice: ColdStartFeedBootstrap,
    ) {
        val live = coldStartBootstrapResult?.inboxLayout
        val seated = if (live != null && live.seated && live.heapRecords.isNotEmpty()) {
            live
        } else {
            slice.inboxLayout
        }
        val sliceToWrite = if (seated === slice.inboxLayout) slice else slice.copy(inboxLayout = seated)
        Log.i(
            LOG,
            "persistFirstScreenSnapshot items=${sliceToWrite.items.size} " +
                "heaps=${seated?.heapRecords?.size ?: 0} " +
                "members=${seated?.memberItems?.size ?: 0} " +
                "key=${seated?.lastAutoBumpKey.orEmpty()} " +
                "seated=${seated?.seated == true}",
        )
        val written = overlayHeapIndexTitles(sliceToWrite)
        firstScreenStore.write(
            written,
            FeedCacheWarmupCoordinator.buildSignature(full.items),
        )
    }

    suspend fun publishFirstScreenPeekIfAvailable() {
        if (!ColdStartWorkPolicy.shouldPublishFirstScreenPeekBeforeFullCache()) return
        if (firstScreenPeekAttempted) return
        firstScreenPeekAttempted = true
        if (_homePeekReady.value) return
        val started = android.os.SystemClock.elapsedRealtime()
        coroutineScope {
            val filterJob = async { preloadHomeFeedFilter() }
            firstScreenStore.read()?.let { snapshot ->
                val paint = snapshot.forFirstPaint()
                filterJob.await()
                applyFirstScreenPeek(paint, "snapshot", started)
                if (ColdStartWorkPolicy.isOversizedFirstScreenForPaint(snapshot.groupedItemCount())) {
                    processLifecycle.launchIo {
                        firstScreenStore.write(
                            paint.copy(datePrefixOfComplete = true),
                            FeedCacheWarmupCoordinator.buildSignature(snapshot.items),
                        )
                    }
                }
                return@coroutineScope
            }
            val limit = ColdStartWorkPolicy.firstScreenPeekItemLimit()
            val prefix = runCatching {
                feedCacheStore()?.peekCachedItemsPrefix(limit).orEmpty()
            }.getOrDefault(emptyList())
            if (prefix.isEmpty()) {
                check(ColdStartWorkPolicy.shouldPublishEmptyFirstScreenWhenCacheMissing())
                filterJob.await()
                publishEmptyFirstScreenPeek(started)
                return@coroutineScope
            }
            val sections = withContext(Dispatchers.Default) {
                computeHomeFeedSections(
                    HomeSectionInputs.from(
                        SearchState(),
                        FeedState(items = prefix),
                    ),
                )
            }
            filterJob.await()
            applyFirstScreenPeek(
                ColdStartFeedBootstrap(
                    items = prefix,
                    sections = sections,
                    formattedTitles = formattedTitlesForPeek(prefix),
                    inboxLayout = inboxLayoutProvider(),
                ).forFirstPaint(),
                "prefix",
                started,
            )
        }
    }

    private fun publishEmptyFirstScreenPeek(startedElapsedMs: Long) {
        if (_homePeekReady.value || fullFeedItemsLoaded) return
        coldStartBootstrapResult = ColdStartFeedBootstrap(
            items = emptyList(),
            sections = emptyList<Pair<String, List<FeedItem>>>() to emptyList(),
        )
        refreshHomePeekReady()
        Log.i(
            LOG,
            "firstScreenPeek source=empty items=0 elapsedMs=" +
                "${android.os.SystemClock.elapsedRealtime() - startedElapsedMs}",
        )
    }

    fun ensureColdStartFeedBootstrapStarted() {
        processLifecycle.launchIo {
            runCatching {
                publishFirstScreenPeekIfAvailable()
            }.onFailure { e -> Log.w(LOG, "coldStart feed bootstrap failed", e) }
        }
    }

    private suspend fun pruneFeedCacheBeforeHomeReady(): List<FeedItem> {
        val current = peekColdStartFeedBootstrap()?.items?.takeIf { it.isNotEmpty() }
            ?: warmup.warmedSnapshot().orEmpty()
        if (coldStartHomePruneDone) return current
        val repo = feedRepository()
        if (repo == null || !favoritesReady()) {
            return current
        }
        coldStartHomePruneDone = true
        val removed = runCatching { repo.pruneOldCache() }.getOrDefault(emptySet()) +
            runCatching { repo.purgeNotInterestedPlaceholderFeedItemsFromCache() }
                .getOrDefault(emptySet()) +
            runCatching { repo.reconcileUnsubscribedFeedCache() }.getOrDefault(emptySet())
        val items = (warmup.warmedSnapshot() ?: runCatching { repo.getCachedOnly() }.getOrDefault(current))
            .let { snapshot -> if (removed.isEmpty()) snapshot else snapshot.filter { it.link !in removed } }
        if (removed.isEmpty()) {
            return items.ifEmpty { current }
        }
        Log.i(LOG, "coldStart prune before home: removed=${removed.size} items=${items.size}")
        coldStartBootstrapMutex.withLock {
            val boot = coldStartBootstrapResult
            val filteredSections = boot?.sections?.let { (groups, labels) ->
                val nextGroups = groups.map { (label, list) ->
                    label to list.filter { it.link !in removed }
                }.filter { it.second.isNotEmpty() }
                nextGroups to labels
            }
            coldStartBootstrapResult = ColdStartFeedBootstrap(
                items = items,
                sections = filteredSections ?: boot?.sections,
                formattedTitles = formattedTitlesForBootstrap(items, boot?.formattedTitles.orEmpty()),
                inboxLayout = boot?.inboxLayout,
                persistedFullItemCount = maxOf(boot?.persistedFullItemCount ?: 0, items.size),
                datePrefixOfComplete = boot?.datePrefixOfComplete == true,
            )
            refreshHomePeekReady()
        }
        if (items.isNotEmpty()) {
            warmup.publish(items)
            peekColdStartFeedBootstrap()?.sections?.let { sections ->
                warmup.setPrecomputedHomeSections(sections)
            }
        }
        return items.ifEmpty { current }
    }

    /** 落盘前用列表索引补组成员 DCS；不 fillFromDisk，不挡 peek / Factory。 */
    private fun overlayHeapIndexTitles(boot: ColdStartFeedBootstrap): ColdStartFeedBootstrap {
        val extras = boot.itemsOutsideDatePrefix()
        if (extras.isEmpty()) return boot.withoutRawExtraTitles()
        val store = feedDisplayCopyStoreForBootstrap() ?: return boot.withoutRawExtraTitles()
        val maps = runCatching {
            store.ensureListTitleIndexHydrated()
            FeedDisplayCopySidecarSync.readDisplayMaps(store, extras, fillFromDisk = false)
        }.getOrDefault(FeedDisplayCopySidecarSync.DisplayMaps(emptyMap(), emptyMap()))
        return boot.withHeapSidecarTitles(maps.formattedTitles)
    }

    private fun formattedTitlesForPeek(items: List<FeedItem>): Map<String, String> {
        if (items.isEmpty()) return emptyMap()
        val store = feedDisplayCopyStoreForBootstrap() ?: return emptyMap()
        return runCatching {
            FeedDisplayCopySidecarSync.readFirstScreenMaps(store, items, limit = items.size).formattedTitles
        }.getOrDefault(emptyMap())
    }

    private fun applyFirstScreenPeek(
        boot: ColdStartFeedBootstrap,
        source: String,
        startedElapsedMs: Long,
    ) {
        if (boot.items.isEmpty() || boot.sections == null) return
        if (fullFeedItemsLoaded) return
        coldStartBootstrapResult = boot
        ColdStartFeedGate.launchedWithWarmFeedCache = true
        ColdStartFeedGate.heapOrderLocked = boot.inboxLayout != null
        com.xmankevin.lightspot.ui.screens.HomeColdStartHeapWarmup.launch(
            boot,
            peekReadSignatures,
        ) { block ->
            processLifecycle.launchIo { block() }
        }
        refreshHomePeekReady()
        Log.i(
            LOG,
            "firstScreenPeek source=$source items=${boot.items.size} " +
                "members=${boot.inboxLayout?.memberItems?.size ?: 0} " +
                "heaps=${boot.inboxLayout?.heapRecords?.size ?: 0} " +
                "inboxLayout=${boot.inboxLayout != null} " +
                "elapsedMs=${android.os.SystemClock.elapsedRealtime() - startedElapsedMs}",
        )
    }

    private fun refreshHomePeekReady() {
        val boot = coldStartBootstrapResult
        val sections = boot?.sections ?: warmup.precomputedHomeSections()
        val ready = boot != null && (boot.items.isEmpty() || sections != null)
        if (_homePeekReady.value == ready) return
        _homePeekReady.value = ready
        if (ready) {
            Log.i(LOG, "homePeekReady items=${boot.items.size} sections=${sections != null}")
        }
    }

    private fun formattedTitlesForBootstrap(
        items: List<FeedItem>,
        existing: Map<String, String>,
    ): Map<String, String> {
        if (items.isEmpty()) return emptyMap()
        if (items.all { existing[it.link].orEmpty().isNotEmpty() }) {
            return existing.filterKeys { link -> items.any { it.link == link } }
        }
        val store = feedDisplayCopyStoreForBootstrap() ?: return existing
        val read = runCatching {
            store.ensureListTitleIndexHydrated()
            val fromIndex = FeedDisplayCopySidecarSync.readDisplayMaps(
                store,
                items,
                fillFromDisk = false,
            ).formattedTitles
            if (fromIndex.isNotEmpty()) fromIndex
            else FeedDisplayCopySidecarSync.readFirstScreenMaps(store, items).formattedTitles
        }.getOrDefault(emptyMap())
        return if (read.isNotEmpty()) existing + read else existing
    }

    private fun feedDisplayCopyStoreForBootstrap(): FeedDisplayCopySidecarStore? {
        feedRepository()?.let { return it.feedDisplayCopySidecarStore() }
        val dir = filesDir()?.let { File(it, "feed_display_copy") } ?: return null
        return FeedDisplayCopySidecarStore(dir)
    }

    private suspend fun loadFeedCacheForBootstrap(): List<FeedItem> {
        warmup.warmedSnapshot()?.let { return it }
        return feedCacheWarmupLoadMutex.withLock {
            warmup.warmedSnapshot()?.let { return it }
            loadFeedCacheFromDiskForWarmup()
        }
    }

    private suspend fun loadFeedCacheFromDiskForWarmup(): List<FeedItem> {
        val repo = feedRepository()
        if (repo == null) {
            val store = feedCacheStore() ?: return emptyList()
            return withContext(Dispatchers.IO) {
                store.getCachedItems().also { items ->
                    if (items.isNotEmpty()) publishFeedCacheWarmup(items)
                }
            }
        }
        return withContext(Dispatchers.IO) {
            repo.recoverMissingFavoriteFeedItemsFromSideCaches()
            repo.getCachedOnly().also { items ->
                if (items.isNotEmpty()) publishFeedCacheWarmup(items)
            }
        }
    }

    private companion object {
        const val LOG = "AppContainer"
    }
}
