package com.xmankevin.lightspot.data.insight.article
import android.util.Log
import com.xmankevin.lightspot.data.prefs.AiCapability
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.ArticleInsightDataStore
import com.xmankevin.lightspot.data.prefs.ReadLinksDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import com.xmankevin.lightspot.data.insight.store.ArticleInsight
import com.xmankevin.lightspot.data.insight.store.ArticleInsightLlmPolicy
import com.xmankevin.lightspot.data.insight.store.InsightInputKind
import com.xmankevin.lightspot.data.insight.store.InsightStatusMeta
class ArticleInsightRepository(
    private val store: ArticleInsightDataStore,
    private val readLinksStore: ReadLinksDataStore,
    private val runtime: ArticleInsightRepositoryRuntime,
) {
    private val tag = "ArticleInsightRepository"
    private val insightWindow24hMs = 24L * 60L * 60L * 1000L
    private val ensure = ArticleInsightEnsure(store, readLinksStore, runtime, tag)

    /**
     * 「待全文回填后重判」轻量标记：[listPendingInsightGenerationItems] 因 belowThreshold（正文未缓存/不足阈值）
     * 静默跳过的 link 集合。供 [AiInsightScheduleTrigger.ArticleBodyCached] 命中时只重判这部分，避免对全量 feed 重扫。
     * 仅进程内存，不持久化（冷启动后由常规 FeedUpdate 重新评估）。
     */
    private val linksAwaitingBodyBackfill: MutableSet<String> =
        java.util.Collections.synchronizedSet(mutableSetOf())

    /** 取出与 [links] 相交的待回填标记并从集合移除（已被 ArticleBodyCached 触发重判）。 */
    fun consumeAwaitingBodyBackfill(links: Collection<String>): Set<String> = synchronized(linksAwaitingBodyBackfill) {
        val hit = links.filterTo(mutableSetOf()) { it in linksAwaitingBodyBackfill }
        if (hit.isNotEmpty()) linksAwaitingBodyBackfill.removeAll(hit)
        hit
    }

    /** 测试/观测快照。 */
    fun linksAwaitingBodyBackfillSnapshot(): Set<String> =
        synchronized(linksAwaitingBodyBackfill) { linksAwaitingBodyBackfill.toSet() }

    internal fun isWithin24HoursForInsight(item: FeedItem, nowMs: Long): Boolean {
        val t = effectiveTimeMs(item)
        if (t <= 0L) return false
        return nowMs - t in 0..insightWindow24hMs
    }

    suspend fun get(link: String): ArticleInsight? = store.get(link)

    /**
     * 首页批量 AI 速览候选：近 24h、正文超过字数门槛、且 [ensureFromFeedItem] 仍会执行模型或升级全文的条目。
     * 候选不再被分流 skip 桶过滤（mem-020：skip 仅在 merge prune existingPending）。
     * [triageSkipLinksOverride] 保留兼容调用方，但不再用于候选过滤。
     */
    suspend fun listPendingInsightGenerationItems(
        items: List<FeedItem>,
        triageSkipLinksOverride: Set<String>? = null,
    ): List<FeedItem> = withContext(Dispatchers.IO) {
        if (runtime.llmTaskRouter.isCapabilityDisabled(AiCapability.ARTICLE_QUICK_READ)) {
            return@withContext emptyList()
        }
        val now = System.currentTimeMillis()
        val readLinks = readLinksStore.getReadLinks()
        val out = ArrayList<FeedItem>()
        var oldOrInvalidDate = 0
        var belowThreshold = 0
        var reusableExisting = 0
        var alreadyRead = 0
        var fusedSkip = 0
        var noFirstSeenAt = 0
        for (item in items) {
            if (item.firstSeenAt == 0L) noFirstSeenAt++
            if (item.link in readLinks) {
                alreadyRead++
                continue
            }
            if (!isWithin24HoursForInsight(item, now)) {
                oldOrInvalidDate++
                continue
            }
            val existing = store.get(item.link)
            if (existing != null) {
                if (isFailureFused(existing.meta, now)) {
                    linksAwaitingBodyBackfill.remove(item.link)
                    fusedSkip++
                    continue
                }
                if (shouldReuseExistingInsightForAnyInput(existing)) {
                    linksAwaitingBodyBackfill.remove(item.link)
                    reusableExisting++
                    continue
                }
            }
            val articlePagePlain = resolveArticlePagePlainBodyForInsightThreshold(
                item,
                runtime.feedRepository,
            )
            if (!shouldRunInsightLlmForArticlePagePlainBody(articlePagePlain)) {
                belowThreshold++
                linksAwaitingBodyBackfill.add(item.link)
                continue
            }
            linksAwaitingBodyBackfill.remove(item.link)
            if (existing != null) {
                val (_, inputKind) = ensure.resolveLlmContent(item)
                if (shouldReuseExistingInsight(existing, inputKind)) {
                    reusableExisting++
                    continue
                }
            }
            out.add(item)
        }
        if (out.isEmpty()) {
            Log.i(
                tag,
                "listPendingInsightGenerationItems: input=${items.size}, pending=0, " +
                    "alreadyRead=$alreadyRead, oldOrInvalidDate=$oldOrInvalidDate, " +
                    "belowThreshold=$belowThreshold, reusableExisting=$reusableExisting, " +
                    "fusedSkip=$fusedSkip, noFirstSeenAt=$noFirstSeenAt",
            )
        } else {
            Log.i(
                tag,
                "listPendingInsightGenerationItems: input=${items.size}, pending=${out.size}, " +
                    "alreadyRead=$alreadyRead, oldOrInvalidDate=$oldOrInvalidDate, " +
                    "belowThreshold=$belowThreshold, reusableExisting=$reusableExisting, " +
                    "fusedSkip=$fusedSkip, noFirstSeenAt=$noFirstSeenAt",
            )
        }
        sortFeedItemsByNewestFirst(out)
    }

    suspend fun ensureFromFeedItem(
        item: FeedItem,
        suppressInferenceTaskList: Boolean = false,
        pruneExpiredReadLinks: Boolean = true,
    ): ArticleInsight = ensure.ensureFromFeedItem(item, suppressInferenceTaskList, pruneExpiredReadLinks)

    suspend fun upsert(entry: ArticleInsight) = store.upsert(entry)

    suspend fun pruneOldEntries(favoriteLinks: Set<String>, maxAgeDays: Int = 7) =
        store.pruneOldEntries(favoriteLinks, maxAgeDays)

    /** 能力 re-enable 时移除禁用占位，使 [listPendingInsightGenerationItems] 重新计入 pending。 */
    suspend fun purgeCapabilityDisabledStubs(): Int {
        val all = store.getAll()
        val toRemove = all.filter { (_, entry) ->
            entry.meta.stalenessHint == ArticleInsightLlmPolicy.STALENESS_CAPABILITY_DISABLED
        }.keys
        toRemove.forEach { store.remove(it) }
        if (toRemove.isNotEmpty()) {
            Log.i(tag, "purgeCapabilityDisabledStubs: removed=${toRemove.size}")
        }
        return toRemove.size
    }

    companion object {
        const val INSIGHT_STALENESS_GENERATION_FAILED = ArticleInsightBuilders.INSIGHT_STALENESS_GENERATION_FAILED

        suspend fun resolveTriageSkipLinksForFeed(
            items: List<FeedItem>,
            triageSkipLinksOverride: Set<String>? = null,
        ): Set<String> = ArticleInsightBuilders.resolveTriageSkipLinksForFeed(items, triageSkipLinksOverride)

        internal fun effectiveTimeMs(item: FeedItem): Long = ArticleInsightBuilders.effectiveTimeMs(item)

        internal fun isFailureFused(meta: InsightStatusMeta, nowMs: Long): Boolean =
            ArticleInsightBuilders.isFailureFused(meta, nowMs)

        internal fun shouldReuseExistingInsight(
            existing: ArticleInsight,
            currentInputKind: String,
        ): Boolean = ArticleInsightBuilders.shouldReuseExistingInsight(existing, currentInputKind)

        /**
         * 不论当前正文是全文还是 RSS 都会复用：此时不必读正文。全文是最严格的当前输入（RSS 缓存遇全文不复用），
         * 它下能复用即任何输入下都能复用。
         */
        internal fun shouldReuseExistingInsightForAnyInput(existing: ArticleInsight): Boolean =
            shouldReuseExistingInsight(existing, InsightInputKind.FULL_BODY)

        fun sortFeedItemsByNewestFirst(items: List<FeedItem>): List<FeedItem> =
            ArticleInsightBuilders.sortFeedItemsByNewestFirst(items)

        fun buildShortContentSkipInsight(
            item: FeedItem,
            insightInputKind: String,
            contentLength: Int,
        ): ArticleInsight = ArticleInsightBuilders.buildShortContentSkipInsight(item, insightInputKind, contentLength)

        fun buildTriageSkipInsight(
            item: FeedItem,
            insightInputKind: String,
        ): ArticleInsight = ArticleInsightBuilders.buildTriageSkipInsight(item, insightInputKind)

        suspend fun buildCapabilityDisabledInsight(
            item: FeedItem,
            insightInputKind: String,
            contentLengthForReadMinutes: Int,
        ): ArticleInsight = ArticleInsightBuilders.buildCapabilityDisabledInsight(
            item,
            insightInputKind,
            contentLengthForReadMinutes,
        )

        suspend fun buildFromFeedItem(
            item: FeedItem,
            insightInputKind: String = InsightInputKind.RSS,
            recentFailureCount: Int = 0,
            lastFailureAt: Long = 0L,
        ): ArticleInsight = ArticleInsightBuilders.buildFromFeedItem(
            item,
            insightInputKind,
            recentFailureCount,
            lastFailureAt,
        )
    }
}
