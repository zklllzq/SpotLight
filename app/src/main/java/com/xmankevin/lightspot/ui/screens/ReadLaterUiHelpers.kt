package com.xmankevin.lightspot.ui.screens

import android.util.Log
import com.xmankevin.lightspot.data.insight.profile.AiUserProfileConsumer
import com.xmankevin.lightspot.data.insight.profile.FollowMatchSlice
import com.xmankevin.lightspot.data.insight.triage.InboxTriageBucketsResult
import com.xmankevin.lightspot.data.insight.store.ReadLaterEntry
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.ReadLaterDataStore
import com.xmankevin.lightspot.util.time.parsePubDateForLabelWithFallback
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.first

private val fallbackPubDateFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)

/**
 * 合并同一 link 的两份 [FeedItem] 的封面相关字段（与首页 [com.xmankevin.lightspot.ui.business.feed.FeedCard] 使用同源 URL 以共用 Coil 缓存）。
 */
fun mergeFeedCoverFields(a: FeedItem, b: FeedItem): FeedItem {
    require(a.link == b.link) { "mergeFeedCoverFields: link mismatch" }
    return a.copy(
        imageUrl = a.imageUrl?.takeIf { it.isNotBlank() } ?: b.imageUrl?.takeIf { it.isNotBlank() } ?: a.imageUrl,
        imageUrls = when {
            a.imageUrls.isNotEmpty() -> a.imageUrls
            b.imageUrls.isNotEmpty() -> b.imageUrls
            else -> emptyList()
        },
        sourceUrl = a.sourceUrl?.takeIf { it.isNotBlank() } ?: b.sourceUrl?.takeIf { it.isNotBlank() },
    )
}

/** [FeedRepository.cachedItemsFlow] 与首页内存 [FeedState.items] 可能各有一份同 link 数据时，合并后再交给 [readLaterEntryToFeedItem]。 */
fun mergeFeedSourcesForCover(cached: FeedItem?, home: FeedItem?): FeedItem? {
    return when {
        cached != null && home != null -> mergeFeedCoverFields(cached, home)
        cached != null -> cached
        home != null -> home
        else -> null
    }
}

/**
 * 将稍后读条目转为首页同构 [FeedItem]；无 [ReadLaterEntry.pubDate] 时用 [ReadLaterEntry.addedAt] 格式化。
 *
 * 若传入 [feedFromHomeCache]（与 [FeedRepository.cachedItemsFlow] / 首页资讯同源），且 link 一致，则
 * **封面相关字段**与首页 [FeedCard] 使用同一份数据：[imageUrl]、[imageUrls]、[sourceUrl]，以便 Coil 命中同一缓存键。
 */
fun readLaterEntryToFeedItem(entry: ReadLaterEntry, feedFromHomeCache: FeedItem? = null): FeedItem {
    val pub = entry.pubDate.ifBlank { fallbackPubDateFormat.format(Date(entry.addedAt)) }
    val base = FeedItem(
        title = entry.title,
        link = entry.link,
        description = entry.summary,
        pubDate = pub,
        source = entry.source,
        imageUrl = entry.imageUrl,
    )
    val c = feedFromHomeCache ?: return base
    if (c.link != entry.link) return base
    val mergedImageUrl = c.imageUrl?.takeIf { it.isNotBlank() } ?: base.imageUrl
    val mergedImageUrls = if (c.imageUrls.isNotEmpty()) c.imageUrls else base.imageUrls
    val mergedSourceUrl = c.sourceUrl?.takeIf { it.isNotBlank() } ?: base.sourceUrl
    val mergedDescriptionHtml = c.descriptionHtml?.takeIf { it.isNotBlank() }
    val mergedDescription = when {
        !mergedDescriptionHtml.isNullOrBlank() && c.description.length > entry.summary.length -> c.description
        c.description.length > entry.summary.length -> c.description
        else -> base.description
    }
    return base.copy(
        imageUrl = mergedImageUrl,
        imageUrls = mergedImageUrls,
        sourceUrl = mergedSourceUrl,
        descriptionHtml = mergedDescriptionHtml,
        description = mergedDescription,
    )
}

/**
 * 稍后阅读切分类时：只有列表停在起点，才把新一批钉回 index 0。
 * 未上滑时 Lazy 会跟上一张卡的 key 走，回到「全部」会像已经上滑；
 * 已经上滑时禁止借机回顶。
 */
internal fun shouldRebindLazyListStartToIndexZero(
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffset: Int,
): Boolean = firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset == 0

/** 稍后阅读排序键：资讯实际发布时间（无 [ReadLaterEntry.pubDate] 时回退 [ReadLaterEntry.addedAt]）。 */
fun readLaterEntryPubDateSortKey(
    entry: ReadLaterEntry,
    anchorNowMs: Long = System.currentTimeMillis(),
): Long {
    if (entry.pubDate.isNotBlank()) {
        return parsePubDateForLabelWithFallback(entry.pubDate, anchorNowMs)
    }
    return entry.addedAt
}

/** 发布时间新→旧、同时间按 link。每条只解析一次发布时间：比较器里逐次解析会让同一日期在一次排序中被反复解析。 */
internal fun sortReadLaterEntriesByPubDateDesc(
    entries: List<ReadLaterEntry>,
    anchorNowMs: Long = System.currentTimeMillis(),
): List<ReadLaterEntry> {
    if (entries.size <= 1) return entries
    return entries.map { it to readLaterEntryPubDateSortKey(it, anchorNowMs) }
        .sortedWith(compareByDescending<Pair<ReadLaterEntry, Long>> { it.second }.thenBy { it.first.link })
        .map { it.first }
}

/**
 * 尚未纳入 AI 整理顺序、或自上次整理后新增的稍后阅读条目（供分流增量整理使用）。
 */
fun entriesNeedingReadLaterOrganize(
    activeEntries: List<ReadLaterEntry>,
    orderedLinks: List<String>,
    lastOrganizeAt: Long,
): List<ReadLaterEntry> {
    val active = activeEntries.filter { !it.archived }
    if (active.isEmpty()) return emptyList()
    val orderedSet = orderedLinks.toSet()
    return active.filter { e ->
        e.link !in orderedSet || e.addedAt > lastOrganizeAt
    }
}

/**
 * 将本轮 AI 给出的「待整理子集」顺序合并进既有 [existingOrderedLinks]（稳定条目保持相对顺序）。
 */
fun mergeReadLaterOrganizeLinks(
    existingOrderedLinks: List<String>,
    activeByLink: Map<String, ReadLaterEntry>,
    pendingAiOrderedLinks: List<String>,
    anchorNowMs: Long = System.currentTimeMillis(),
): List<String> {
    val activeLinks = activeByLink.keys
    val pendingSet = pendingAiOrderedLinks.filter { it in activeLinks }.toSet()
    val stableLinks = existingOrderedLinks.filter { it in activeLinks && it !in pendingSet }
    val stableEntries = stableLinks.mapNotNull { activeByLink[it] }.toMutableList()
    val pendingEntries = pendingAiOrderedLinks
        .filter { it in activeLinks }
        .mapNotNull { activeByLink[it] }
    if (pendingEntries.isNotEmpty()) {
        val firstPending = pendingEntries.first()
        val firstKey = readLaterEntryPubDateSortKey(firstPending, anchorNowMs)
        val insertIdx = stableEntries.indexOfFirst {
            readLaterEntryPubDateSortKey(it, anchorNowMs) < firstKey
        }.let { if (it == -1) stableEntries.size else it }
        stableEntries.addAll(insertIdx, pendingEntries)
    }
    val inResult = stableEntries.map { it.link }.toMutableSet()
    val orphans = sortReadLaterEntriesByPubDateDesc(
        activeByLink.values.filter { it.link !in inResult },
        anchorNowMs,
    )
    for (orphan in orphans) {
        val key = readLaterEntryPubDateSortKey(orphan, anchorNowMs)
        val idx = stableEntries.indexOfFirst {
            readLaterEntryPubDateSortKey(it, anchorNowMs) < key
        }.let { if (it == -1) stableEntries.size else it }
        stableEntries.add(idx, orphan)
        inResult.add(orphan.link)
    }
    return stableEntries.map { it.link }
}

/**
 * 稍后阅读列表展示顺序：有 AI 整理结果时按 [orderedLinks] 生效；未覆盖条目按发布时间插入。
 * 无整理结果时仅按资讯发布时间新→旧。
 */
fun applyReadLaterDisplayOrder(
    activeEntries: List<ReadLaterEntry>,
    orderedLinks: List<String> = emptyList(),
    anchorNowMs: Long = System.currentTimeMillis(),
): List<ReadLaterEntry> {
    if (activeEntries.isEmpty()) return emptyList()
    val nonArchived = activeEntries.filter { !it.archived }
    if (nonArchived.isEmpty()) return emptyList()
    val byLink = nonArchived.associateBy { it.link }
    if (orderedLinks.isEmpty()) {
        return sortReadLaterEntriesByPubDateDesc(nonArchived, anchorNowMs)
    }
    val ordered = orderedLinks
        .filter { it in byLink }
        .mapNotNull { byLink[it] }
    val inOrder = ordered.map { it.link }.toSet()
    val pending = sortReadLaterEntriesByPubDateDesc(nonArchived.filter { it.link !in inOrder }, anchorNowMs)
    val result = ordered.toMutableList()
    for (entry in pending) {
        val key = readLaterEntryPubDateSortKey(entry, anchorNowMs)
        val idx = result.indexOfFirst { readLaterEntryPubDateSortKey(it, anchorNowMs) < key }
            .let { if (it == -1) result.size else it }
        result.add(idx, entry)
    }
    return result
}

/**
 * AI 分流「稍后阅读」合并列表排序键：优先存储条目的发布时间，否则 [FeedItem.pubDate]。
 */
internal fun readLaterMergedFeedItemSortKey(
    item: FeedItem,
    readLaterEntries: Map<String, ReadLaterEntry>,
    anchorNowMs: Long,
): Long {
    val e = readLaterEntries[item.link]
    return if (e != null) {
        readLaterEntryPubDateSortKey(e, anchorNowMs)
    } else {
        parsePubDateForLabelWithFallback(item.pubDate, anchorNowMs)
    }
}

/**
 * 当前处于「稍后阅读」存储中的 link（非归档、且 [ReadLaterEntry.bucket] 为稍后阅读口径）。
 *
 * AI 分流卡片上「现在读」「可跳过」列表必须排除这些 link：文章页加入稍后阅读时会 [com.xmankevin.lightspot.data.prefs.ReadLinksDataStore.removeRead]，
 * 条目会重新通过「近 24h 未读」过滤，但内存中的分流桶仍可能将其留在 NOW/SKIP，否则会与「稍后阅读」分组重复展示。
 */
fun activeReadLaterBucketLinks(readLaterEntries: Map<String, ReadLaterEntry>): Set<String> {
    val kLater = InboxTriageBucketsResult.BUCKET_LATER
    return readLaterEntries.values.asSequence()
        .filter { !it.archived }
        .filter { e ->
            val b = e.bucket.trim()
            b == kLater || b == "稍后读"
        }
        .map { it.link }
        .toSet()
}

/**
 * 从 AI 分流合并桶构建 link → 桶（NOW 优先于 LATER、再 SKIP，避免同一 link 多桶时歧义）。
 */
internal fun inboxMergedBucketsLinkToBucket(
    mergedBuckets: Map<String, List<FeedItem>>,
): Map<String, String> {
    val m = linkedMapOf<String, String>()
    val order = listOf(
        InboxTriageBucketsResult.BUCKET_NOW,
        InboxTriageBucketsResult.BUCKET_LATER,
        InboxTriageBucketsResult.BUCKET_SKIP,
    )
    for (bucket in order) {
        for (it in mergedBuckets[bucket].orEmpty()) {
            if (it.link !in m) m[it.link] = bucket
        }
    }
    return m
}

/**
 * 当稍后阅读中的每条资讯均已在 [mergedBuckets] 中出现时，用分流结果（NOW > LATER > SKIP，同桶内按发布时间新到旧）推导阅读顺序。
 * 首页云端分流不再同次输出 `READLATER_ORDER`；端侧仍可能带模型顺序。无模型顺序时用本函数按桶推导。
 * 若任一条 link 不在桶中则返回 null。
 */
fun deriveReadLaterOrderFromInboxBuckets(
    readLaterItems: List<FeedItem>,
    mergedBuckets: Map<String, List<FeedItem>>,
): List<FeedItem>? {
    if (readLaterItems.isEmpty()) return emptyList()
    val linkToBucket = inboxMergedBucketsLinkToBucket(mergedBuckets)
    val rank = mapOf(
        InboxTriageBucketsResult.BUCKET_NOW to 0,
        InboxTriageBucketsResult.BUCKET_LATER to 1,
        InboxTriageBucketsResult.BUCKET_SKIP to 2,
    )
    for (item in readLaterItems) {
        if (item.link !in linkToBucket) return null
    }
    // 每条只解析一次发布时间；同一时刻作解析失败的回退锚点，比较结果自洽。
    val anchorNowMs = System.currentTimeMillis()
    return readLaterItems.map { it to parsePubDateForLabelWithFallback(it.pubDate, anchorNowMs) }
        .sortedWith(
            compareBy<Pair<FeedItem, Long>> { rank[linkToBucket[it.first.link]] ?: 99 }
                .thenByDescending { it.second }
                .thenBy { it.first.link },
        )
        .map { it.first }
}

/**
 * 按「关注主题」设置中的主题/标签名与标题+摘要的**轻量字面匹配**分组。
 * 筛选项文案为命中的主题名或标签原文；无匹配进「未匹配」。
 */
fun groupReadLaterByFollowMatch(
    entries: List<ReadLaterEntry>,
    slice: FollowMatchSlice,
    groupKeyOf: (ReadLaterEntry) -> String = { readLaterFollowGroupKey(it, slice) },
): List<Pair<String, List<ReadLaterEntry>>> {
    if (entries.isEmpty()) return emptyList()
    val groups = linkedMapOf<String, MutableList<ReadLaterEntry>>()
    for (e in entries) {
        groups.getOrPut(groupKeyOf(e)) { mutableListOf() }.add(e)
    }
    return groups.map { it.key to it.value.toList() }
}

/** 单条稍后阅读的分组键：命中的首个关注主题，其次首个标签，否则「未匹配」。 */
internal fun readLaterFollowGroupKey(entry: ReadLaterEntry, slice: FollowMatchSlice): String {
    val (topics, tags) = AiUserProfileConsumer.matchedFollowSignals(readLaterEntryToFeedItem(entry), slice)
    return when {
        topics.isNotEmpty() -> topics.first()
        tags.isNotEmpty() -> tags.first()
        else -> "未匹配"
    }
}

/**
 * 同一份关注切片下的逐条分组键缓存：列表刷新 / 分流插入新条目时只为新条目或内容变化的条目做字面匹配。
 * 只在组合线程使用；关注切片变化时由调用方换新实例。
 */
internal class ReadLaterFollowGroupCache(private val slice: FollowMatchSlice) {
    private val keyByEntry = HashMap<ReadLaterEntry, String>()

    fun group(entries: List<ReadLaterEntry>): List<Pair<String, List<ReadLaterEntry>>> {
        keyByEntry.keys.retainAll(entries.toHashSet())
        return groupReadLaterByFollowMatch(entries, slice) { entry ->
            keyByEntry.getOrPut(entry) { readLaterFollowGroupKey(entry, slice) }
        }
    }
}

private const val ReadLaterOrganizeLogTag = "ReadLaterOrganize"

/**
 * 将本轮 AI 分流「稍后阅读」分组写入 [ReadLaterDataStore]，
 * 与设置页「稍后阅读」列表同源。
 * 已归档条目不覆盖；已存在非归档条目保留 [ReadLaterEntry.addedAt] 并更新摘要与标签。
 */
internal suspend fun syncInboxTriageLaterToReadLaterStore(
    store: ReadLaterDataStore,
    laterItems: List<FeedItem>,
) {
    if (laterItems.isEmpty()) return
    val existingAll = store.getAll()
    for (item in laterItems) {
        val prev = existingAll[item.link]
        if (prev?.archived == true) continue
        val tags = listOf(InboxTriageBucketsResult.BUCKET_LATER)
        val summary = item.description.trim().take(500)
        store.addOrUpdate(
            ReadLaterEntry(
                link = item.link,
                title = item.title,
                source = item.source,
                addedAt = prev?.addedAt ?: System.currentTimeMillis(),
                organizedAt = prev?.organizedAt ?: 0L,
                bucket = InboxTriageBucketsResult.BUCKET_LATER,
                summary = summary,
                tags = tags,
                archived = false,
                pubDate = item.pubDate,
                imageUrl = item.imageUrl,
                origin = "ai_triage",
            )
        )
    }
}

/** 首页分流当轮稍后阅读整理上下文（增量：仅 [pendingEntries] 参与模型推理）。 */
internal data class ReadLaterOrganizeRunContext(
    val orderedLinks: List<String>,
    val pendingEntries: List<ReadLaterEntry>,
    val readLaterForUnified: List<FeedItem>,
)

internal suspend fun buildReadLaterOrganizeRunContext(
    store: ReadLaterDataStore,
): ReadLaterOrganizeRunContext {
    val all = store.getAll()
    val orderedLinks = store.orderedLinksFlow.first()
    val lastOrganizeAt = store.lastOrganizeAtFlow.first()
    val active = all.values.filter { !it.archived }
    val pendingEntries = entriesNeedingReadLaterOrganize(active, orderedLinks, lastOrganizeAt)
    val readLaterForUnified = when {
        pendingEntries.size < 2 -> emptyList()
        else -> sortReadLaterEntriesByPubDateDesc(pendingEntries)
            .map { readLaterEntryToFeedItem(it) }
    }
    return ReadLaterOrganizeRunContext(
        orderedLinks = orderedLinks,
        pendingEntries = pendingEntries,
        readLaterForUnified = readLaterForUnified,
    )
}

private suspend fun applyMergedReadLaterOrganizeResult(
    store: ReadLaterDataStore,
    existingOrderedLinks: List<String>,
    pendingAiOrderedLinks: List<String>,
    linksOrganizedThisRun: Set<String>,
) {
    val all = store.getAll()
    val activeByLink = all.filterValues { !it.archived }
    val merged = mergeReadLaterOrganizeLinks(
        existingOrderedLinks = existingOrderedLinks,
        activeByLink = activeByLink,
        pendingAiOrderedLinks = pendingAiOrderedLinks,
    )
    store.applyOrganizeResult(
        merged,
        System.currentTimeMillis(),
        linksOrganizedThisRun = linksOrganizedThisRun,
    )
}

internal suspend fun applyReadLaterOrganizeAfterInboxTriage(
    store: ReadLaterDataStore,
    triageResult: InboxTriageBucketsResult?,
    mergedBuckets: Map<String, List<FeedItem>>,
) {
    val context = buildReadLaterOrganizeRunContext(store)
    val pending = context.pendingEntries
    if (pending.isEmpty()) return
    val pendingLinks = pending.map { it.link }.toSet()

    val unifiedOrder = triageResult?.readLaterOrderFromSameRun
    if (!unifiedOrder.isNullOrEmpty()) {
        val orderLinks = unifiedOrder.map { it.link }.filter { it in pendingLinks }
        if (orderLinks.isNotEmpty()) {
            applyMergedReadLaterOrganizeResult(
                store = store,
                existingOrderedLinks = context.orderedLinks,
                pendingAiOrderedLinks = orderLinks,
                linksOrganizedThisRun = orderLinks.toSet(),
            )
            return
        }
    }

    if (pending.size == 1) {
        applyMergedReadLaterOrganizeResult(
            store = store,
            existingOrderedLinks = context.orderedLinks,
            pendingAiOrderedLinks = listOf(pending.single().link),
            linksOrganizedThisRun = pendingLinks,
        )
        return
    }

    runReadLaterOrganizeAfterInboxTriage(
        store = store,
        mergedBuckets = mergedBuckets,
        pendingEntries = pending,
        existingOrderedLinks = context.orderedLinks,
    )
}

/**
 * 分流已跑完且未带「同次」稍后阅读顺序时的兜底：仅对**待整理**条目用分流桶推导或发布时间排序，**不再**调用模型。
 */
internal suspend fun runReadLaterOrganizeAfterInboxTriage(
    store: ReadLaterDataStore,
    mergedBuckets: Map<String, List<FeedItem>>,
    pendingEntries: List<ReadLaterEntry>,
    existingOrderedLinks: List<String>,
) {
    try {
        if (pendingEntries.isEmpty()) return
        val all = store.getAll()
        val activeByLink = all.filterValues { !it.archived }
        val pendingLinks = pendingEntries.map { it.link }
        val pendingFeedItems = pendingEntries.map { readLaterEntryToFeedItem(it) }
        val derivedPending = deriveReadLaterOrderFromInboxBuckets(pendingFeedItems, mergedBuckets)
        val pendingOrderedLinks = when {
            derivedPending != null -> derivedPending.map { it.link }
            pendingEntries.size == 1 -> pendingLinks
            else -> sortReadLaterEntriesByPubDateDesc(pendingEntries).map { it.link }
        }
        val mergedLinks = mergeReadLaterOrganizeLinks(
            existingOrderedLinks = existingOrderedLinks,
            activeByLink = activeByLink,
            pendingAiOrderedLinks = pendingOrderedLinks,
        )
        if (mergedLinks.isEmpty()) return
        store.applyOrganizeResult(
            mergedLinks,
            System.currentTimeMillis(),
            linksOrganizedThisRun = pendingLinks.toSet(),
        )
    } catch (e: Exception) {
        Log.e(ReadLaterOrganizeLogTag, "runReadLaterOrganizeAfterInboxTriage failed", e)
    }
}
