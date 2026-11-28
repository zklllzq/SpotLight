package com.xmankevin.lightspot.data.insight.triage

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapMember
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord
import com.xmankevin.lightspot.util.time.parsePubDateForLabel
import java.util.TimeZone

/**
 * AI 分流组内篇目次序的唯一口径（展示、落库、覆盖安装清洗共用）。
 *
 * 档位折算成天数：现在读按发布当天算，稍后读视为再早 1 天，可跳过视为再早 2 天；
 * 折算日新的在前，同一折算日发布时间新的在前，再同则档位高的在前。
 * 例：今天的稍后读与昨天的现在读同分；今天的可跳过、昨天的稍后读、前天的现在读同分；
 * 三天前的现在读排在今天的可跳过之后。
 *
 * 日按本地自然日切分。两篇的折算日差不随墙钟推移变化，所以按本口径落库的次序不会过期。
 * 发布时间解析不了的篇目排在组末。
 */
object InboxTriageHeapMemberOrderPolicy {
    private const val DayMs = 24L * 60L * 60L * 1000L
    private const val PubSanityMinMs = 946684800000L

    fun dayPenalty(rank: InboxTriageHeapBucketRank): Long = when (rank) {
        InboxTriageHeapBucketRank.NOW -> 0L
        InboxTriageHeapBucketRank.LATER -> 1L
        InboxTriageHeapBucketRank.SKIP -> 2L
    }

    /** 解析不了或早于 2000 年的发布时间记为 0，排序时垫底。 */
    fun pubMsOrZero(pubDate: String): Long {
        val parsed = parsePubDateForLabel(pubDate)
        return if (parsed >= PubSanityMinMs) parsed else 0L
    }

    /** 折算后的本地自然日序号；发布时间未知返回 null。 */
    fun weightedDay(
        pubMs: Long,
        rank: InboxTriageHeapBucketRank,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Long? {
        if (pubMs <= 0L) return null
        val localDay = Math.floorDiv(pubMs + timeZone.getOffset(pubMs), DayMs)
        return localDay - dayPenalty(rank)
    }

    fun <T> comparator(
        pubMs: (T) -> Long,
        rank: (T) -> InboxTriageHeapBucketRank,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Comparator<T> =
        compareByDescending<T> { weightedDay(pubMs(it), rank(it), timeZone) ?: Long.MIN_VALUE }
            .thenByDescending { pubMs(it) }
            .thenBy { dayPenalty(rank(it)) }

    fun orderArticles(
        articles: List<HomeTopicHeapArticle>,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): List<HomeTopicHeapArticle> {
        if (articles.size < 2) return articles
        val pubByLink = HashMap<String, Long>(articles.size)
        for (article in articles) {
            pubByLink.getOrPut(article.item.link) { pubMsOrZero(article.item.pubDate) }
        }
        return articles.sortedWith(
            comparator(
                pubMs = { pubByLink[it.item.link] ?: 0L },
                rank = { it.rank },
                timeZone = timeZone,
            ),
        )
    }

    fun pubMsByLink(items: Iterable<FeedItem>): Map<String, Long> {
        val out = HashMap<String, Long>()
        for (item in items) {
            val link = item.link
            if (link.isBlank() || out.containsKey(link)) continue
            out[link] = pubMsOrZero(item.pubDate)
        }
        return out
    }

    /** 落库前统一组内成员次序；查不到资讯的成员视为发布时间未知。组序不动。 */
    fun orderRecords(
        records: List<InboxTriageHeapRecord>,
        pubMsByLink: Map<String, Long>,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): List<InboxTriageHeapRecord> {
        if (records.isEmpty()) return records
        val memberComparator = comparator<InboxTriageHeapMember>(
            pubMs = { pubMsByLink[it.link] ?: 0L },
            rank = { inboxTriageBucketRank(it.bucket) },
            timeZone = timeZone,
        )
        var changed = false
        val ordered = records.map { record ->
            if (record.members.size < 2) return@map record
            val sorted = record.members.sortedWith(memberComparator)
            if (sorted == record.members) record
            else {
                changed = true
                record.copy(members = sorted)
            }
        }
        return if (changed) ordered else records
    }

    fun needsReorder(
        records: List<InboxTriageHeapRecord>,
        pubMsByLink: Map<String, Long>,
        timeZone: TimeZone = TimeZone.getDefault(),
    ): Boolean = orderRecords(records, pubMsByLink, timeZone) !== records
}
