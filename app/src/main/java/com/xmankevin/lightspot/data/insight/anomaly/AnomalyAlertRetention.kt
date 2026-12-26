package com.xmankevin.lightspot.data.insight.anomaly
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.util.time.parsePubDateForLabel
/**
 * 异常组挂载：增量分流不得整表清空；已读只下被点的那一组；
 * 24 小时按该组证据里最新一篇资讯时间算，到期只下这一组。
 * 手动全量重跑 [replaceAll] 时只留本轮新组，上一轮异常组全部撤掉。
 */
internal fun mergeInboxTriageAnomalyAlerts(
    previous: List<AnomalyAlert>,
    incoming: List<AnomalyAlert>,
    feedItems: List<FeedItem>,
    readSignatures: Set<String>,
    nowMs: Long,
    replaceAll: Boolean = false,
): List<AnomalyAlert> {
    val feedByLink = feedItemsByLink(feedItems)
    val bySig = LinkedHashMap<String, AnomalyAlert>()
    // 增量先留还没过期、没点已读的旧组。全量重跑不留旧组。本批新组接在后面。
    if (!replaceAll) {
        for (alert in previous) {
            if (!shouldKeepAnomalyAlert(alert, feedByLink, readSignatures, nowMs)) continue
            bySig[alert.signature] = alert
        }
    }
    for (alert in incoming) {
        if (!shouldKeepAnomalyAlert(alert, feedByLink, readSignatures, nowMs)) continue
        val key = if (bySig.containsKey(alert.signature)) alert.signature else sameEvidenceSignature(bySig, alert)
        val existing = key?.let(bySig::get)
        if (key == null || existing == null) {
            bySig[alert.signature] = alert
        } else {
            bySig[key] = unionAnomalyEvidence(alert, existing)
        }
    }
    return bySig.values.toList()
}

/**
 * 同类型、证据资讯完全相同的就是同一组。组名抽法改进后身份值会变，
 * 这里按证据认回旧组，保住旧组的联网证据和身份，不在列表里出现两组。
 */
private fun sameEvidenceSignature(bySig: Map<String, AnomalyAlert>, alert: AnomalyAlert): String? {
    val links = alert.evidenceLinks.filter { it.isNotBlank() }.toSet()
    if (links.isEmpty()) return null
    return bySig.entries.firstOrNull { (_, kept) ->
        kept.kind == alert.kind && kept.evidenceLinks.filter { it.isNotBlank() }.toSet() == links
    }?.key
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
    if (AnomalyAlertText.topicOf(alert) == null) return false
    if (signature in readSignatures) return false
    if (!reversalAlertStillMatchesEvidence(alert, feedByLink)) return false
    return !isAnomalyAlertStaleByNewestArticle(alert, feedByLink, nowMs)
}

/**
 * 反转组必须还能从组内标题抽出同一件事。
 * 早报里另一条新闻带了「否认」，不能继续挂在年终奖这种无关主题上。
 */
internal fun reversalAlertStillMatchesEvidence(
    alert: AnomalyAlert,
    feedByLink: Map<String, FeedItem>,
): Boolean {
    if (alert.kind != AnomalyAlert.Kind.REVERSAL) return true
    val titles = alert.evidenceLinks.mapNotNull { link ->
        feedByLink[link]?.title?.trim()?.takeIf { it.isNotEmpty() }
            ?: feedByLink.entries.firstOrNull { evidenceLinkKey(it.key) == evidenceLinkKey(link) }
                ?.value?.title?.trim()?.takeIf { it.isNotEmpty() }
    }
    if (titles.isEmpty()) return true
    val matters = titles.mapNotNull(AnomalyReversalTitlePolicy::matterOf)
    if (matters.isEmpty()) return false
    val seed = alert.seed.trim()
    if (seed.isEmpty()) return true
    return matters.any { matter ->
        AnomalyReversalTitlePolicy.sameClaim(matter, seed) ||
            matter.contains(seed) ||
            seed.contains(matter)
    }
}

private fun unionAnomalyEvidence(incoming: AnomalyAlert, previous: AnomalyAlert): AnomalyAlert {
    // 旧组落盘时还没有原话，认回来时补上，忽略才能按原话记。
    val kept = if (previous.seed.isBlank()) previous.copy(seed = incoming.seed) else previous
    val links = LinkedHashSet<String>(kept.evidenceLinks.size + incoming.evidenceLinks.size)
    for (link in kept.evidenceLinks) {
        if (link.isNotBlank()) links.add(link)
    }
    var added = false
    for (link in incoming.evidenceLinks) {
        if (link.isBlank()) continue
        if (links.add(link)) added = true
    }
    if (!added) return kept.reopenEmptyEvidenceSearch(incoming.searchQuery)
    return kept.copy(
        evidenceLinks = links.toList(),
        searchQuery = incoming.searchQuery.ifBlank { kept.searchQuery },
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
