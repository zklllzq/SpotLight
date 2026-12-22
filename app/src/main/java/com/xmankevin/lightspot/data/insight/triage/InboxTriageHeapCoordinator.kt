package com.xmankevin.lightspot.data.insight.triage
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapMember
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlertText
import com.xmankevin.lightspot.data.insight.anomaly.liveAnomalyAlerts
import com.xmankevin.lightspot.data.insight.anomaly.showsAnomalyEvidenceChain
const val UNCATEGORIZED_HEAP_ID = "uncategorized"
const val UNCATEGORIZED_HEAP_TITLE = "未分类"

/** 组内达到此条数才收成「查看更多」；外露始终最新 [HomeTopicHeapPreviewLimit] 条。 */
const val HomeTopicHeapPreviewLimit = 3

fun HomeTopicVisibleHeap.previewArticles(): List<HomeTopicHeapArticle> =
    articles.take(HomeTopicHeapPreviewLimit)

fun HomeTopicVisibleHeap.shouldShowMoreCard(): Boolean =
    articles.size > HomeTopicHeapPreviewLimit

/** AI 分流卡片档位标签：NOW→现在读，LATER→稍后读，SKIP→可跳过。 */
fun inboxTriageBucketDisplayLabel(bucket: String): String = when (inboxTriageBucketRank(bucket)) {
    InboxTriageHeapBucketRank.NOW -> "现在读"
    InboxTriageHeapBucketRank.LATER -> "稍后读"
    InboxTriageHeapBucketRank.SKIP -> "可跳过"
}

enum class InboxTriageHeapBucketRank {
    NOW,
    LATER,
    SKIP,
}

data class HomeTopicHeapArticle(
    val item: FeedItem,
    val bucket: String,
    val rank: InboxTriageHeapBucketRank,
)

data class HomeTopicVisibleHeap(
    val heapId: String,
    val title: String,
    val articles: List<HomeTopicHeapArticle>,
    val hero: FeedItem?,
    val bestRank: InboxTriageHeapBucketRank,
    val isUncategorized: Boolean = false,
    val isAnomaly: Boolean = false,
    val anomalySignature: String? = null,
    val anomalyRead: Boolean = false,
    val anomalyKind: com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert.Kind? = null,
    val anomalyEvidence: List<com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert.EvidenceSource> = emptyList(),
    val anomalyTimeline: List<com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert.TimelinePoint> = emptyList(),
    /** 骤增组的完整主题。[title] 会打点，忽略和取消忽略认这个。 */
    val surgeTopic: String? = null,
    /** 骤增组的规则原话，忽略时一并记下。 */
    val surgeSeed: String = "",
) {
    val visibleCount: Int get() = articles.size
}

fun anomalyHeapId(signature: String): String = "anomaly_$signature"

fun isHeapArticleOpenable(heap: HomeTopicVisibleHeap, link: String): Boolean {
    if (link.isBlank()) return false
    return heap.articles.any { it.item.link == link }
}

/** 收藏或文章播客后，可跳过升为现在读。只改这一篇所在组的组内次序，组与组的先后不动。 */
fun promoteSkipToNowHeaps(
    heaps: List<HomeTopicVisibleHeap>,
    link: String,
): List<HomeTopicVisibleHeap> {
    if (link.isBlank()) return heaps
    return heaps.map { heap ->
        if (heap.articles.none { it.item.link == link && it.rank == InboxTriageHeapBucketRank.SKIP }) {
            return@map heap
        }
        val articles = InboxTriageHeapMemberOrderPolicy.orderArticles(
            heap.articles.map { article ->
                if (article.item.link == link && article.rank == InboxTriageHeapBucketRank.SKIP) {
                    article.copy(bucket = "NOW", rank = InboxTriageHeapBucketRank.NOW)
                } else {
                    article
                }
            },
        )
        heap.copy(
            articles = articles,
            hero = articles.firstOrNull()?.item ?: heap.hero,
            bestRank = articles.minBy { it.rank.ordinal }.rank,
        )
    }
}

/** AI 分流列表：组标题在 LazyColumn 里的下标（摘要 / 组 spacer / 异常组证据链与首页同一套）。 */
fun homeAiHeapHeaderLazyIndex(
    heaps: List<HomeTopicVisibleHeap>,
    heapId: String,
    evidenceSlots: (HomeTopicVisibleHeap) -> Int = { heap ->
        if (heap.showsAnomalyEvidenceChain()) 1 else 0
    },
): Int {
    var index = 0
    index++ // summary_section
    heaps.forEachIndexed { heapIndex, heap ->
        if (heapIndex > 0) index++
        if (heap.heapId == heapId) return index
        index++
        index += evidenceSlots(heap)
        if (!heap.isAnomaly) {
            index += heap.previewArticles().size
            if (heap.shouldShowMoreCard()) index++
        }
    }
    return 0
}

fun heapScrollAnchorAfterRerun(
    previousVisible: List<HomeTopicVisibleHeap>,
    nextVisible: List<HomeTopicVisibleHeap>,
    firstVisibleHeapId: String?,
): String? {
    if (firstVisibleHeapId.isNullOrBlank()) return null
    if (nextVisible.any { it.heapId == firstVisibleHeapId }) return firstVisibleHeapId
    val prev = previousVisible.firstOrNull { it.heapId == firstVisibleHeapId } ?: return firstVisibleHeapId
    nextVisible.firstOrNull { it.title == prev.title }?.heapId?.let { return it }
    val shared = prev.articles.map { it.item.link }.toSet()
    nextVisible.firstOrNull { heap -> heap.articles.any { it.item.link in shared } }?.heapId?.let { return it }
    return firstVisibleHeapId
}

fun prependAnomalyHeaps(
    topicHeaps: List<HomeTopicVisibleHeap>,
    alerts: List<AnomalyAlert>,
    feedItems: List<FeedItem>,
    readSignatures: Set<String> = emptySet(),
    hasCover: (FeedItem) -> Boolean = { it.hasHeapCover() },
    nowMs: Long = System.currentTimeMillis(),
    showWithoutTopicHeaps: Boolean = false,
): List<HomeTopicVisibleHeap> {
    val live = liveAnomalyAlerts(
        alerts = alerts,
        feedItems = feedItems,
        readSignatures = readSignatures,
        nowMs = nowMs,
    )
    if (live.isEmpty()) return topicHeaps
    if (topicHeaps.isEmpty() && !showWithoutTopicHeaps) return topicHeaps
    val feedByLink = LinkedHashMap<String, FeedItem>(feedItems.size)
    for (item in feedItems) {
        if (item.link.isBlank() || feedByLink.containsKey(item.link)) continue
        feedByLink[item.link] = item
    }
    val bucketByLink = HashMap<String, HomeTopicHeapArticle>()
    for (heap in topicHeaps) {
        if (heap.isAnomaly) continue
        for (article in heap.articles) {
            if (article.item.link.isNotBlank()) bucketByLink.putIfAbsent(article.item.link, article)
        }
    }
    val anomalyHeaps = live.mapNotNull { alert ->
        val topic = AnomalyAlertText.topicOf(alert) ?: return@mapNotNull null
        val articles = orderHeapArticles(
            alert.evidenceLinks.mapNotNull { link ->
                val item = feedByLink[link] ?: return@mapNotNull null
                val placed = bucketByLink[link]
                HomeTopicHeapArticle(
                    item = item,
                    bucket = placed?.bucket ?: "NOW",
                    rank = placed?.rank ?: InboxTriageHeapBucketRank.NOW,
                )
            },
        )
        val (evidence, timeline) = com.xmankevin.lightspot.data.insight.anomaly.attachCachedFeedArticles(
            sources = alert.evidenceSources.orEmpty(),
            timeline = alert.timeline.orEmpty(),
            feedItems = feedItems,
        )
        HomeTopicVisibleHeap(
            heapId = anomalyHeapId(alert.signature),
            title = AnomalyAlertText.displayTitle(topic, alert.kind),
            articles = articles,
            hero = articles.firstOrNull()?.item?.takeIf(hasCover),
            bestRank = InboxTriageHeapBucketRank.NOW,
            isAnomaly = true,
            anomalySignature = alert.signature,
            anomalyRead = false,
            anomalyKind = alert.kind,
            surgeTopic = topic.takeIf { alert.kind == AnomalyAlert.Kind.SURGE },
            surgeSeed = alert.seed,
            anomalyEvidence = evidence,
            anomalyTimeline = timeline,
        )
    }
    return anomalyHeaps + topicHeaps
}

internal fun inboxTriageBucketRank(bucket: String): InboxTriageHeapBucketRank {
    return when (bucket.trim().uppercase()) {
        "NOW", "现在读" -> InboxTriageHeapBucketRank.NOW
        "LATER", "稍后阅读", "稍后读" -> InboxTriageHeapBucketRank.LATER
        else -> InboxTriageHeapBucketRank.SKIP
    }
}

internal fun FeedItem.hasHeapCover(): Boolean =
    !imageUrl.isNullOrBlank() || imageUrls.any { it.isNotBlank() }

private fun pickHero(
    articles: List<HomeTopicHeapArticle>,
    hasCover: (FeedItem) -> Boolean,
): FeedItem? = articles.firstOrNull { hasCover(it.item) }?.item

/** 组内资讯排序：口径见 [InboxTriageHeapMemberOrderPolicy]。 */
internal fun orderHeapArticles(articles: List<HomeTopicHeapArticle>): List<HomeTopicHeapArticle> =
    InboxTriageHeapMemberOrderPolicy.orderArticles(articles)

internal fun HomeTopicVisibleHeap.withMergedArticles(
    articles: List<HomeTopicHeapArticle>,
): HomeTopicVisibleHeap {
    val ordered = orderHeapArticles(articles)
    if (ordered.isEmpty()) return this
    return copy(
        articles = ordered,
        hero = pickHero(ordered) { it.hasHeapCover() },
        bestRank = ordered.minOf { it.rank },
    )
}

private fun heapNewestPubMs(heap: HomeTopicVisibleHeap): Long =
    heap.articles.maxOfOrNull { InboxTriageHeapMemberOrderPolicy.pubMsOrZero(it.item.pubDate) } ?: 0L

private const val HeapRecencyBandDayMs = 24L * 60L * 60L * 1000L
private const val HeapRecencyBandWeekMs = 7L * HeapRecencyBandDayMs
private const val HeapFollowPromoteMaxTopics = 8

internal fun heapRecencyBand(newestPubMs: Long, nowMs: Long): Int {
    val age = (nowMs - newestPubMs).coerceAtLeast(0L)
    return when {
        age <= HeapRecencyBandDayMs -> 0
        age <= HeapRecencyBandWeekMs -> 1
        else -> 2
    }
}

/**
 * 具名堆排序键，与 [sortNamedTopicHeaps] 同一套：
 * 未分类垫底，再按新度档（24h / 7 天 / 更早），档内抬关注组，然后更新时间、档位、组名。
 * 关注主题太多时不再抬关注。
 */
internal fun namedTopicHeapComparator(
    nowMs: Long,
    followedTitles: Set<String>,
    followedTopicCount: Int,
): Comparator<HomeTopicVisibleHeap> {
    val promoteFollowed = followedTitles.isNotEmpty() && followedTopicCount < HeapFollowPromoteMaxTopics
    val followedNorm = followedTitles.map { it.trim() }.filter { it.isNotEmpty() }.toHashSet()
    return compareBy<HomeTopicVisibleHeap> { if (it.isUncategorized) 1 else 0 }
        .thenBy { heapRecencyBand(heapNewestPubMs(it), nowMs) }
        .thenBy { heap ->
            if (!promoteFollowed || heap.isUncategorized) 1
            else if (heap.title.trim() in followedNorm) 0 else 1
        }
        .thenByDescending { heapNewestPubMs(it) }
        .thenBy { it.bestRank.ordinal }
        .thenBy { it.title }
}

/**
 * 具名堆：先按新度档（24h / 7 天 / 更早），档内再抬关注组；
 * 关注主题太多时不再抬关注，只按时间。未分类垫底。
 */
internal fun sortNamedTopicHeaps(
    heaps: List<HomeTopicVisibleHeap>,
    nowMs: Long = System.currentTimeMillis(),
    followedTitles: Set<String> = emptySet(),
    followedTopicCount: Int = followedTitles.size,
): List<HomeTopicVisibleHeap> =
    heaps.sortedWith(namedTopicHeapComparator(nowMs, followedTitles, followedTopicCount))

/**
 * 更换分组之后：只挪排序键变了的具名组，插回 [sortNamedTopicHeaps] 的位置。
 * 键没变的组（含异常组）保持原相对顺序，避免一次换组把时间漂移或关注抬组整表重排。
 * [before] 是换组前的上屏组，[seated] 是成员已更新、组序仍按原位对齐的下一帧。
 */
internal fun realignNamedHeapsAfterMembershipChange(
    before: List<HomeTopicVisibleHeap>,
    seated: List<HomeTopicVisibleHeap>,
    nowMs: Long = System.currentTimeMillis(),
    followedTitles: Set<String> = emptySet(),
    followedTopicCount: Int = followedTitles.size,
): List<HomeTopicVisibleHeap> {
    if (seated.size < 2 || before.isEmpty()) return seated
    val comparator = namedTopicHeapComparator(nowMs, followedTitles, followedTopicCount)
    val beforeById = HashMap<String, HomeTopicVisibleHeap>(before.size)
    for (heap in before) {
        if (!beforeById.containsKey(heap.heapId)) beforeById[heap.heapId] = heap
    }
    val stable = ArrayList<HomeTopicVisibleHeap>(seated.size)
    val movers = ArrayList<HomeTopicVisibleHeap>()
    for (heap in seated) {
        if (heap.isAnomaly) {
            stable.add(heap)
            continue
        }
        val old = beforeById[heap.heapId]
        if (old == null || comparator.compare(old, heap) != 0) movers.add(heap)
        else stable.add(heap)
    }
    if (movers.isEmpty()) return seated
    val orderedMovers = movers.sortedWith(comparator)
    val result = ArrayList<HomeTopicVisibleHeap>(seated.size)
    result.addAll(stable)
    for (mover in orderedMovers) {
        val index = result.indexOfFirst { existing ->
            !existing.isAnomaly && comparator.compare(mover, existing) < 0
        }
        if (index < 0) result.add(mover) else result.add(index, mover)
    }
    return result
}

/** 按已上屏组序重排分流库里的分组。异常组不在库里。库里多出来的组保持原相对顺序，接在后面。 */
internal fun orderHeapRecordsToMatchHeaps(
    records: List<InboxTriageHeapRecord>,
    heaps: List<HomeTopicVisibleHeap>,
): List<InboxTriageHeapRecord> {
    if (records.size < 2 || heaps.isEmpty()) return records
    val rank = HashMap<String, Int>(heaps.size)
    var next = 0
    for (heap in heaps) {
        if (heap.isAnomaly) continue
        if (!rank.containsKey(heap.heapId)) rank[heap.heapId] = next++
    }
    if (rank.isEmpty()) return records
    return records.withIndex()
        .sortedWith(compareBy<IndexedValue<InboxTriageHeapRecord>>({ rank[it.value.heapId] ?: Int.MAX_VALUE }, { it.index }))
        .map { it.value }
}

/** 筛选后的可见组跟着未筛选组的顺序走，不按筛掉成员之后的新度再排一次。 */
internal fun heapsInDisplayedOrder(
    content: List<HomeTopicVisibleHeap>,
    order: List<HomeTopicVisibleHeap>,
): List<HomeTopicVisibleHeap> {
    if (content.size < 2 || order.isEmpty()) return content
    val rank = HashMap<String, Int>(order.size)
    order.forEachIndexed { index, heap ->
        if (!rank.containsKey(heap.heapId)) rank[heap.heapId] = index
    }
    return content.withIndex()
        .sortedWith(compareBy<IndexedValue<HomeTopicVisibleHeap>>({ rank[it.value.heapId] ?: Int.MAX_VALUE }, { it.index }))
        .map { it.value }
}

internal fun leftoverItemMatchesHeapTitle(
    item: FeedItem,
    heapTitle: String,
    cache: InboxTriageHeapFitCache? = null,
): Boolean = inboxTriageItemFitsHeapTitle(item, heapTitle, cache)

/** 把 leftover 里能对上具名堆标题的篇目并进该组（增量与全量重新分流都走）。禁止另开新组。 */
internal fun absorbUncategorizedIntoIncomingHeaps(
    mergedNamed: List<InboxTriageHeapRecord>,
    incomingNamed: List<InboxTriageHeapRecord>,
    leftoverItems: List<FeedItem>,
    followedTitles: Set<String> = emptySet(),
): List<InboxTriageHeapRecord> {
    if (mergedNamed.isEmpty() || incomingNamed.isEmpty() || leftoverItems.isEmpty()) return mergedNamed
    val incomingUsable = incomingNamed.filter {
        val id = it.heapId.trim()
        id.isNotEmpty() && id != UNCATEGORIZED_HEAP_ID
    }
    if (incomingUsable.isEmpty()) return mergedNamed
    val incomingById = incomingUsable.associateBy { it.heapId.trim() }
    val incomingTitleKeys = incomingUsable.map { it.title.trim().lowercase() }.filter { it.isNotEmpty() }.toHashSet()
    val assigned = inboxTriageAssignedLinks(mergedNamed)
    val remaining = leftoverItems.filter { it.link.isNotBlank() && it.link !in assigned }.toMutableList()
    if (remaining.isEmpty()) return mergedNamed
    val fitCache = InboxTriageHeapFitCache()
    val followedNorm = followedTitles.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toHashSet()
    val extrasByIndex = Array(mergedNamed.size) { emptyList<FeedItem>() }
    val processOrder = mergedNamed.indices.sortedBy { i ->
        val titleKey = mergedNamed[i].title.trim().lowercase()
        if (titleKey in followedNorm) 0 else 1
    }
    for (i in processOrder) {
        val heap = mergedNamed[i]
        val titleKey = heap.title.trim().lowercase()
        val incomingHit = heap.heapId.trim() in incomingById || titleKey in incomingTitleKeys
        if (!incomingHit) continue
        val matchTitles = buildList {
            incomingById[heap.heapId.trim()]?.title?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
            if (heap.title.trim().isNotEmpty()) add(heap.title.trim())
        }.distinct()
        val extra = remaining.filter { item ->
            matchTitles.any { leftoverItemMatchesHeapTitle(item, it, fitCache) }
        }
        if (extra.isEmpty()) continue
        val extraLinks = extra.map { it.link }.toHashSet()
        remaining.removeAll { it.link in extraLinks }
        extrasByIndex[i] = extra
    }
    return mergedNamed.mapIndexed { i, heap ->
        val extra = extrasByIndex[i]
        if (extra.isEmpty()) return@mapIndexed heap
        val seen = heap.members.map { it.link }.toMutableSet()
        val members = heap.members.toMutableList()
        for (item in extra) {
            if (!seen.add(item.link)) continue
            members.add(InboxTriageHeapMember(link = item.link, bucket = "NOW"))
        }
        heap.copy(members = members)
    }
}

private fun assembleHeap(
    heapId: String,
    title: String,
    articles: List<HomeTopicHeapArticle>,
    isUncategorized: Boolean,
    hasCover: (FeedItem) -> Boolean,
    nowMs: Long,
): HomeTopicVisibleHeap? {
    if (articles.isEmpty()) return null
    val ordered = orderHeapArticles(articles)
    return HomeTopicVisibleHeap(
        heapId = heapId,
        title = title,
        articles = ordered,
        hero = pickHero(ordered, hasCover),
        bestRank = ordered.minOf { it.rank },
        isUncategorized = isUncategorized,
    )
}

/** 增量分流结果并进已有堆：同 heapId 或同议题名合并成员。全量重跑 incoming 为空时保留上一轮，禁止失败跑把专题抹成全未分类。 */
internal fun mergeInboxTriageHeapRecords(
    previous: List<InboxTriageHeapRecord>,
    incoming: List<InboxTriageHeapRecord>,
    replaceAll: Boolean,
): List<InboxTriageHeapRecord> {
    if (replaceAll) {
        if (incoming.isEmpty() && previous.isNotEmpty()) return previous
        return incoming
    }
    if (previous.isEmpty()) return incoming
    if (incoming.isEmpty()) return previous
    val byId = LinkedHashMap<String, InboxTriageHeapRecord>()
    val titleToId = HashMap<String, String>()
    for (record in previous) {
        val id = record.heapId.trim()
        if (id.isEmpty() || id == UNCATEGORIZED_HEAP_ID) continue
        byId[id] = record
        val titleKey = record.title.trim().lowercase()
        if (titleKey.isNotEmpty()) titleToId.putIfAbsent(titleKey, id)
    }
    for (incomingRecord in incoming) {
        val incomingId = incomingRecord.heapId.trim()
        if (incomingId.isEmpty() || incomingId == UNCATEGORIZED_HEAP_ID) continue
        val titleKey = incomingRecord.title.trim().lowercase()
        val targetId = when {
            incomingId in byId -> incomingId
            titleKey.isNotEmpty() && titleKey in titleToId -> titleToId.getValue(titleKey)
            else -> incomingId
        }
        val existing = byId[targetId]
        if (existing == null) {
            byId[targetId] = incomingRecord.copy(heapId = targetId)
            if (titleKey.isNotEmpty()) titleToId.putIfAbsent(titleKey, targetId)
            continue
        }
        val seen = existing.members.map { it.link }.toMutableSet()
        val members = existing.members.toMutableList()
        for (member in incomingRecord.members) {
            if (member.link.isBlank() || !seen.add(member.link)) continue
            members.add(member)
        }
        byId[targetId] = existing.copy(
            title = incomingRecord.title.trim().ifBlank { existing.title },
            members = members,
        )
    }
    return byId.values.toList()
}

/**
 * 配置导入：导入包里的分组并进本地。本地已有的篇目、组名一律以本地为准；
 * 同 heapId 或同议题名的组合并成员，其余导入组接在末尾。
 */
internal fun mergeImportedInboxTriageHeapRecords(
    local: List<InboxTriageHeapRecord>,
    imported: List<InboxTriageHeapRecord>,
): List<InboxTriageHeapRecord> {
    if (imported.isEmpty()) return local
    val byId = LinkedHashMap<String, InboxTriageHeapRecord>()
    val titleToId = HashMap<String, String>()
    val seenLinks = HashSet<String>()
    for (record in local) {
        val id = record.heapId.trim()
        if (id.isEmpty()) continue
        byId[id] = record
        record.title.trim().lowercase().takeIf { it.isNotEmpty() }?.let { titleToId.putIfAbsent(it, id) }
        record.members.forEach { if (it.link.isNotBlank()) seenLinks.add(it.link) }
    }
    for (record in imported) {
        val id = record.heapId.trim()
        if (id.isEmpty()) continue
        val members = record.members.filter { it.link.isNotBlank() && seenLinks.add(it.link) }
        if (members.isEmpty()) continue
        val titleKey = record.title.trim().lowercase()
        val targetId = when {
            id in byId -> id
            titleKey.isNotEmpty() && titleKey in titleToId -> titleToId.getValue(titleKey)
            else -> id
        }
        val existing = byId[targetId]
        byId[targetId] = existing?.copy(members = existing.members + members)
            ?: record.copy(heapId = targetId, members = members)
        if (titleKey.isNotEmpty()) titleToId.putIfAbsent(titleKey, targetId)
    }
    return byId.values.toList()
}

internal fun buildVisibleTopicHeaps(
    feedItems: List<FeedItem>,
    records: List<InboxTriageHeapRecord>,
    uncategorizedTitle: String = UNCATEGORIZED_HEAP_TITLE,
    hasCover: (FeedItem) -> Boolean = { it.hasHeapCover() },
    nowMs: Long = System.currentTimeMillis(),
    includeUncategorizedLeftover: Boolean = true,
    followedTitles: Set<String> = emptySet(),
    followedTopicCount: Int = followedTitles.size,
    preserveRecordOrder: Boolean = false,
): List<HomeTopicVisibleHeap> {
    if (feedItems.isEmpty()) return emptyList()
    val feedByLink = LinkedHashMap<String, FeedItem>(feedItems.size)
    for (item in feedItems) {
        if (item.link.isBlank() || feedByLink.containsKey(item.link)) continue
        feedByLink[item.link] = item
    }
    val assigned = HashSet<String>()
    val built = ArrayList<HomeTopicVisibleHeap>()
    for (record in records) {
        val id = record.heapId.trim()
        if (id.isEmpty()) continue
        val isUncategorized = id == UNCATEGORIZED_HEAP_ID
        if (isUncategorized && !preserveRecordOrder) continue
        val articles = record.members.mapNotNull { member ->
            val item = feedByLink[member.link] ?: return@mapNotNull null
            assigned.add(item.link)
            HomeTopicHeapArticle(
                item = item,
                bucket = member.bucket,
                rank = inboxTriageBucketRank(member.bucket),
            )
        }
        assembleHeap(
            heapId = id,
            title = record.title.trim().ifBlank { if (isUncategorized) uncategorizedTitle else id },
            articles = articles,
            isUncategorized = isUncategorized,
            hasCover = hasCover,
            nowMs = nowMs,
        )?.let { built.add(it) }
    }
    if (includeUncategorizedLeftover && !preserveRecordOrder) {
        val leftover = feedByLink.values.mapNotNull { item ->
            if (item.link in assigned) return@mapNotNull null
            HomeTopicHeapArticle(
                item = item,
                bucket = "SKIP",
                rank = InboxTriageHeapBucketRank.SKIP,
            )
        }
        assembleHeap(
            heapId = UNCATEGORIZED_HEAP_ID,
            title = uncategorizedTitle,
            articles = leftover,
            isUncategorized = true,
            hasCover = hasCover,
            nowMs = nowMs,
        )?.let { built.add(it) }
    }
    if (preserveRecordOrder) return built
    return sortNamedTopicHeaps(
        built,
        nowMs = nowMs,
        followedTitles = followedTitles,
        followedTopicCount = followedTopicCount,
    )
}

internal fun sliceVisibleTopicHeaps(
    heaps: List<HomeTopicVisibleHeap>,
    keep: (FeedItem) -> Boolean,
    hasCover: (FeedItem) -> Boolean = { it.hasHeapCover() },
    nowMs: Long = System.currentTimeMillis(),
    followedTitles: Set<String> = emptySet(),
    followedTopicCount: Int = followedTitles.size,
    preserveRecordOrder: Boolean = false,
): List<HomeTopicVisibleHeap> {
    val rebuilt = heaps.mapNotNull { heap ->
        val kept = heap.articles.filter { keep(it.item) }
        val droppedArticleKeys = if (heap.isAnomaly && kept.size != heap.articles.size) {
            heap.articles.mapNotNull { article ->
                if (keep(article.item)) null
                else com.xmankevin.lightspot.data.insight.anomaly.evidenceLinkKey(article.item.link)
                    .takeIf { it.isNotEmpty() }
            }.toSet()
        } else {
            emptySet()
        }
        val (evidence, timeline) = com.xmankevin.lightspot.data.insight.anomaly.dropFilteredOutArticleEvidence(
            heap.anomalyEvidence,
            heap.anomalyTimeline,
            droppedArticleKeys,
        )
        assembleHeap(
            heapId = heap.heapId,
            title = heap.title,
            articles = kept,
            isUncategorized = heap.isUncategorized,
            hasCover = hasCover,
            nowMs = nowMs,
        )?.copy(
            isAnomaly = heap.isAnomaly,
            anomalySignature = heap.anomalySignature,
            anomalyRead = heap.anomalyRead,
            anomalyKind = heap.anomalyKind,
            anomalyEvidence = evidence,
            anomalyTimeline = timeline,
        ) ?: heap.takeIf { it.isAnomaly && kept.isEmpty() && heap.articles.isEmpty() }
    }
    if (preserveRecordOrder) return rebuilt
    val anomalies = rebuilt.filter { it.isAnomaly }
    val named = sortNamedTopicHeaps(
        rebuilt.filterNot { it.isAnomaly },
        nowMs = nowMs,
        followedTitles = followedTitles,
        followedTopicCount = followedTopicCount,
    )
    return anomalies + named
}
