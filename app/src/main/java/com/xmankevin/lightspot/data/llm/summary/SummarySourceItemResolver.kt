package com.xmankevin.lightspot.data.llm.summary

import com.xmankevin.lightspot.data.insight.topic.TopicSourceMatcher
import com.xmankevin.lightspot.data.llm.engine.OnDeviceEmbedding
import com.xmankevin.lightspot.data.llm.prevec.VectorStore
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.InboxTriageHomeSnapshot
import com.xmankevin.lightspot.data.source.DailySourceItemSelector
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.util.time.parsePubDateForLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 每日 / 7 天 / 收藏摘要的源资讯挑选：无主题时走 FeedRepository 默认源；有主题时在日期窗 / 收藏集内
 * 经 [TopicSourceMatcher]（关键词 + Embedding KNN）挑选并按 cap 截断。只读，不写状态。
 */
internal class SummarySourceItemResolver(
    private val feedRepo: FeedRepository,
    private val vectorStore: VectorStore,
    private val onDeviceEmbedding: OnDeviceEmbedding,
    private val feedItems: () -> List<FeedItem>,
    private val favoriteLinks: () -> Set<String>,
) {
    suspend fun resolveDailySourceItems(
        dateYmd: String,
        keywords: List<String>,
        triageSnapshot: InboxTriageHomeSnapshot?,
        stageRecorder: ((stageId: String, label: String, durationMs: Long) -> Unit)? = null,
    ): List<FeedItem> = withContext(Dispatchers.IO) {
        if (keywords.isEmpty()) {
            return@withContext feedRepo.getDailySourceItemsForDate(dateYmd, triageSnapshot)
        }
        val range = DailySourceItemSelector.resolveDailySourceDayMs(dateYmd) ?: return@withContext emptyList()
        val (startMs, endMs) = range
        val dayItems = feedRepo.getCachedOnly().filter { parsePubDateForLabel(it.pubDate) in startMs..endMs }
        val eligible = DailySourceItemSelector.filterEligibleItems(dayItems, triageSnapshot)
        TopicSourceMatcher.select(
            candidates = eligible,
            tokens = keywords,
            embedExtraTerms = emptyList(),
            vectorStore = vectorStore,
            embedding = onDeviceEmbedding,
            cap = DailySourceItemSelector.DAILY_SOURCE_ITEM_CAP,
            stageRecorder = stageRecorder,
        )
    }

    suspend fun resolveWeeklySourceItems(
        keywords: List<String>,
        triageSnapshot: InboxTriageHomeSnapshot?,
        stageRecorder: ((stageId: String, label: String, durationMs: Long) -> Unit)? = null,
    ): List<FeedItem> = withContext(Dispatchers.IO) {
        if (keywords.isEmpty()) {
            return@withContext feedRepo.getWeeklySourceItems(triageSnapshot)
        }
        val cutoff = System.currentTimeMillis() - 7 * 24 * 60 * 60 * 1000L
        val weekItems = feedRepo.getCachedOnly().filter { parsePubDateForLabel(it.pubDate) >= cutoff }
        val eligible = DailySourceItemSelector.filterEligibleItems(weekItems, triageSnapshot)
        TopicSourceMatcher.select(
            candidates = eligible,
            tokens = keywords,
            embedExtraTerms = emptyList(),
            vectorStore = vectorStore,
            embedding = onDeviceEmbedding,
            cap = DailySourceItemSelector.WEEKLY_SOURCE_ITEM_CAP,
            stageRecorder = stageRecorder,
        )
    }

    suspend fun resolveFavoriteSourceItems(
        keywords: List<String>,
        embedExtraTerms: List<String>,
        stageRecorder: ((stageId: String, label: String, durationMs: Long) -> Unit)? = null,
    ): List<FeedItem> = withContext(Dispatchers.IO) {
        val candidates = feedItems().filter { it.link in favoriteLinks() }
        TopicSourceMatcher.select(
            candidates = candidates,
            tokens = keywords,
            embedExtraTerms = embedExtraTerms,
            vectorStore = vectorStore,
            embedding = onDeviceEmbedding,
            cap = DailySourceItemSelector.DAILY_SOURCE_ITEM_CAP,
            stageRecorder = stageRecorder,
        )
    }
}
