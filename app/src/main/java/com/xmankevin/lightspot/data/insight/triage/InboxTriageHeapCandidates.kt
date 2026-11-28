package com.xmankevin.lightspot.data.insight.triage
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord
import com.xmankevin.lightspot.util.time.parsePubDateForLabel
import com.xmankevin.lightspot.util.time.parsePubDateForLabelWithFallback
/** 早于该时间戳的解析结果视为异常纪元，专题排序不当「现在」。与 DateUtils 的 sanity 下限对齐。 */
private const val InboxTriagePubDateSanityMinMs = 946684800000L

internal fun inboxTriageItemPubMs(item: FeedItem, nowMs: Long): Long =
    parsePubDateForLabelWithFallback(item.pubDate, nowMs)

/**
 * 专题目录占名额用的发布时间：解析失败不当成「刚刚」。
 * 资讯仍全量送模型，只是目录封顶时让能解析出日期的新事件排在前面。
 */
internal fun inboxTriageItemPubMsForTopicRank(item: FeedItem): Long {
    val t = parsePubDateForLabel(item.pubDate)
    if (t < InboxTriagePubDateSanityMinMs) return 0L
    return t
}

/**
 * 堆分流**展示**候选：当前首页资讯全集（按发布时间新到旧）。
 * 不因已读、已分流剔除。送给模型的自动跑用 [buildInboxTriagePendingForLlm]，仍是这批全集里尚未进堆的。
 */
internal fun buildInboxTriageHeapCandidates(
    items: List<FeedItem>,
    nowMs: Long = System.currentTimeMillis(),
): List<FeedItem> {
    if (items.isEmpty()) return emptyList()
    val seen = HashSet<String>()
    val unique = ArrayList<FeedItem>(items.size)
    for (item in items) {
        val link = item.link
        if (link.isBlank() || !seen.add(link)) continue
        unique.add(item)
    }
    val pubMap = buildMap(capacity = unique.size) {
        unique.forEach { put(it.link, parsePubDateForLabelWithFallback(it.pubDate, nowMs)) }
    }
    return unique.sortedByDescending { pubMap[it.link] ?: 0L }
}

/**
 * 自动分流去重键：只看链接集合，与发布时间解析 / 排序无关。
 * 禁止用「当前排序后的 join」当 key，否则 fallback 时间抖动会当成新候选并循环入队。
 */
internal fun inboxTriageCandidateKey(items: List<FeedItem>): String =
    items.mapNotNull { item -> item.link.takeIf { it.isNotBlank() } }
        .toSortedSet()
        .joinToString("\u0001")

internal fun inboxTriageAssignedLinks(records: List<InboxTriageHeapRecord>): Set<String> {
    if (records.isEmpty()) return emptySet()
    val out = HashSet<String>()
    for (record in records) {
        for (member in record.members) {
            val link = member.link
            if (link.isNotBlank()) out.add(link)
        }
    }
    return out
}

/**
 * 送给模型的增量：还没进已有堆、也还没标已分流。
 * 全量重跑（[ignoreAssigned]）把首页全集都送进去，禁止再按发布时间砍范围。
 */
internal fun buildInboxTriagePendingForLlm(
    allCandidates: List<FeedItem>,
    assignedLinks: Set<String>,
    doneLinks: Set<String> = emptySet(),
    ignoreAssigned: Boolean = false,
    nowMs: Long = System.currentTimeMillis(),
): List<FeedItem> {
    if (allCandidates.isEmpty()) return emptyList()
    return when {
        ignoreAssigned -> allCandidates
        assignedLinks.isEmpty() && doneLinks.isEmpty() -> allCandidates
        else -> allCandidates.filter { item ->
            val link = item.link
            link.isNotBlank() && link !in assignedLinks && link !in doneLinks
        }
    }
}
