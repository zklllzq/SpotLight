package com.xmankevin.lightspot.core.startup

import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
import com.xmankevin.lightspot.data.insight.triage.HomeFeedListMode
import com.xmankevin.lightspot.data.insight.triage.InboxTriageUserRules
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord

/** 首屏快照里的分流布局，避免再等 Inbox DataStore 才挂树。 */
data class ColdStartInboxLayout(
    val listMode: HomeFeedListMode,
    val heapRecords: List<InboxTriageHeapRecord>,
    val anomalyAlerts: List<AnomalyAlert>,
    val lastAutoBumpKey: String? = null,
    val memberItems: List<FeedItem> = emptyList(),
    val seated: Boolean = false,
    val userRules: InboxTriageUserRules = InboxTriageUserRules.Empty,
) {
    /** 去掉空 id / 空成员。不按条数丢弃，DataStore 回退必须走这里。 */
    fun cleanedHeapRecords(): List<InboxTriageHeapRecord> {
        val cleaned = ArrayList<InboxTriageHeapRecord>(heapRecords.size)
        for (heap in heapRecords) {
            val id = heap.heapId.trim()
            val members = heap.members.filter { it.link.isNotBlank() && it.bucket.isNotBlank() }
            if (id.isEmpty() || members.isEmpty()) continue
            cleaned.add(heap.copy(heapId = id, members = members))
        }
        return cleaned
    }

    /** 丢掉串进快照的资讯条；组数离谱时整段不信，改走 DataStore。 */
    fun trustedHeapRecords(): List<InboxTriageHeapRecord> {
        val cleaned = cleanedHeapRecords()
        return if (ColdStartWorkPolicy.shouldTrustPersistedHeapRecords(cleaned.size)) {
            cleaned
        } else {
            emptyList()
        }
    }
}

/** Application 冷启动 feed 预热结果：items + 首屏分组 + 首屏展示标题，供 HomeViewModel.Factory 一次性注入。 */
data class ColdStartFeedBootstrap(
    val items: List<FeedItem>,
    val sections: Pair<List<Pair<String, List<FeedItem>>>, List<String>>?,
    val formattedTitles: Map<String, String> = emptyMap(),
    val inboxLayout: ColdStartInboxLayout? = null,
    val persistedFullItemCount: Int = 0,
    val datePrefixOfComplete: Boolean = false,
) {
    fun groupedItemCount(): Int = sections?.first?.sumOf { it.second.size } ?: items.size

    fun isIncompletePeekFirstScreen(): Boolean = ColdStartWorkPolicy.isIncompletePeekFirstScreen()

    /** Splash / Factory 只挂日期前缀；分流 sidecar 完整保留。 */
    fun forFirstPaint(peekLimit: Int = ColdStartWorkPolicy.firstScreenPeekItemLimit()): ColdStartFeedBootstrap {
        val painted = if (groupedItemCount() <= peekLimit) {
            this
        } else {
            firstScreenSlice(peekLimit).copy(datePrefixOfComplete = true)
        }
        return painted.withRetainedExtraTitles(formattedTitles).withoutRawExtraTitles()
    }
    /** 首屏可见封面 URL，供启动层下把 Coil 内存预热完再进页。 */
    fun coverUrlsForPrefetch(limit: Int = 8): List<String> {
        if (limit <= 0 || items.isEmpty()) return emptyList()
        val out = ArrayList<String>(limit)
        val seen = HashSet<String>()
        fun addFrom(source: List<FeedItem>): Boolean {
            for (item in source) {
                val url = item.imageUrl?.takeIf { it.isNotBlank() }
                    ?: item.imageUrls.firstOrNull()?.takeIf { it.isNotBlank() }
                    ?: continue
                if (!url.startsWith("http://") && !url.startsWith("https://")) continue
                if (!seen.add(url)) continue
                out.add(url)
                if (out.size >= limit) return true
            }
            return false
        }
        val grouped = sections?.first
        if (!grouped.isNullOrEmpty()) {
            for ((_, groupedItems) in grouped) {
                if (addFrom(groupedItems)) return out
            }
        } else {
            addFrom(items)
        }
        return out
    }

    /** 首屏切片：保留分组顺序与前 [limit] 条，供冷启动 Factory 在整表解析完成前挂树。 */
    fun firstScreenSlice(limit: Int): ColdStartFeedBootstrap {
        if (limit <= 0 || items.isEmpty()) return this
        val grouped = sections?.first
        if (grouped.isNullOrEmpty()) {
            val sliced = items.take(limit)
            return copy(
                items = sliced,
                formattedTitles = formattedTitles.filterKeys { link -> sliced.any { it.link == link } },
            )
        }
        val nextGroups = ArrayList<Pair<String, List<FeedItem>>>(grouped.size)
        val nextLabels = ArrayList<String>(sections.second.size)
        var remaining = limit
        for ((label, list) in grouped) {
            if (remaining <= 0) break
            val take = list.take(remaining)
            if (take.isEmpty()) continue
            nextGroups.add(label to take)
            nextLabels.add(label)
            remaining -= take.size
        }
        val slicedItems = nextGroups.flatMap { it.second }
        return copy(
            items = slicedItems,
            sections = nextGroups to nextLabels,
            formattedTitles = formattedTitles.filterKeys { link -> slicedItems.any { it.link == link } },
        )
    }

    /**
     * 把异常组证据条钉进 [items]，不改日期分组。
     * 首屏切片只有日期前缀时，证据条仍须在 Factory 的 items 里，[prependAnomalyHeaps] 才能画出卡片。
     */
    fun withPinnedItems(
        pinItems: List<FeedItem>,
        titleLookup: Map<String, String> = formattedTitles,
    ): ColdStartFeedBootstrap {
        if (pinItems.isEmpty()) return this
        val have = HashSet<String>(items.size + pinItems.size)
        for (item in items) {
            if (item.link.isNotBlank()) have.add(item.link)
        }
        val extra = ArrayList<FeedItem>(pinItems.size)
        for (item in pinItems) {
            val link = item.link
            if (link.isBlank() || !have.add(link)) continue
            extra.add(item)
        }
        if (extra.isEmpty()) return this
        return copy(items = extra + items)
            .withRetainedExtraTitles(titleLookup)
            .withoutRawExtraTitles()
    }

    /** 日期前缀之外的组员 / 异常证据；标题只认 sidecar，不把 RSS 原文写进 formattedTitles。 */
    fun itemsOutsideDatePrefix(): List<FeedItem> {
        val grouped = HashSet<String>()
        val groups = sections?.first
        if (!groups.isNullOrEmpty()) {
            for ((_, list) in groups) {
                for (item in list) {
                    if (item.link.isNotBlank()) grouped.add(item.link)
                }
            }
        } else {
            for (item in items) {
                if (item.link.isNotBlank()) grouped.add(item.link)
            }
        }
        val out = ArrayList<FeedItem>()
        val seen = HashSet<String>()
        fun consider(item: FeedItem) {
            val link = item.link
            if (link.isBlank() || link in grouped || !seen.add(link)) return
            out.add(item)
        }
        inboxLayout?.memberItems.orEmpty().forEach(::consider)
        if (!groups.isNullOrEmpty()) {
            items.forEach(::consider)
        }
        return out
    }

    fun withHeapSidecarTitles(sidecarTitles: Map<String, String>): ColdStartFeedBootstrap {
        val extras = itemsOutsideDatePrefix()
        if (extras.isEmpty()) return this
        val titles = LinkedHashMap(formattedTitles)
        for (item in extras) {
            val dcs = sidecarTitles[item.link]?.takeIf { it.isNotBlank() }
            if (dcs != null) {
                titles[item.link] = dcs
            } else {
                titles.remove(item.link)
            }
        }
        return copy(formattedTitles = titles)
    }

    /**
     * 切片后把日期前缀外的 DCS 标题从 [source] 拷回来。
     * 与 RSS 原文相同的条目视为旧快照塞进去的原文，不拷，避免首帧先闪原文。
     */
    fun withRetainedExtraTitles(source: Map<String, String>): ColdStartFeedBootstrap {
        val extras = itemsOutsideDatePrefix()
        if (extras.isEmpty()) return this
        val titles = LinkedHashMap(formattedTitles)
        var changed = false
        for (item in extras) {
            val kept = source[item.link]?.takeIf { it.isNotBlank() } ?: continue
            if (kept == item.title) continue
            if (titles[item.link] == kept) continue
            titles[item.link] = kept
            changed = true
        }
        return if (changed) copy(formattedTitles = titles) else this
    }

    fun withoutRawExtraTitles(): ColdStartFeedBootstrap {
        val extras = itemsOutsideDatePrefix()
        if (extras.isEmpty()) return this
        val titles = LinkedHashMap(formattedTitles)
        var changed = false
        for (item in extras) {
            val current = titles[item.link] ?: continue
            if (current != item.title) continue
            titles.remove(item.link)
            changed = true
        }
        return if (changed) copy(formattedTitles = titles) else this
    }

    /**
     * AI 分流首屏：日期前缀仍是资讯列表；组序按完整资讯坐好后写入 sidecar。
     */
    fun withAiFirstScreen(
        limit: Int,
        layout: ColdStartInboxLayout,
        followedTitles: Set<String> = emptySet(),
    ): ColdStartFeedBootstrap {
        val seated = layout.seatedOnCompleteFeed(
            items = items,
            followedTitles = followedTitles,
            includeLeftover = true,
        )
        val dateSlice = firstScreenSlice(limit)
        check(ColdStartWorkPolicy.shouldKeepDatePeekItemsSeparateFromHeapPayload())
        return dateSlice.copy(inboxLayout = seated)
            .withRetainedExtraTitles(formattedTitles)
            .withoutRawExtraTitles()
    }
}
