package com.xmankevin.lightspot.data.source

import android.util.Log
import com.xmankevin.lightspot.util.coroutines.runCatchingCancellable
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 一轮 RSS 刷新：各源并行拉取，[roundTimeoutMs] 到点后合并已完成的源。
 * 未完成的源记失败；已拿到内容的源照常写入缓存。
 * 网络拉取在锁外；提交时对最新磁盘缓存合并后写盘。
 * 并发调用加入同一轮，禁止用开拉前的旧快照盖新列表。
 */
suspend fun FeedRepository.fetchAndMergeFeedRound(
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    roundTimeoutMs: Long = FEED_REFRESH_ROUND_TIMEOUT_MS,
): FeedFetchRoundResult = withContext(ioDispatcher) {
    fetchAndMergeSingleFlight.joinOrRun(
        onJoin = { Log.i(FeedRepository.TAG, "fetchAndMergeFeeds: join in-flight") },
    ) {
        recoverMissingFavoriteFeedItemsFromSideCaches()
        reconcileUnsubscribedFeedCache()
        val fromDataStore = rssSourceDataStore.getSources()
        val sources = fromDataStore.ifEmpty { FeedSources.FIXED_SOURCES }
        val outcomes = arrayOfNulls<FeedSourceFetchOutcome>(sources.size)
        supervisorScope {
            val jobs = sources.mapIndexed { index, src ->
                launch {
                    outcomes[index] = fetchSemaphore.withPermit {
                        fetchOneSource(src, fromDataStore.isNotEmpty())
                    }
                }
            }
            val finished = withTimeoutOrNull(roundTimeoutMs) {
                jobs.joinAll()
                true
            }
            if (finished == null) {
                Log.w(FeedRepository.TAG, "fetchAndMergeFeeds: round timeout ${roundTimeoutMs}ms")
                jobs.forEach { it.cancel() }
            }
        }
        coroutineContext.ensureActive()
        var succeeded = 0
        var failed = 0
        val results = outcomes.map { outcome ->
            when (outcome) {
                is FeedSourceFetchOutcome.Ok -> {
                    succeeded += 1
                    outcome.items
                }
                else -> {
                    failed += 1
                    emptyList()
                }
            }
        }
        val favorites = favoritesDataStore.getFavoriteLinks()
        val mergedItems = withFeedListMutation {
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
                FeedRepository.TAG,
                "fetchAndMergeFeeds: commit latest=${latest.size} merged=${merged.items.size} " +
                    "updatedSources=${merged.updatedSourceNames.size} " +
                    "ok=$succeeded fail=$failed",
            )
            feedCache.saveItems(
                merged.items,
                sidecarPersistLinks = sidecarPersistItems.map { it.link }.toSet(),
            )
            merged.items
        }
        FeedFetchRoundResult(
            items = mergedItems,
            succeededSourceCount = succeeded,
            failedSourceCount = failed,
        )
    }
}

private suspend fun FeedRepository.fetchOneSource(
    src: FeedSource,
    useStoredUrl: Boolean,
): FeedSourceFetchOutcome = runCatchingCancellable {
    val testFetcher = FeedRepository.rssFeedFetcherForTest
    if (testFetcher != null) {
        FeedSourceFetchOutcome.Ok(testFetcher(src))
    } else {
        fetchFeedKotlin(src.url, src.name, if (useStoredUrl) src.url else null)
    }
}.getOrElse { e ->
    Log.w(
        FeedRepository.TAG,
        "fetchFeed failed: source=${src.name}, url=${src.url}, " +
            "type=${e.javaClass.simpleName}, message=${e.message}",
        e,
    )
    FeedSourceFetchOutcome.Failed
}
