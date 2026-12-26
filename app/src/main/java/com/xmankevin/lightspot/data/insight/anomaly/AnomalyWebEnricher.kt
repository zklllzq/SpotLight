package com.xmankevin.lightspot.data.insight.anomaly
import android.util.Log
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.DeepSeekDataStore
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import com.xmankevin.lightspot.data.remote.websearch.DeepSeekWebSearchEngine
import com.xmankevin.lightspot.data.remote.websearch.WebSearchProviderFactory
import com.xmankevin.lightspot.data.remote.websearch.WebSearchResult
import com.xmankevin.lightspot.util.coroutines.runCatchingCancellable
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.URI
import java.util.Collections
import java.util.LinkedHashMap

/**
 * 异步为 [AnomalyAlert] 增强权威证据与时间线。主路径不等待此过程，完成后由 [HomeViewModel]
 * merge 回 [InboxTriageUiState.anomalyAlerts]。
 *
 * 约束（按 plan_c4293111 的 P2.5）：
 * - 并发 ≤ [MAX_PARALLEL]（默认 2）；
 * - 单条超时 [QUERY_TIMEOUT_MS]（10s），超时/异常 → [AnomalyAlert.EnrichState.FAILED]；
 * - 联网开关关或 query 为空 → [AnomalyAlert.EnrichState.DISABLED]；
 * - 来源最多 10 条，带时间的网页最多 20 条；已有时间点不改写，超出 20 条删最旧的。
 * - LRU 内存缓存 [CACHE_SIZE]，key=signature，避免同一 signature 短时间内重复查询。
 */
class AnomalyWebEnricher(
    private val dataStore: OnDeviceLlmDataStore,
    private val deepSeekDataStore: DeepSeekDataStore,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val lru: MutableMap<String, AnomalyAlert> = Collections.synchronizedMap(
        object : LinkedHashMap<String, AnomalyAlert>(CACHE_SIZE, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, AnomalyAlert>?): Boolean {
                return size > CACHE_SIZE
            }
        }
    )

    private val semaphore = Semaphore(MAX_PARALLEL)
    private var seenLruEpoch: Int = evidenceTimeParseLruEpoch

    /** 升级刷新证据时间后丢掉旧 ENRICHED 快照，避免挡住新抽日期。 */
    private fun dropLruIfParseRevBumped() {
        val epoch = evidenceTimeParseLruEpoch
        if (epoch != seenLruEpoch) {
            lru.clear()
            seenLruEpoch = epoch
        }
    }

    /**
     * 并发增强一批 [alerts]。返回**新对象列表**（同一下标一一对应），调用方在主线程以
     * `signature` 为 key 与当前 UI 快照 merge（只覆盖 PENDING，避免踩已 dismiss / 已回填的项）。
     */
    suspend fun enrich(
        alerts: List<AnomalyAlert>,
        localItems: List<FeedItem> = emptyList(),
    ): List<AnomalyAlert> = coroutineScope {
        if (alerts.isEmpty()) return@coroutineScope emptyList()
        dropLruIfParseRevBumped()
        val webEnabled = runCatching { dataStore.webSearchEnabled.first() }.getOrDefault(false)
        if (!webEnabled) {
            return@coroutineScope alerts.map { it.copy(enrichState = AnomalyAlert.EnrichState.DISABLED) }
        }
        alerts.map { alert ->
            async(io) {
                enrichOne(alert, localItems)
            }
        }.awaitAll()
    }

    private suspend fun enrichOne(
        alert: AnomalyAlert,
        localItems: List<FeedItem>,
    ): AnomalyAlert {
        val hasPrior = !alert.timeline.isNullOrEmpty() || !alert.evidenceSources.isNullOrEmpty()
        val query = alert.searchQuery.trim()
        if (!hasPrior) {
            val cached = lru[alert.signature]
            if (
                cached != null &&
                cached.enrichState == AnomalyAlert.EnrichState.ENRICHED &&
                cached.searchQuery == query &&
                query.isNotEmpty()
            ) {
                return cached
            }
        }
        if (query.isBlank()) {
            return keepPriorOrFail(alert)
        }
        val result = withTimeoutOrNull(QUERY_TIMEOUT_MS) {
            semaphore.withPermit {
                withContext(io) {
                    runCatching {
                        val provider = WebSearchProviderFactory.getProvider(deepSeekDataStore)
                        provider.search(query, count = EvidenceSearchCount).getOrNull()
                    }.onFailure { Log.w(TAG, "enrich_search_fail:${it.message}") }
                        .getOrNull()
                }
            }
        }
        if (result.isNullOrEmpty()) {
            Log.w(TAG, "enrich_empty query=${query.take(40)}")
            return keepPriorOrFail(alert)
        }
        val related = result.filter { hit ->
            if (alert.kind == AnomalyAlert.Kind.DEBUNK) {
                AnomalyEvidenceTextPolicy.matchesDebunkClaim(query, hit)
            } else {
                AnomalyEvidenceTextPolicy.matches(query, hit)
            }
        }
        if (related.isEmpty()) {
            Log.w(TAG, "enrich_no_hit query=${query.take(40)} raw=${result.size}")
            return keepPriorOrFail(alert)
        }
        val timed = upgradeEvidenceHitTimes(related)
        val fresh = collectAnomalyWebEvidence(timed)
        val local = localEvidenceSources(alert, localItems)
        val merged = mergeAnomalyWebEvidence(
            previousSources = alert.evidenceSources.orEmpty(),
            previousTimeline = alert.timeline.orEmpty(),
            freshSources = fresh.sources,
            freshTimeline = fresh.timeline,
            localSources = local,
            nowMillis = System.currentTimeMillis(),
        )
        val (sources, timeline) = attachCachedFeedArticles(merged.sources, merged.timeline, localItems)
        val enriched = refreshAnomalyEvidenceTimes(
            alert.copy(
                evidenceSources = sources.takeIf { it.isNotEmpty() },
                timeline = timeline.takeIf { it.isNotEmpty() },
                enrichState = AnomalyAlert.EnrichState.ENRICHED,
            ),
        )
        if (!hasPrior) lru[alert.signature] = enriched
        return enriched
    }

    private fun keepPriorOrFail(alert: AnomalyAlert): AnomalyAlert {
        val hasPrior = !alert.timeline.isNullOrEmpty() || !alert.evidenceSources.isNullOrEmpty()
        return if (hasPrior) {
            alert.copy(enrichState = AnomalyAlert.EnrichState.ENRICHED)
        } else {
            alert.copy(enrichState = AnomalyAlert.EnrichState.FAILED)
        }
    }

    private fun localEvidenceSources(
        alert: AnomalyAlert,
        items: List<FeedItem>,
    ): List<AnomalyAlert.EvidenceSource> {
        if (items.isEmpty() || alert.evidenceLinks.isEmpty()) return emptyList()
        val wanted = alert.evidenceLinks.map { evidenceLinkKey(it) }.filter { it.isNotEmpty() }.toSet()
        if (wanted.isEmpty()) return emptyList()
        val out = ArrayList<AnomalyAlert.EvidenceSource>()
        val seen = HashSet<String>()
        for (item in items) {
            val key = evidenceLinkKey(item.link)
            if (key.isEmpty() || key !in wanted || !seen.add(key)) continue
            val host = extractHost(item.link) ?: continue
            val title = item.title.trim()
            if (title.isEmpty()) continue
            out += AnomalyAlert.EvidenceSource(
                host = host,
                title = title,
                url = item.link,
                trustScore = AnomalyAuthoritativeHosts.resolveTrustScore(host),
                cachedArticleLink = item.link,
                cachedArticleSource = item.source,
                cachedArticlePubDate = item.pubDate,
            )
        }
        return out
    }

    companion object {
        private const val TAG = "AnomalyEnricher"
        private const val MAX_PARALLEL = 2
        private const val CACHE_SIZE = 64
        private const val QUERY_TIMEOUT_MS = 10_000L
        private const val PAGE_TIME_TIMEOUT_MS = 8_000L
        private const val EvidenceSearchCount = 20
        private const val PAGE_TIME_FETCH_CAP = 10
    }

    /** 搜索只给到日期或零点时，再打开原网页取带时分的发布时间。 */
    private suspend fun upgradeEvidenceHitTimes(hits: List<WebSearchResult>): List<WebSearchResult> {
        val targets = hits.filter { hit ->
            val date = hit.evidenceDate()
            date == null || !evidenceHasClock(date)
        }.take(PAGE_TIME_FETCH_CAP)
        if (targets.isEmpty()) return hits
        val upgraded = coroutineScope {
            targets.map { hit ->
                async(io) {
                    val pageTime = withTimeoutOrNull(PAGE_TIME_TIMEOUT_MS) {
                        semaphore.withPermit {
                            runCatchingCancellable {
                                DeepSeekWebSearchEngine.fetch(hit.url, deepSeekDataStore).getOrNull()
                            }.getOrNull()?.let { page ->
                                extractEvidencePageDateTime("${page.title}\n${page.content}")
                            }
                        }
                    }
                    hit.url to pageTime
                }
            }.awaitAll().toMap()
        }
        return hits.map { hit ->
            val pageTime = upgraded[hit.url]
            if (pageTime.isNullOrBlank()) hit else hit.copy(publishedAt = pageTime)
        }
    }
}

private fun extractHost(url: String): String? = runCatching {
    URI(url.trim()).host?.removePrefix("www.")?.lowercase()?.takeIf { it.isNotEmpty() }
}.getOrNull()

/** 每条结果解析一次时间；来源按站点选，时间点按文章选，两者不以对方入选为前提。 */
internal fun collectAnomalyWebEvidence(raw: List<WebSearchResult>): AnomalyWebEvidenceMerge {
    val sources = LinkedHashMap<String, AnomalyAlert.EvidenceSource>()
    val timeline = ArrayList<AnomalyAlert.TimelinePoint>()
    val seen = HashSet<String>()
    for (result in raw) {
        val url = result.url.trim()
        val host = extractHost(url) ?: continue
        val date = result.evidenceDate()
        if (host !in sources) {
            AnomalyEvidenceTextPolicy.displayTitle(result.title)?.let { title ->
                sources[host] = AnomalyAlert.EvidenceSource(
                    host = host,
                    title = title,
                    url = url,
                    trustScore = AnomalyAuthoritativeHosts.resolveTrustScore(host),
                    dateOrRelTime = date.orEmpty(),
                )
            }
        }
        if (date == null || timeline.size >= AnomalyEvidenceTimelineCap) continue
        val summary = AnomalyEvidenceTextPolicy.displaySummary(result.snippet, result.title) ?: continue
        if (!seen.add(evidenceLinkKey(url))) continue
        timeline += AnomalyAlert.TimelinePoint(date, summary, host, url)
    }
    return AnomalyWebEvidenceMerge(
        sources.values.sortedByDescending { it.trustScore }.take(AnomalyEvidenceSourceCap),
        timeline,
    )
}
