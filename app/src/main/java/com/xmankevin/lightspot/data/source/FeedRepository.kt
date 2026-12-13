package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.core.concurrent.JoinableSingleFlight
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.article.ARTICLE_BLOCK_CACHE_VERSION
import com.xmankevin.lightspot.data.article.ArticleContentEngine
import com.xmankevin.lightspot.data.model.ArticleBlock
import com.xmankevin.lightspot.data.parser.ArticleContentNormalizer
import com.xmankevin.lightspot.data.parser.ArticleContentQualityGate
import com.xmankevin.lightspot.data.parser.NormalizeStatus
import com.xmankevin.lightspot.data.prefs.ArticleBlockCacheEntry
import com.xmankevin.lightspot.data.prefs.FeedCacheItemsPersistence
import com.xmankevin.lightspot.data.prefs.FeedDescriptionHtmlPolicy
import com.xmankevin.lightspot.util.time.parsePubDateForLabel
import com.xmankevin.lightspot.data.prefs.FeedCacheDataStore
import com.xmankevin.lightspot.data.article.pdf.ArticlePdfDocumentStore
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.RssConditionalGetStore
import com.xmankevin.lightspot.data.prefs.RssSourceDataStore
import com.xmankevin.lightspot.data.prefs.InboxTriageHomeSnapshot
import com.xmankevin.lightspot.data.prefs.SummaryCache
import com.xmankevin.lightspot.data.prefs.TranslationCacheEntry
import com.xmankevin.lightspot.data.model.ArticleBlockJson
import com.xmankevin.lightspot.data.migration.ArticleBlockCacheUpgrade
import com.xmankevin.lightspot.util.article.ArticleBlockSidecarPersistence
import com.xmankevin.lightspot.util.cleanup.CoilCacheCleaner
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import android.util.Log
import androidx.core.text.HtmlCompat
import okhttp3.OkHttpClient
import java.io.File
import java.nio.charset.Charset
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

import com.xmankevin.lightspot.data.article.ArticleDetailSnapshotRepository
class FeedRepository(
    internal val feedCache: FeedCacheDataStore,
    internal val favoritesDataStore: FavoritesDataStore,
    private val rssSourceDataStore: RssSourceDataStore,
    private val articleDetailSnapshotRepository: ArticleDetailSnapshotRepository,
    rssConditionalGetStore: RssConditionalGetStore? = null,
    private val runtime: FeedRepositoryRuntime? = null,
    internal val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    internal val rssConditionalGetStore = rssConditionalGetStore
        ?: RssConditionalGetStore(File(feedCache.applicationFilesDir(), "rss_conditional_get"))
    private val rt get() = runtime ?: error("FeedRepositoryRuntime 尚未装配")
    internal val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .dns(IPv4PreferringDns)
        .build()
    private val blockCacheUpgradeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val blockCacheUpgradeMutex = java.util.concurrent.ConcurrentHashMap<String, Mutex>()

    private val fetchSemaphore = Semaphore(8)

    /** 列表 read-modify-write 单锁：prune / purge / merge / 刷新提交不得交错覆盖。 */
    private val feedListMutationMutex = Mutex()

    /** 全表 RSS 刷新单飞：冷启动 launch+resume 并发时加入同一轮，不另开网络+写盘。 */
    private val fetchAndMergeSingleFlight = JoinableSingleFlight<List<FeedItem>>()

    internal suspend fun <T> withFeedListMutation(block: suspend () -> T): T =
        feedListMutationMutex.withLock { block() }

    companion object {
        internal const val TAG = "FeedRepository"

        /**
         * 单测注入 RSS 拉取结果，避免真实网络；非测试环境须保持 null。
         */
        @Volatile
        internal var rssFeedFetcherForTest: (suspend (FeedSource) -> List<FeedItem>)? = null
    }

    /**
     * 增量更新：网络拉取在锁外；提交时对最新磁盘缓存合并后写盘。
     * 并发调用加入同一轮（[fetchAndMergeSingleFlight]），禁止用开拉前的旧快照盖新列表。
     */
    suspend fun fetchAndMergeFeeds(): List<FeedItem> = withContext(Dispatchers.IO) {
        fetchAndMergeSingleFlight.joinOrRun(
            onJoin = { Log.i(TAG, "fetchAndMergeFeeds: join in-flight") },
        ) {
            recoverMissingFavoriteFeedItemsFromSideCaches()
            reconcileUnsubscribedFeedCache()
            val fromDataStore = rssSourceDataStore.getSources()
            val sources = fromDataStore.ifEmpty { FeedSources.FIXED_SOURCES }
            val results = coroutineScope {
                val tasks = sources.map { src ->
                    async {
                        fetchSemaphore.withPermit {
                            val feedUrlForRss = if (fromDataStore.isNotEmpty()) src.url else null
                            val testFetcher = rssFeedFetcherForTest
                            if (testFetcher != null) {
                                testFetcher(src)
                            } else {
                                runCatching { fetchFeed(src.url, src.name, feedUrlForRss) }
                                    .onFailure { e ->
                                        Log.w(
                                            TAG,
                                            "fetchFeed failed: source=${src.name}, url=${src.url}, " +
                                                "type=${e.javaClass.simpleName}, message=${e.message}",
                                            e,
                                        )
                                    }
                                    .getOrElse { emptyList() }
                            }
                        }
                    }
                }
                tasks.awaitAll()
            }
            val favorites = favoritesDataStore.getFavoriteLinks()
            withFeedListMutation {
                val latest = feedCache.getCachedItems()
                val merged = FeedFetchMergePolicy.mergeFetchedIntoLatestCache(
                    latestCache = latest,
                    sources = sources,
                    fetchedBySource = results,
                    favoriteLinks = favorites,
                    parsePubDate = ::parsePubDate,
                    storedHtmlFingerprints = feedCache.getDescriptionHtmlFingerprints(),
                    admitCutoffMs = feedCache.refreshAdmitCutoffMs(),
                )
                val sidecarPersistItems = FeedSidecarRefreshPolicy.itemsNeedingPersist(
                    mergedResult = merged.items,
                    cachedByLink = latest.associateBy { it.link },
                    updatedSourceNames = merged.updatedSourceNames,
                )
                Log.i(
                    TAG,
                    "fetchAndMergeFeeds: commit latest=${latest.size} merged=${merged.items.size} " +
                        "updatedSources=${merged.updatedSourceNames.size}",
                )
                feedCache.saveItems(
                    merged.items,
                    favorites,
                    sidecarPersistLinks = sidecarPersistItems.map { it.link }.toSet(),
                )
            }
        }
    }

    /**
     * 清理超过 maxAgeDays 的非收藏文章缓存。
     * @return 本次被移除的文章 link 集合，供推理任务历史等联动清理使用
     */
    suspend fun pruneOldCache(maxAgeDays: Int = FeedCachePrunePolicy.DEFAULT_RETENTION_DAYS): Set<String> = withContext(Dispatchers.IO) {
        val cutoff = feedCache.beginAgePrune(maxAgeDays)
        val removedLinks = withFeedListMutation {
            val cached = feedCache.getCachedItems()
            if (cached.isEmpty()) return@withFeedListMutation emptySet()
            val favoriteLinks = favoritesDataStore.getFavoriteLinks()
            val (filtered, removed) = FeedCachePrunePolicy.filterItemsForPrune(
                cached = cached,
                retainLinks = favoriteLinks,
                cutoffMs = cutoff,
                parsePubDate = ::parsePubDate,
            )
            if (filtered.size != cached.size) {
                feedCache.saveItems(filtered, favoriteLinks)
            }
            removed
        }
        // A5：列表移除即时删对应正文块/详情快照孤儿（removedLinks 已排除收藏；删除幂等）
        if (removedLinks.isNotEmpty()) {
            runCatching { feedCache.deleteArticleBlockCaches(removedLinks) }
            runCatching { feedCache.deleteFeedDisplayCopySidecars(removedLinks) }
            runCatching { articleDetailSnapshotRepository.deleteForLinks(removedLinks) }
            runCatching { ArticlePdfDocumentStore.deleteForLinks(rt.appContext, removedLinks) }
        }
        removedLinks
    }

    /** 订阅表里已没有的源：删未收藏列表项及其关联缓存，收藏留下。订阅表为空时按内置源判定。 */
    suspend fun reconcileUnsubscribedFeedCache(): Set<String> = withContext(Dispatchers.IO) {
        val sources = rssSourceDataStore.getSources().ifEmpty { FeedSources.FIXED_SOURCES }
        val favorites = favoritesDataStore.getFavoriteLinks()
        val removed = withFeedListMutation {
            val cached = feedCache.getCachedItems()
            RssSubscriptionScopePolicy.unfavoritedOutsideSubscriptions(cached, favorites, sources).also { gone ->
                if (gone.isNotEmpty()) feedCache.saveItems(cached.filter { it.link !in gone }, favorites, allowEmptyOverwrite = true)
            }
        }
        if (removed.isNotEmpty()) purgeRemovedFeedItemCaches(removed, rt.appContext)
        removed
    }

    /**
     * 对指定 link 应用与 [pruneOldCache] 相同的非收藏超龄策略：从 feed 列表移除并清理正文块/详情快照。
     * @return 实际从 feed 缓存移除的 link
     */
    suspend fun purgeFeedCacheLinksPastRetention(
        links: Set<String>,
        maxAgeDays: Int = FeedCachePrunePolicy.DEFAULT_RETENTION_DAYS,
    ): Set<String> = withContext(Dispatchers.IO) {
        if (links.isEmpty()) return@withContext emptySet()
        val favorites = favoritesDataStore.getFavoriteLinks()
        val cutoff = feedCache.beginAgePrune(maxAgeDays)
        val toRemove = withFeedListMutation {
            val cached = feedCache.getCachedItems()
            val byLink = cached.associateBy { it.link }
            val removing = links.filter { link ->
                val item = byLink[link] ?: return@filter false
                FeedCachePrunePolicy.shouldRemoveForAgePrune(item, favorites, cutoff, ::parsePubDate) ||
                    NotInterestedFeedItemRecovery.isPlaceholderFeedItem(item)
            }.toSet()
            if (removing.isEmpty()) return@withFeedListMutation emptySet()
            val filtered = cached.filter { it.link !in removing }
            feedCache.saveItems(filtered, favorites)
            removing
        }
        if (toRemove.isEmpty()) return@withContext emptySet()
        purgeArticleSideCaches(toRemove)
        runCatching { feedCache.deleteFeedDisplayCopySidecars(toRemove) }
        Log.i(TAG, "purgeFeedCacheLinksPastRetention: removed=${toRemove.size}")
        toRemove
    }

    /**
     * 从不感兴趣预向量化/快照回填产生的占位项，以及仍标记为不感兴趣的条目，移出主 feed 列表（收藏除外）。
     * 占位数据保留在 [NotInterestedFeedItemSnapshotStore]，供不感兴趣页与后台 encode。
     */
    suspend fun purgeNotInterestedPlaceholderFeedItemsFromCache(): Set<String> = withContext(Dispatchers.IO) {
        val favorites = favoritesDataStore.getFavoriteLinks()
        val niLinks = rt.notInterestedDataStore.getNotInterestedLinks()
        val (toRemove, placeholderOnly) = withFeedListMutation {
            val cached = feedCache.getCachedItems()
            val removing = cached.filter { item ->
                item.link !in favorites && (
                    item.link in niLinks ||
                        NotInterestedFeedItemRecovery.isPlaceholderFeedItem(item)
                    )
            }.map { it.link }.toSet()
            if (removing.isEmpty()) return@withFeedListMutation emptySet<String>() to emptySet<String>()
            val filtered = cached.filter { it.link !in removing }
            feedCache.saveItems(filtered, favorites)
            val placeholders = removing.filter { link ->
                cached.any { it.link == link && NotInterestedFeedItemRecovery.isPlaceholderFeedItem(it) }
            }.toSet()
            removing to placeholders
        }
        if (toRemove.isEmpty()) return@withContext emptySet()
        if (placeholderOnly.isNotEmpty()) {
            purgeArticleSideCaches(placeholderOnly)
        }
        runCatching { feedCache.deleteFeedDisplayCopySidecars(toRemove) }
        Log.i(TAG, "purgeNotInterestedPlaceholderFeedItemsFromCache: removed=${toRemove.size}")
        toRemove
    }

    /** 删除指定 link 的正文块、详情快照与 PDF 原件 / 译本（稍后阅读超龄清理等场景）。 */
    suspend fun purgeArticleSideCaches(links: Set<String>) = withContext(Dispatchers.IO) {
        if (links.isEmpty()) return@withContext
        runCatching { feedCache.deleteArticleBlockCaches(links) }
        runCatching { articleDetailSnapshotRepository.deleteForLinks(links) }
        runCatching { ArticlePdfDocumentStore.deleteForLinks(rt.appContext, links) }
    }

    /** 列表项被移除时删 Feed 卡展示副本（不走 [deleteArticleBlockCaches]）。 */
    suspend fun deleteFeedDisplayCopySidecars(links: Collection<String>) = withContext(Dispatchers.IO) {
        if (links.isEmpty()) return@withContext
        runCatching { feedCache.deleteFeedDisplayCopySidecars(links) }
    }

    /** Feed 卡展示副本：手动清理整库清；后台清扫保留资讯列表 + [extraKeepLinks]（收藏、稍后读）之外的孤儿。 */
    suspend fun clearAllFeedDisplayCopySidecars() = feedCache.clearAllFeedDisplayCopySidecars()
    suspend fun pruneFeedDisplayCopyOrphans(extraKeepLinks: Set<String>) = feedCache.pruneFeedDisplayCopyOrphans(extraKeepLinks)

    /**
     * 清除单篇资讯的正文侧缓存及关联数据（译文、AI 速览、收藏摘要、关联播客、推理历史等）。
     * 不删除 feed 列表项本身、收藏/已读/不感兴趣标记。
     */
    suspend fun clearArticleAssociatedCaches(link: String) = withContext(Dispatchers.IO) {
        if (link.isBlank()) return@withContext
        purgeArticleSideCaches(setOf(link))
        runCatching { deleteTranslationCache(link) }
        runCatching { rt.articleInsightDataStore.remove(link) }
        runCatching { rt.favoriteAutoSummaryDataStore.remove(link) }
        runCatching {
            rt.inferenceTaskHistoryDataStore.removeRecordsWithArticleLinks(setOf(link))
        }
        runCatching {
            rt.podcastDataStore.getByArticleLink(link)?.let { entry ->
                rt.podcastDataStore.remove(entry.id)
            }
        }
        clearTranslatedNormalizedTextCache()
    }

    private suspend fun evictCoilCachesBeforeArticleReload(current: FeedItem) {
        runCatching {
            val ctx = rt.appContext
            CoilCacheCleaner.evictAllCachesForArticleLinks(
                context = ctx,
                links = setOf(current.link),
                feedRepository = this,
            )
        }
    }

    /** 从对应 RSS 源拉取最新条目并写回 feed 缓存；未命中 RSS 时返回带上 RSS 正文 HTML 的 [current]。 */
    suspend fun refreshFeedItemFromRss(item: FeedItem): FeedItem = withContext(Dispatchers.IO) {
        val current = withDescriptionHtml(item)
        val fromDataStore = rssSourceDataStore.getSources()
        val sources = fromDataStore.ifEmpty { FeedSources.FIXED_SOURCES }
        val sourceEntry = sources.find { it.name == current.source }
            ?: current.sourceUrl?.let { url -> sources.find { it.url == url } }
            ?: return@withContext current
        val fetched = rssFeedFetcherForTest?.invoke(sourceEntry)
            ?: runCatching {
                fetchSemaphore.withPermit {
                    val feedUrlForRss = if (fromDataStore.isNotEmpty()) sourceEntry.url else null
                    fetchFeed(sourceEntry.url, sourceEntry.name, feedUrlForRss)
                }
            }.onFailure { e ->
                Log.w(TAG, "refreshFeedItemFromRss failed: source=${sourceEntry.name}, link=${current.link}", e)
            }.getOrElse { emptyList() }
        val fresh = fetched.find { it.link == current.link } ?: return@withContext current
        val updated = FeedFetchMergePolicy.mergeFromRssRefresh(current, fresh)
        mergeFeedItemsToCache(listOf(updated))
        updated
    }

    data class ArticleReloadOutcome(
        val feedItem: FeedItem,
        val blocks: List<ArticleBlock>,
        val isFullText: Boolean,
        /** 重新加载仍可能需要文件或网页渲染接手；不能把所有未取到全文的情况都当空正文。 */
        val attempt: ArticleContentEngine.FullTextFetchAttempt? = null,
    )

    /**
     * 文章页「重新加载」：清关联缓存 → RSS 元数据刷新 → RSS 摘要 + 网络全文抓取并落盘。
     */
    suspend fun reloadArticleFromNetwork(current: FeedItem): ArticleReloadOutcome = withContext(Dispatchers.IO) {
        runCatching { evictCoilCachesBeforeArticleReload(current) }
        clearArticleAssociatedCaches(current.link)
        val refreshedItem = refreshFeedItemFromRss(current)
        val loaded = loadFreshBlocksAfterCacheClear(refreshedItem)
        runCatching {
            articleDetailSnapshotRepository.rebuildForLink(
                refreshedItem.link,
                ignoreUiProtection = true,
            )
        }.onFailure { Log.w(TAG, "reloadArticleFromNetwork: force snapshot rebuild failed", it) }
        loaded
    }

    private suspend fun loadFreshBlocksAfterCacheClear(item: FeedItem): ArticleReloadOutcome {
        var blocks = emptyList<ArticleBlock>()
        val html = item.descriptionHtml?.takeIf { it.isNotBlank() }
        if (html != null) {
            val normalized = ArticleContentNormalizer.normalizeFromHtml(html, item.link)
            blocks = ArticleContentNormalizer.resolveBlockMediaUrls(normalized.blocks, item.link)
            if (blocks.isNotEmpty()) {
                val quality = ArticleContentQualityGate.evaluate(blocks, item.title)
                saveArticleBlockCache(
                    item.link,
                    ArticleBlockCacheEntry(
                        blockJson = ArticleBlockJson.toJson(blocks),
                        blockVersion = ARTICLE_BLOCK_CACHE_VERSION,
                        normalizeStatus = when (normalized.status) {
                            NormalizeStatus.SUCCESS -> "SUCCESS"
                            NormalizeStatus.PARTIAL -> "PARTIAL"
                            NormalizeStatus.FAILED -> "FAILED"
                        },
                        normalizeErrorCode = normalized.errorCode,
                        migratedAt = System.currentTimeMillis(),
                        rawContentBackup = html.take(FeedCacheItemsPersistence.MAX_FEED_DESCRIPTION_HTML_CHARS),
                        isFullTextVersion = false,
                        contentSource = "rss_summary",
                        qualityScore = quality.score,
                    ),
                )
            }
        }
        val fullTextAttempt = rt.articleContentEngine.mergeAndPersistFullTextIfBetter(
            link = item.link,
            title = item.title,
            currentBlocks = blocks,
        )
        val fullTextOutcome = fullTextAttempt.outcome
        return ArticleReloadOutcome(
            feedItem = item,
            blocks = fullTextOutcome?.blocks ?: blocks,
            isFullText = fullTextOutcome?.isFullTextVersion == true,
            attempt = fullTextAttempt,
        )
    }

    /**
     * 稍后阅读超龄清理：从 feed 列表移除指定 link，并联动删正文块/详情快照。
     * 收藏 link 由调用方排除，避免误删收藏正文缓存。
     */
    suspend fun purgeReadLaterArticleCaches(links: Set<String>) = withContext(Dispatchers.IO) {
        if (links.isEmpty()) return@withContext
        withFeedListMutation {
            val cached = feedCache.getCachedItems()
            val filtered = cached.filter { it.link !in links }
            if (filtered.size != cached.size) {
                val favorites = favoritesDataStore.getFavoriteLinks()
                feedCache.saveItems(filtered, favorites)
            }
        }
        purgeArticleSideCaches(links)
    }

    /**
     * 打开「稍后阅读」等场景：若 [FeedItem] 缺 RSS HTML，从 feed 缓存或正文块侧车补全字段。
     */
    suspend fun enrichFeedItemFromSideCaches(item: FeedItem): FeedItem = withContext(Dispatchers.IO) {
        if (!item.descriptionHtml.isNullOrBlank()) return@withContext item
        getCachedItemByLink(item.link)?.let { cached ->
            if (!cached.descriptionHtml.isNullOrBlank() || cached.description.length > item.description.length) {
                return@withContext item.copy(
                    descriptionHtml = cached.descriptionHtml?.takeIf { it.isNotBlank() },
                    description = if (cached.description.length > item.description.length) {
                        cached.description
                    } else {
                        item.description
                    },
                )
            }
        }
        val snap = articleDetailSnapshotRepository.read(item.link)
        val block = feedCache.getArticleBlockCache(item.link)
        val recovered = FavoriteFeedItemRecovery.buildFeedItem(item.link, snap, block) ?: return@withContext item
        item.copy(
            descriptionHtml = recovered.descriptionHtml?.takeIf { it.isNotBlank() },
            description = if (recovered.description.length > item.description.length) {
                recovered.description
            } else {
                item.description
            },
        )
    }

    private suspend fun fetchFeed(url: String, source: String, feedUrlForRss: String? = null): List<FeedItem> {
        return fetchFeedKotlin(url, source, feedUrlForRss)
    }

    /** 与首页资讯列表、[parsePubDateForLabel] 一致，避免 Unix 时间戳等格式在缓存排序中被当成 0。 */
    fun parsePubDate(s: String): Long = parsePubDateForLabel(s)

    suspend fun getCachedOnly(): List<FeedItem> = feedCache.getCachedItems()

    /** 资讯列表条目不带 RSS 正文 HTML（单独存放），要读正文处经这里按 link 取回；条目自带的用自己的。 */
    suspend fun descriptionHtmlOf(item: FeedItem): String? =
        FeedDescriptionHtmlPolicy.of(item) ?: feedCache.getDescriptionHtml(item.link)

    suspend fun withDescriptionHtml(item: FeedItem): FeedItem = withDescriptionHtml(listOf(item)).single()

    /** 批量补回（分批读库）；已带 HTML 的条目原样返回。 */
    suspend fun withDescriptionHtml(items: List<FeedItem>): List<FeedItem> {
        val html = feedCache.getDescriptionHtmlForLinks(items.filter { it.descriptionHtml == null }.map { it.link })
        return items.map { item -> html[item.link]?.takeIf { item.descriptionHtml == null }?.let { item.copy(descriptionHtml = it) } ?: item }
    }

    suspend fun getCachedItemByLink(link: String): FeedItem? {
        // exact match 优先（命中即返回，避免遍历）
        feedCache.getFeedItemForLink(link)?.let { return it }
        // 回退：规范化匹配，避免 inline link 与 FeedItem.link 形式差异
        // （www / 非 www、query / fragment、尾斜杠、域名大小写）导致 miss 跳浏览器
        val norm = normalizeArticleLinkForMatch(link)
        return feedCache.getCachedLinks().firstOrNull { normalizeArticleLinkForMatch(it) == norm }?.let { feedCache.getFeedItemForLink(it) }
    }

    /** 与 [getCachedOnly] 同源，随 DataStore 中 feed 缓存更新而发射。 */
    fun cachedItemsFlow(): Flow<List<FeedItem>> = feedCache.cachedItemsFlow()

    /** 指定日期（yyyy-MM-dd）的 Top-50 选材，供每日播客 / 简报共用。 */
    suspend fun getDailySourceItemsForDate(
        dateYyyyMmDd: String,
        triageSnapshot: InboxTriageHomeSnapshot? = null,
    ): List<FeedItem> {
        if (dateYyyyMmDd.isBlank()) return emptyList()
        val range = DailySourceItemSelector.resolveDailySourceDayMs(dateYyyyMmDd) ?: return emptyList()
        val (startMs, endMs) = range
        val dayItems = getCachedOnly().filter { parsePubDate(it.pubDate) in startMs..endMs }
        val favorites = favoritesDataStore.getFavoriteLinks()
        return DailySourceItemSelector.selectDailySourceItems(dayItems, favorites, triageSnapshot)
    }

    /** 近 7 天 Top-100 选材（与每日简报同源优先级），供 7 天档案 / 播客共用。 */
    suspend fun getWeeklySourceItems(
        triageSnapshot: InboxTriageHomeSnapshot? = null,
    ): List<FeedItem> {
        val cutoff = System.currentTimeMillis() - 7 * 24 * 60 * 60 * 1000L
        val weekItems = getCachedOnly().filter { parsePubDate(it.pubDate) >= cutoff }
        val favorites = favoritesDataStore.getFavoriteLinks()
        return DailySourceItemSelector.selectWeeklySourceItems(weekItems, favorites, triageSnapshot)
    }

    /** 从缓存中取指定日期（yyyy-MM-dd）当天的文章；与 [getDailySourceItemsForDate] 一致（默认无分流快照）。 */
    suspend fun getCachedItemsForDate(dateYyyyMmDd: String): List<FeedItem> =
        getDailySourceItemsForDate(dateYyyyMmDd, triageSnapshot = null)

    suspend fun getLastRefreshCompletedAt(): Long = feedCache.getLastRefreshCompletedAt()

    suspend fun setLastRefreshCompletedAt(epochMs: Long) {
        feedCache.setLastRefreshCompletedAt(epochMs)
    }

    suspend fun getPendingManualRefreshAfterCleanup(): Boolean =
        feedCache.getPendingManualRefreshAfterCleanup()

    suspend fun setPendingManualRefreshAfterCleanup(pending: Boolean) {
        feedCache.setPendingManualRefreshAfterCleanup(pending)
    }

    suspend fun saveItemsEmptyForCleanup() = withContext(Dispatchers.IO) {
        withFeedListMutation {
            feedCache.forceClearAllNewsItems()
        }
    }

    /** 将一批文章合并进缓存（同 link 覆盖，新 link 追加），用于配置导入的已收藏文章缓存。 */
    suspend fun mergeFeedItemsToCache(items: List<FeedItem>) = withContext(Dispatchers.IO) {
        val sanitized = items.filter { !NotInterestedFeedItemRecovery.isPlaceholderFeedItem(it) }
        if (sanitized.isEmpty()) return@withContext
        if (sanitized.size < items.size) {
            Log.w(
                TAG,
                "mergeFeedItemsToCache: dropped ${items.size - sanitized.size} NI stub items (not for main feed cache)",
            )
        }
        val favorites = favoritesDataStore.getFavoriteLinks()
        val retention = favorites + sanitized.map { it.link }.toSet()
        withFeedListMutation {
            val current = feedCache.getCachedItems()
            val byLink = current.associateBy { it.link }.toMutableMap()
            sanitized.forEach { byLink[it.link] = it }
            feedCache.saveItems(
                byLink.values.sortedByDescending { parsePubDate(it.pubDate) },
                retention,
            )
        }
    }

    /**
     * 主 feed 列表丢失时，从详情快照 / 正文块侧缓存重建缺失的收藏 [FeedItem] 并合并回列表。
     * @return 成功写回 feed 缓存的收藏条数
     */
    suspend fun recoverMissingFavoriteFeedItemsFromSideCaches(): Int = withContext(Dispatchers.IO) {
        val favoriteLinks = favoritesDataStore.getFavoriteLinks()
        if (favoriteLinks.isEmpty()) return@withContext 0
        val cachedLinks = feedCache.getCachedLinks().toSet()
        val missing = favoriteLinks - cachedLinks
        if (missing.isEmpty()) return@withContext 0
        val recovered = missing.mapNotNull { link ->
            val snap = articleDetailSnapshotRepository.read(link)
            val block = feedCache.getArticleBlockCache(link)
            FavoriteFeedItemRecovery.buildFeedItem(link, snap, block)
        }
        if (recovered.isEmpty()) {
            Log.w(TAG, "recoverMissingFavoriteFeedItemsFromSideCaches: ${missing.size} favorites missing, no side cache")
            return@withContext 0
        }
        Log.i(
            TAG,
            "recoverMissingFavoriteFeedItemsFromSideCaches: recovered ${recovered.size}/${missing.size} favorites",
        )
        mergeFeedItemsToCache(recovered)
        recovered.size
    }

    /**
     * 主 feed 列表因 retention 已 prune 时，从详情快照 / 正文块侧缓存重建 [FeedItem] 并合并回列表。
     * 供「不感兴趣」后台预向量化等场景回查旧文。
     */
    suspend fun recoverFeedItemsForLinks(links: Set<String>): List<FeedItem> = withContext(Dispatchers.IO) {
        recoverNotInterestedFeedItemsForPreVectorization(links, allowLinkOnlyFallback = false)
    }

    /**
     * 不感兴趣预向量化专用：feed 缓存 → 侧缓存 → NI 快照 →（可选）link-only 最小项。
     */
    suspend fun recoverNotInterestedFeedItemsForPreVectorization(
        links: Set<String>,
        allowLinkOnlyFallback: Boolean = true,
    ): List<FeedItem> = withContext(Dispatchers.IO) {
        if (links.isEmpty()) return@withContext emptyList()
        val snapshotStore = rt.notInterestedFeedItemSnapshotStore
        val snapshots = snapshotStore.getAll()
        val recovered = mutableListOf<FeedItem>()
        var fromSideCache = 0
        var fromSnapshot = 0
        var fromLinkOnly = 0
        for (link in links) {
            val item = getCachedItemByLink(link)
                ?: run {
                    val snap = articleDetailSnapshotRepository.read(link)
                    val block = feedCache.getArticleBlockCache(link)
                    FavoriteFeedItemRecovery.buildFeedItem(link, snap, block)?.also {
                        fromSideCache++
                        snapshotStore.save(link, it)
                    }
                }
                ?: snapshots[link]?.also { fromSnapshot++ }
                ?: if (allowLinkOnlyFallback) {
                    NotInterestedFeedItemRecovery.buildLinkOnlyFeedItem(link).also {
                        fromLinkOnly++
                        snapshotStore.save(link, it)
                    }
                } else {
                    null
                }
            if (item != null) recovered += item
        }
        if (recovered.isEmpty()) {
            Log.w(
                TAG,
                "recoverNotInterestedFeedItemsForPreVectorization: ${links.size} links unrecoverable " +
                    "sample=${links.take(2).joinToString { it.take(48) }}",
            )
            return@withContext emptyList()
        }
        Log.i(
            TAG,
            "recoverNotInterestedFeedItemsForPreVectorization: recovered=${recovered.size}/${links.size} " +
                "sideCache=$fromSideCache snapshot=$fromSnapshot linkOnly=$fromLinkOnly",
        )
        val forMainFeed = recovered.filter { !NotInterestedFeedItemRecovery.isPlaceholderFeedItem(it) }
        if (forMainFeed.isNotEmpty()) {
            mergeFeedItemsToCache(forMainFeed)
        }
        recovered
    }

    /** 启动时对已标记链接补齐 NI 快照（feed / 侧缓存 → 持久化；仍缺则 link-only）。 */
    suspend fun backfillNotInterestedFeedItemSnapshots(links: Set<String>): Int = withContext(Dispatchers.IO) {
        if (links.isEmpty()) return@withContext 0
        val existing = rt.notInterestedFeedItemSnapshotStore.getAll()
        val need = links.filter { it !in existing.keys }.toSet()
        if (need.isEmpty()) return@withContext 0
        val recovered = recoverNotInterestedFeedItemsForPreVectorization(need, allowLinkOnlyFallback = true)
        recovered.size
    }

    suspend fun getCachedSummary(): SummaryCache? = feedCache.getSummaryCache()

    suspend fun saveSummaryCache(cache: SummaryCache) {
        feedCache.saveSummaryCache(cache)
    }

    suspend fun getWeeklySummaryCache(): SummaryCache? = feedCache.getWeeklySummaryCache()

    suspend fun saveWeeklySummaryCache(cache: SummaryCache) {
        feedCache.saveWeeklySummaryCache(cache)
    }

    suspend fun getFavoriteSummaryCache(): SummaryCache? = feedCache.getFavoriteSummaryCache()

    suspend fun saveFavoriteSummaryCache(cache: SummaryCache) {
        feedCache.saveFavoriteSummaryCache(cache)
    }

    suspend fun searchCached(keyword: String): List<FeedItem> {
        val k = keyword.trim()
        if (k.isBlank()) return emptyList()
        val items = feedCache.getCachedItems()
        val translationMap = getTranslationMap()
        return searchInItems(items, k, translationMap.takeIf { it.isNotEmpty() })
    }

    private val keywordSearchIndex = FeedKeywordSearchIndex(loadSearchText = feedCache::getSearchTextForLinks)

    /** 同步取归一化文字（[getNormalizedText]）之前，把列表条目存下的正文搜索文字先读进来。 */
    suspend fun warmKeywordSearchText(items: List<FeedItem>) = keywordSearchIndex.warm(items)
    fun getNormalizedText(item: FeedItem): String = keywordSearchIndex.getNormalizedText(item)
    fun getNormalizedTextWithTranslation(item: FeedItem, translationCache: Map<String, TranslationCacheEntry>?): String =
        keywordSearchIndex.getNormalizedTextWithTranslation(item, translationCache)
    fun clearNormalizedTextCache() = keywordSearchIndex.clearNormalizedTextCache()
    fun clearTranslatedNormalizedTextCache() = keywordSearchIndex.clearTranslatedNormalizedTextCache()
    fun invalidateTranslatedNormalizedTextCacheForLink(link: String) =
        keywordSearchIndex.invalidateTranslatedNormalizedTextCacheForLink(link)

    /** 在给定列表中按关键词搜索（与 searchCached 同一套匹配规则）；searchCached 为空时用首页内存列表回退，保证所见即所搜。 */
    suspend fun searchInItems(items: List<FeedItem>, keyword: String, translationCache: Map<String, TranslationCacheEntry>? = null): List<FeedItem> =
        keywordSearchIndex.searchInItems(items, keyword, translationCache)

    suspend fun getArticleBlockCache(link: String): com.xmankevin.lightspot.data.prefs.ArticleBlockCacheEntry? {
        val entry = feedCache.getArticleBlockCache(link) ?: return null
        if (entry.blockJson.isBlank()) return entry
        val raw = ArticleBlockJson.fromJsonWithoutUpgrade(entry.blockJson)
        val sidecar = feedCache.svgMarkupSidecarStore()
        val upgrade = ArticleBlockCacheUpgrade.upgradeBlocks(raw) { block ->
            ArticleBlockSidecarPersistence.resolveSvgMarkup(block, sidecar)
        }
        if (!upgrade.changed) return entry
        val upgraded = entry.copy(blockJson = ArticleBlockJson.toJson(upgrade.blocks))
        scheduleDebouncedBlockCacheWrite(link, upgraded)
        return upgraded
    }

    private fun scheduleDebouncedBlockCacheWrite(
        link: String,
        entry: com.xmankevin.lightspot.data.prefs.ArticleBlockCacheEntry,
    ) {
        val mutex = blockCacheUpgradeMutex.getOrPut(link) { Mutex() }
        blockCacheUpgradeScope.launch {
            mutex.withLock {
                saveArticleBlockCache(link, entry)
            }
        }
    }

    fun feedDisplayCopySidecarStore() = feedCache.feedDisplayCopySidecarStore()

    fun svgMarkupSidecarStore() = feedCache.svgMarkupSidecarStore()

    fun articleMediaSidecarStore() = feedCache.articleMediaSidecarStore()

    fun peekArticleMediaSidecarEntry(link: String, imageUrl: String) =
        feedCache.articleMediaSidecarStore().get(link, imageUrl)

    fun svgRasterCache() = feedCache.svgRasterCache()

    suspend fun getArticleVideoCoverCache(link: String): com.xmankevin.lightspot.data.prefs.ArticleVideoCoverCacheEntry? =
        feedCache.getArticleVideoCoverCache(link)

    suspend fun getVideoCoverUrlForBlock(link: String, blockKey: String): String? =
        feedCache.getArticleVideoCoverCache(link)
            ?.covers
            ?.firstOrNull { it.blockKey == blockKey }
            ?.coverUrl

    suspend fun saveArticleVideoCoverCache(
        link: String,
        entry: com.xmankevin.lightspot.data.prefs.ArticleVideoCoverCacheEntry,
    ) = feedCache.saveArticleVideoCoverCache(link, entry)

    suspend fun deleteArticleVideoCoverCache(link: String) = feedCache.deleteArticleVideoCoverCache(link)

    suspend fun upsertArticleVideoCoverItem(
        link: String,
        item: com.xmankevin.lightspot.data.prefs.VideoCoverCachedItem,
    ) = feedCache.upsertArticleVideoCoverItem(link, item)

    suspend fun saveArticleBlockCache(link: String, entry: com.xmankevin.lightspot.data.prefs.ArticleBlockCacheEntry) {
        feedCache.saveArticleBlockCache(link, entry)
        articleDetailSnapshotRepository.scheduleRebuild(link)
    }

    suspend fun getArticleDisplayCopySidecarEntry(link: String): com.xmankevin.lightspot.data.article.ArticleDisplayCopySidecarStore.StoredEntry? =
        feedCache.getArticleDisplayCopySidecarEntry(link)

    suspend fun peekArticleDisplayCopySidecarEntry(link: String): com.xmankevin.lightspot.data.article.ArticleDisplayCopySidecarStore.StoredEntry? =
        feedCache.peekArticleDisplayCopySidecarEntry(link)

    suspend fun saveArticleDisplayCopyBlockJson(
        link: String,
        blockJson: String,
        rawBlocksFingerprint: String,
    ) {
        feedCache.saveArticleDisplayCopyBlockJson(link, blockJson, rawBlocksFingerprint)
    }

    suspend fun saveArticleTranslatedDisplayCopy(
        link: String,
        translatedBlockJson: String,
        rawTranslatedBodyFingerprint: String,
    ) {
        feedCache.saveArticleTranslatedDisplayCopy(link, translatedBlockJson, rawTranslatedBodyFingerprint)
    }

    suspend fun getArticleBlockCacheMap() = feedCache.getArticleBlockCacheMap()

    suspend fun getTranslationCache(link: String): TranslationCacheEntry? = feedCache.getTranslationCache(link)

    /** 全部翻译缓存，供后台预向量化增强、搜索全文匹配等「真需全量」场景批量使用（B1 issue-1 选项 A 全量路径）。 */
    suspend fun getTranslationMap(): Map<String, TranslationCacheEntry> = feedCache.getArticleTranslationsMap()

    /** 热路径只读指定 link 的译文（列表水合等），避免遍历全量分片（B1 issue-1 选项 A 热路径）。 */
    suspend fun getTranslationsForLinks(links: Collection<String>): Map<String, TranslationCacheEntry> =
        feedCache.getArticleTranslationsForLinks(links)

    suspend fun saveTranslationCache(
        link: String,
        translatedTitle: String,
        translatedBody: String,
        generatedAt: Long,
        partialSuccess: Boolean = false,
        sourceFingerprint: String? = null,
        isHtml: Boolean = false,
        joinWith: String? = null,
        sourceUnits: List<String>? = null,
        destUnits: List<String>? = null,
        glossary: List<com.xmankevin.lightspot.data.llm.translate.TranslationGlossaryTerm>? = null,
    ) {
        feedCache.saveTranslationCache(
            link,
            translatedTitle,
            translatedBody,
            generatedAt,
            partialSuccess = partialSuccess,
            sourceFingerprint = sourceFingerprint,
            isHtml = isHtml,
            joinWith = joinWith,
            sourceUnits = sourceUnits,
            destUnits = destUnits,
            glossary = glossary,
        )
        articleDetailSnapshotRepository.scheduleRebuild(link)
    }

    /**
     * 删除单篇译文分片，并去掉该篇详情快照里的派生译文。
     */
    suspend fun deleteTranslationCache(link: String) {
        if (link.isBlank()) return
        feedCache.deleteTranslationCache(link)
        invalidateTranslatedNormalizedTextCacheForLink(link)
        runCatching { articleDetailSnapshotRepository.clearTranslationFieldsForLink(link) }
            .onFailure { Log.w(TAG, "deleteTranslationCache: strip snapshot translation failed link=$link", it) }
    }

    /**
     * 全量替换译文缓存（与 Preferences 整包写入语义一致）；配置导入等场景使用。
     */
    suspend fun replaceTranslationCache(map: Map<String, TranslationCacheEntry>) {
        feedCache.replaceArticleTranslationsMap(map)
    }

    data class TranslationCacheClearStats(
        val translationShardsRemoved: Int,
        val snapshotsStripped: Int,
        val pdfEditionsRemoved: Int = 0,
    )

    /** 清除全部文章译文本地缓存（设置页「清理数据」），含 PDF 译本；PDF 原件保留。 */
    suspend fun clearAllTranslationCache(): TranslationCacheClearStats {
        val shardsRemoved = feedCache.replaceArticleTranslationsMap(emptyMap())
        clearTranslatedNormalizedTextCache()
        val snapshotsStripped = runCatching {
            articleDetailSnapshotRepository.clearTranslationFieldsInAllSnapshots()
        }.onFailure { Log.w(TAG, "clearAllTranslationCache: strip snapshot translation failed", it) }
            .getOrDefault(0)
        val pdfEditionsRemoved = runCatching { ArticlePdfDocumentStore.deleteAllEditions(rt.appContext) }
            .onFailure { Log.w(TAG, "clearAllTranslationCache: delete pdf editions failed", it) }
            .getOrDefault(0)
        Log.i(
            "LightSpot/Translate",
            "clearAllTranslationCache: shardsRemoved=$shardsRemoved snapshotsStripped=$snapshotsStripped pdfEditionsRemoved=$pdfEditionsRemoved",
        )
        return TranslationCacheClearStats(
            translationShardsRemoved = shardsRemoved,
            snapshotsStripped = snapshotsStripped,
            pdfEditionsRemoved = pdfEditionsRemoved,
        )
    }

    /** B2：旧整包译文大键是否仍存在（迁移幂等判据）。 */
    suspend fun hasLegacyIntegralSideCaches(): Boolean = feedCache.hasLegacyIntegralSideCaches()

    /**
     * B2：将旧整包译文迁移到分片。顺序：先 Room→分片（issue-2），再整包键→分片（仅保留 referencedLinks）。
     * @return 迁移写入的译文条数。
     */
    suspend fun migrateSideCachesToShards(referencedLinks: Set<String>): Int {
        feedCache.importRoomTranslationsKeepingSource()
        return feedCache.importLegacyIntegralTranslationsKeepingKeys(referencedLinks)
    }

    /** 译文侧缓存裁剪：非收藏保留天数取 [maxAgeDays] 与 5 天的较小值。 */
    suspend fun pruneDatastoreArticleSideCaches(favoriteLinks: Set<String>, maxAgeDays: Int = 7) {
        val translationDays = maxAgeDays.coerceAtMost(5)
        feedCache.pruneOldArticleTranslations(favoriteLinks, translationDays)
    }

    /**
     * 当前 feed 内有 block 缓存但无 snapshot 的 link（限量，供 snapshot 回填）。
     */
    suspend fun findFeedLinksNeedingSnapshotBackfill(
        feedLinks: List<String>,
        maxCount: Int = com.xmankevin.lightspot.data.article.ArticleSnapshotBackfill.DEFAULT_MAX_LINKS,
    ): List<String> = withContext(Dispatchers.IO) {
        if (feedLinks.isEmpty() || maxCount <= 0) return@withContext emptyList()
        val result = ArrayList<String>(maxCount.coerceAtMost(feedLinks.size))
        for (link in feedLinks) {
            if (result.size >= maxCount) break
            if (getArticleBlockCache(link) == null) continue
            if (articleDetailSnapshotRepository.read(link) != null) continue
            result.add(link)
        }
        result
    }
}
