package com.xmankevin.lightspot.data.insight.anomaly
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.util.time.parsePubDateForLabel
/**
 * 异常组挂载：增量分流不得整表清空；已读只下被点的那一组；
 * 24 小时按该组证据里最新一篇资讯时间算，到期只下这一组。
 */
internal fun mergeInboxTriageAnomalyAlerts(
    previous: List<AnomalyAlert>,
    incoming: List<AnomalyAlert>,
    feedItems: List<FeedItem>,
    readSignatures: Set<String>,
    nowMs: Long,
    maxAlerts: Int = AnomalyAlertConstraints.MAX_ALERTS,
): List<AnomalyAlert> {
    val feedByLink = feedItemsByLink(feedItems)
    val bySig = LinkedHashMap<String, AnomalyAlert>()
    // 先留还没过期、没点已读的旧组。本批新组接在后面，不得把别的源上的反转/辟谣组挤掉。
    for (alert in previous) {
        if (!shouldKeepAnomalyAlert(alert, feedByLink, readSignatures, nowMs)) continue
        bySig[alert.signature] = alert
    }
    var added = 0
    for (alert in incoming) {
        if (!shouldKeepAnomalyAlert(alert, feedByLink, readSignatures, nowMs)) continue
        val existing = bySig[alert.signature]
        if (existing == null) {
            if (added >= maxAlerts) continue
            added += 1
            bySig[alert.signature] = alert
        } else {
            bySig[alert.signature] = unionAnomalyEvidence(alert, existing)
        }
    }
    return bySig.values.toList()
}

internal fun liveAnomalyAlerts(
    alerts: List<AnomalyAlert>,
    feedItems: List<FeedItem>,
    readSignatures: Set<String>,
    nowMs: Long,
): List<AnomalyAlert> {
    val feedByLink = feedItemsByLink(feedItems)
    return alerts.filter { shouldKeepAnomalyAlert(it, feedByLink, readSignatures, nowMs) }
}

internal fun isAnomalyAlertStaleByNewestArticle(
    alert: AnomalyAlert,
    feedByLink: Map<String, FeedItem>,
    nowMs: Long,
): Boolean {
    val newestMs = newestAnomalyEvidenceMs(alert, feedByLink)
    if (newestMs <= 0L) return false
    return nowMs - newestMs >= AnomalyAlertConstraints.VISIBLE_TTL_MS
}

internal fun newestAnomalyEvidenceMs(
    alert: AnomalyAlert,
    feedByLink: Map<String, FeedItem>,
): Long {
    var newest = 0L
    for (link in alert.evidenceLinks) {
        if (link.isBlank()) continue
        val item = feedByLink[link] ?: continue
        val ms = parsePubDateForLabel(item.pubDate)
        if (ms > newest) newest = ms
    }
    return newest
}

private fun shouldKeepAnomalyAlert(
    alert: AnomalyAlert,
    feedByLink: Map<String, FeedItem>,
    readSignatures: Set<String>,
    nowMs: Long,
): Boolean {
    val signature = alert.signature.trim()
    if (signature.isEmpty()) return false
    if (alert.kind == AnomalyAlert.Kind.BREAKING) return false
    if (alert.kind == AnomalyAlert.Kind.SURGE) {
        val topic = AnomalyAlertText.extractedSurgeTopic(alert.text)
        if (topic != null && !SurgeTopicTokenPolicy.isTopicToken(topic)) return false
    }
    if (signature in readSignatures) return false
    return !isAnomalyAlertStaleByNewestArticle(alert, feedByLink, nowMs)
}

private fun unionAnomalyEvidence(incoming: AnomalyAlert, previous: AnomalyAlert): AnomalyAlert {
    val links = LinkedHashSet<String>(previous.evidenceLinks.size + incoming.evidenceLinks.size)
    for (link in previous.evidenceLinks) {
        if (link.isNotBlank()) links.add(link)
    }
    var added = false
    for (link in incoming.evidenceLinks) {
        if (link.isBlank()) continue
        if (links.add(link)) added = true
    }
    if (!added) return previous.reopenEmptyEvidenceSearch(incoming.searchQuery)
    return previous.copy(
        evidenceLinks = links.toList(),
        searchQuery = incoming.searchQuery.ifBlank { previous.searchQuery },
        enrichState = AnomalyAlert.EnrichState.PENDING,
    )
}

/**
 * 空链重搜前按证据资讯的标题重算检索词。
 * 已落盘的短词（如只剩「被严重误读了」）不再原样再搜一遍。
 */
internal fun AnomalyAlert.withFreshSearchQuery(items: List<FeedItem>): AnomalyAlert {
    if (!needsEvidenceSearch() || items.isEmpty() || evidenceLinks.isEmpty()) return this
    val byLink = HashMap<String, FeedItem>(items.size)
    val byKey = HashMap<String, FeedItem>(items.size)
    for (item in items) {
        if (item.link.isBlank()) continue
        byLink.putIfAbsent(item.link, item)
        val key = evidenceLinkKey(item.link)
        if (key.isNotEmpty()) byKey.putIfAbsent(key, item)
    }
    val titles = ArrayList<String>(evidenceLinks.size)
    for (link in evidenceLinks) {
        val item = byLink[link] ?: byKey[evidenceLinkKey(link)] ?: continue
        val title = item.title.trim()
        if (title.isNotEmpty()) titles.add(title)
    }
    if (titles.isEmpty()) return this
    val query = AnomalySearchQueryPolicy.fromEvidenceTitles(titles)
    if (query.isBlank() || query == searchQuery) return this
    return copy(searchQuery = query)
}

/** 还没有证据和时间轴、上次又没搜成的，下一轮分流重新搜。已经有链的不重开。 */
internal fun AnomalyAlert.needsEvidenceSearch(): Boolean {
    if (enrichState == AnomalyAlert.EnrichState.PENDING) return true
    val empty = timeline.isNullOrEmpty() && evidenceSources.isNullOrEmpty()
    return empty && (
        enrichState == AnomalyAlert.EnrichState.FAILED ||
            enrichState == AnomalyAlert.EnrichState.DISABLED
        )
}

private fun AnomalyAlert.reopenEmptyEvidenceSearch(incomingQuery: String): AnomalyAlert {
    if (!needsEvidenceSearch() || enrichState == AnomalyAlert.EnrichState.PENDING) return this
    return copy(
        searchQuery = incomingQuery.ifBlank { searchQuery },
        enrichState = AnomalyAlert.EnrichState.PENDING,
    )
}

private fun feedItemsByLink(feedItems: List<FeedItem>): Map<String, FeedItem> {
    val feedByLink = LinkedHashMap<String, FeedItem>(feedItems.size)
    for (item in feedItems) {
        if (item.link.isBlank() || feedByLink.containsKey(item.link)) continue
        feedByLink[item.link] = item
    }
    return feedByLink
}
