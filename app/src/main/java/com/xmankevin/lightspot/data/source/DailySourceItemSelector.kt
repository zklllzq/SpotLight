package com.xmankevin.lightspot.data.source

import com.xmankevin.lightspot.data.insight.triage.InboxTriageBucketsResult
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.InboxTriageHomeSnapshot
import com.xmankevin.lightspot.util.time.getDateLabel
import com.xmankevin.lightspot.util.time.parsePubDateForLabel
import java.text.SimpleDateFormat
import java.util.Locale

/** 每日播客 / 每日简报 / 7 天档案共用的优先级选材（收藏 → NOW → LATER → 其余，排除 SKIP）。 */
object DailySourceItemSelector {

    const val DAILY_SOURCE_ITEM_CAP = 50
    const val WEEKLY_SOURCE_ITEM_CAP = 100

    /** yyyy-MM-dd → 当天 [startMs, endMs]（含端点）。 */
    fun resolveDailySourceDayMs(dateYyyyMmDd: String): Pair<Long, Long>? {
        if (dateYyyyMmDd.isBlank()) return null
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val dayStart = sdf.parse(dateYyyyMmDd.trim()) ?: return null
            val startMs = dayStart.time
            val endMs = startMs + 24L * 60 * 60 * 1000 - 1
            startMs to endMs
        } catch (_: Exception) {
            null
        }
    }

    fun filterItemsForDay(
        items: List<FeedItem>,
        dateYyyyMmDd: String?,
        dateLabel: String?,
    ): List<FeedItem> {
        if (!dateYyyyMmDd.isNullOrBlank()) {
            val range = resolveDailySourceDayMs(dateYyyyMmDd) ?: return emptyList()
            val (startMs, endMs) = range
            return items.filter { parsePubDateForLabel(it.pubDate) in startMs..endMs }
        }
        if (!dateLabel.isNullOrBlank()) {
            return items.filter { getDateLabel(it.pubDate) == dateLabel }
        }
        return emptyList()
    }

    fun filterEligibleItems(
        items: List<FeedItem>,
        triageSnapshot: InboxTriageHomeSnapshot?,
    ): List<FeedItem> {
        val skipLinks = triageSnapshot?.buckets
            ?.get(InboxTriageBucketsResult.BUCKET_SKIP)
            .orEmpty()
            .map { it.link }
            .toSet()
        return items
            .filter { it.link !in skipLinks }
            .distinctBy { it.link }
    }

    /**
     * @param favoriteLinks 收藏 link 集合
     * @param triageSnapshot 首页 AI 分流快照（可为 null，则仅按收藏 + 时间序）
     */
    fun selectDailySourceItems(
        dayItems: List<FeedItem>,
        favoriteLinks: Set<String>,
        triageSnapshot: InboxTriageHomeSnapshot?,
    ): List<FeedItem> = selectSourceItems(
        dayItems = dayItems,
        favoriteLinks = favoriteLinks,
        triageSnapshot = triageSnapshot,
        cap = DAILY_SOURCE_ITEM_CAP,
    )

    fun selectWeeklySourceItems(
        weekItems: List<FeedItem>,
        favoriteLinks: Set<String>,
        triageSnapshot: InboxTriageHomeSnapshot?,
    ): List<FeedItem> = selectSourceItems(
        dayItems = weekItems,
        favoriteLinks = favoriteLinks,
        triageSnapshot = triageSnapshot,
        cap = WEEKLY_SOURCE_ITEM_CAP,
    )

    fun selectSourceItems(
        dayItems: List<FeedItem>,
        favoriteLinks: Set<String>,
        triageSnapshot: InboxTriageHomeSnapshot?,
        cap: Int,
    ): List<FeedItem> {
        if (dayItems.isEmpty() || cap <= 0) return emptyList()
        val nowLinks = triageSnapshot?.buckets
            ?.get(InboxTriageBucketsResult.BUCKET_NOW)
            .orEmpty()
            .map { it.link }
            .toSet()
        val laterLinks = triageSnapshot?.buckets
            ?.get(InboxTriageBucketsResult.BUCKET_LATER)
            .orEmpty()
            .map { it.link }
            .toSet()

        val eligible = filterEligibleItems(dayItems, triageSnapshot)
        if (eligible.isEmpty()) return emptyList()

        fun byPubDateDesc(list: List<FeedItem>) =
            list.sortedByDescending { parsePubDateForLabel(it.pubDate) }

        val favorites = byPubDateDesc(eligible.filter { it.link in favoriteLinks })
        val favoriteSet = favorites.map { it.link }.toSet()
        val nowBucket = byPubDateDesc(
            eligible.filter { it.link in nowLinks && it.link !in favoriteSet },
        )
        val nowSet = nowBucket.map { it.link }.toSet()
        val laterBucket = byPubDateDesc(
            eligible.filter {
                it.link in laterLinks && it.link !in favoriteSet && it.link !in nowSet
            },
        )
        val pickedSet = favoriteSet + nowSet + laterBucket.map { it.link }.toSet()
        val rest = byPubDateDesc(eligible.filter { it.link !in pickedSet })

        val result = mutableListOf<FeedItem>()
        val seen = mutableSetOf<String>()
        fun appendFrom(list: List<FeedItem>) {
            for (item in list) {
                if (item.link in seen) continue
                if (result.size >= cap) return
                seen.add(item.link)
                result.add(item)
            }
        }
        appendFrom(favorites)
        appendFrom(nowBucket)
        appendFrom(laterBucket)
        appendFrom(rest)
        return result
    }
}
