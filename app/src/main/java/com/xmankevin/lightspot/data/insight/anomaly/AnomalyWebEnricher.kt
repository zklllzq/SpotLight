package com.xmankevin.lightspot.data.insight.anomaly
import android.util.Log
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.DeepSeekDataStore
import com.xmankevin.lightspot.data.prefs.OnDeviceLlmDataStore
import com.xmankevin.lightspot.data.remote.websearch.WebSearchProviderFactory
import com.xmankevin.lightspot.data.remote.websearch.WebSearchResult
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
            async(Dispatchers.IO) {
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
                withContext(Dispatchers.IO) {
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
        val related = result.filter { AnomalyEvidenceTextPolicy.matches(query, it) }
        if (related.isEmpty()) {
            Log.w(TAG, "enrich_no_hit query=${query.take(40)} raw=${result.size}")
            return keepPriorOrFail(alert)
        }
        val freshSources = pickEvidenceSources(related, max = EvidenceSourceCap)
        val freshTimeline = extractTimeline(related, max = EvidenceTimelineCap)
        val local = localEvidenceSources(alert, localItems)
        val merged = mergeAnomalyWebEvidence(
            previousSources = alert.evidenceSources.orEmpty(),
            previousTimeline = alert.timeline.orEmpty(),
            freshSources = freshSources,
            freshTimeline = freshTimeline,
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

    private fun pickEvidenceSources(
        raw: List<WebSearchResult>,
        max: Int,
    ): List<AnomalyAlert.EvidenceSource> {
        val seen = LinkedHashMap<String, AnomalyAlert.EvidenceSource>()
        raw.forEach { r ->
            val host = extractHost(r.url) ?: return@forEach
            if (host in seen) return@forEach
            val trust = AnomalyAuthoritativeHosts.resolveTrustScore(host)
            val title = AnomalyEvidenceTextPolicy.displayTitle(r.title) ?: return@forEach
            seen[host] = AnomalyAlert.EvidenceSource(
                host = host,
                title = title,
                url = r.url,
                trustScore = trust,
            )
        }
        return seen.values
            .sortedWith(compareByDescending<AnomalyAlert.EvidenceSource> { it.trustScore })
            .take(max)
    }

    private fun extractTimeline(
        raw: List<WebSearchResult>,
        max: Int,
    ): List<AnomalyAlert.TimelinePoint> {
        val out = ArrayList<AnomalyAlert.TimelinePoint>()
        val seenKeys = HashSet<String>()
        for (r in raw) {
            if (out.size >= max) break
            val host = extractHost(r.url) ?: continue
            val hit = extractEvidenceTimelineDate(r.snippet, r.url) ?: continue
            val key = "$host|$hit"
            if (!seenKeys.add(key)) continue
            val summary = AnomalyEvidenceTextPolicy.displaySummary(r.snippet, r.title) ?: continue
            out += AnomalyAlert.TimelinePoint(
                dateOrRelTime = hit,
                summary = summary,
                sourceHost = host,
                url = r.url.trim(),
            )
        }
        return out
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

    private fun extractHost(url: String): String? = runCatching {
        URI(url.trim()).host?.removePrefix("www.")?.lowercase()?.takeIf { it.isNotEmpty() }
    }.getOrNull()

    companion object {
        private const val TAG = "AnomalyEnricher"
        private const val MAX_PARALLEL = 2
        private const val CACHE_SIZE = 64
        private const val QUERY_TIMEOUT_MS = 10_000L
        private const val EvidenceSearchCount = 20
        private const val EvidenceSourceCap = 10
        private const val EvidenceTimelineCap = 20
    }
}
