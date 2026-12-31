package com.xmankevin.lightspot.data.insight.anomaly

import com.xmankevin.lightspot.data.insight.triage.HomeTopicHeapArticle
import com.xmankevin.lightspot.data.insight.triage.HomeTopicVisibleHeap
import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMemberOrderPolicy
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.util.time.epochMillisToRfc822PubDate
import com.xmankevin.lightspot.util.time.formatPubDateDisplay
import com.xmankevin.lightspot.util.time.getDateLabelFromEpoch
import com.xmankevin.lightspot.util.time.parsePubDateForLabel
import java.net.URI
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** 证据链一站。按 [sortMillis] 从新到旧；没有时间的排在最后。 */
data class EvidenceChainNode(
    val whenLabel: String,
    val title: String,
    val site: String,
    val link: String,
    val sortMillis: Long?,
    val dayStartMillis: Long?,
    val emphasizeDot: Boolean,
    val key: String,
    /** 生成落组时对上的本地资讯。空则卡片用链上原文。 */
    val cachedArticleLink: String = "",
    val cachedArticleSource: String = "",
    val cachedArticlePubDate: String = "",
    /** 组内资讯的分流档位。联网来源没有这篇时为空。 */
    val bucket: String = "",
)

/** 异常组里的一篇资讯，和联网证据排进同一条链。 */
internal fun List<HomeTopicHeapArticle>.toEvidenceChainMembers(): List<EvidenceChainMember> =
    map { article ->
        val published = InboxTriageHeapMemberOrderPolicy.pubMsOrZero(article.item.pubDate)
        EvidenceChainMember(
            link = article.item.link,
            title = article.item.title,
            source = article.item.source,
            pubDate = article.item.pubDate,
            sortMillis = published.takeIf { it > 0L },
            bucket = article.bucket,
        )
    }

/** 异常组里的一篇资讯，和联网证据排进同一条链。 */
internal data class EvidenceChainMember(
    val link: String,
    val title: String,
    val source: String,
    val pubDate: String,
    val sortMillis: Long?,
    val bucket: String,
)

internal const val EvidenceChainPreviewCount = 3

internal fun shownEvidenceNodes(
    nodes: List<EvidenceChainNode>,
    expanded: Boolean,
): List<EvidenceChainNode> =
    if (expanded || nodes.size <= EvidenceChainPreviewCount) nodes else nodes.take(EvidenceChainPreviewCount)

/** 证据句本身就是异常组标题（「某某」话题骤增 / 话题递增）时不进证据链。 */
internal fun evidenceRepeatsGroupTitle(title: String, groupTitle: String): Boolean {
    val text = title.trim()
    if (text.isEmpty()) return true
    val group = groupTitle.trim()
    if (group.isNotEmpty() && (text == group || text.startsWith(group))) return true
    return text.endsWith("话题骤增") || text.endsWith("话题递增")
}

/** 异常组标题下有没有证据链这一项。出项、列表动效 key、组标题下标都只认这一处。 */
fun HomeTopicVisibleHeap.showsAnomalyEvidenceChain(): Boolean {
    if (!isAnomaly) return false
    if (articles.isNotEmpty()) return true
    return anomalyTimeline.any { !evidenceRepeatsGroupTitle(it.summary, title) } ||
        anomalyEvidence.any { !evidenceRepeatsGroupTitle(it.title, title) }
}

/**
 * 时间轴和来源的链接对上本地资讯时，把文章链接、来源名、发布时间写回分组。
 * 已经写过的不覆盖。www、末尾斜杠按同一篇处理。
 */
internal fun attachCachedFeedArticles(
    sources: List<AnomalyAlert.EvidenceSource>,
    timeline: List<AnomalyAlert.TimelinePoint>,
    feedItems: List<FeedItem>,
): Pair<List<AnomalyAlert.EvidenceSource>, List<AnomalyAlert.TimelinePoint>> {
    if (feedItems.isEmpty() || (sources.isEmpty() && timeline.isEmpty())) return sources to timeline
    val byKey = HashMap<String, FeedItem>(feedItems.size)
    for (item in feedItems) {
        val key = evidenceLinkKey(item.link)
        if (key.isNotEmpty()) byKey.putIfAbsent(key, item)
    }
    if (byKey.isEmpty()) return sources to timeline
    return sources.map { it.withCachedArticle(byKey) } to timeline.map { it.withCachedArticle(byKey) }
}

private fun AnomalyAlert.EvidenceSource.withCachedArticle(
    byKey: Map<String, FeedItem>,
): AnomalyAlert.EvidenceSource {
    if (cachedArticleLink.isNotBlank()) return this
    val item = byKey[evidenceLinkKey(url)] ?: return this
    return copy(
        cachedArticleLink = item.link,
        cachedArticleSource = item.source,
        cachedArticlePubDate = item.pubDate,
    )
}

private fun AnomalyAlert.TimelinePoint.withCachedArticle(
    byKey: Map<String, FeedItem>,
): AnomalyAlert.TimelinePoint {
    if (cachedArticleLink.isNotBlank()) return this
    val item = byKey[evidenceLinkKey(url)] ?: return this
    return copy(
        cachedArticleLink = item.link,
        cachedArticleSource = item.source,
        cachedArticlePubDate = item.pubDate,
    )
}

/**
 * 筛选时丢掉没对上筛选的组内资讯。没有对上本地资讯的外部链接留下。
 */
internal fun dropFilteredOutArticleEvidence(
    evidence: List<AnomalyAlert.EvidenceSource>,
    timeline: List<AnomalyAlert.TimelinePoint>,
    droppedArticleKeys: Set<String>,
): Pair<List<AnomalyAlert.EvidenceSource>, List<AnomalyAlert.TimelinePoint>> {
    if (droppedArticleKeys.isEmpty()) return evidence to timeline
    fun dropped(url: String, cachedArticleLink: String): Boolean {
        val cachedKey = evidenceLinkKey(cachedArticleLink)
        if (cachedKey.isNotEmpty() && cachedKey in droppedArticleKeys) return true
        val urlKey = evidenceLinkKey(url)
        return urlKey.isNotEmpty() && urlKey in droppedArticleKeys
    }
    return evidence.filterNot { dropped(it.url, it.cachedArticleLink) } to
        timeline.filterNot { dropped(it.url, it.cachedArticleLink) }
}

internal fun evidenceLinkKey(url: String): String {
    val trimmed = url.trim()
    if (trimmed.isEmpty()) return ""
    return runCatching {
        val uri = URI(trimmed)
        val host = uri.host?.removePrefix("www.")?.lowercase().orEmpty()
        val path = uri.path?.trimEnd('/')?.lowercase().orEmpty()
        if (host.isEmpty()) trimmed.lowercase() else host + path
    }.getOrDefault(trimmed.lowercase())
}

/**
 * 时间点和来源合成一条链：从新到旧。
 * 只有排在最前的那一张标 [EvidenceChainNode.emphasizeDot]。
 */
internal fun evidenceChainNodes(
    evidence: List<AnomalyAlert.EvidenceSource>,
    timeline: List<AnomalyAlert.TimelinePoint>,
    nowMillis: Long,
    groupTitle: String = "",
    members: List<EvidenceChainMember> = emptyList(),
): List<EvidenceChainNode> {
    val nodes = ArrayList<EvidenceChainNode>()
    val usedUrls = HashSet<String>()
    timeline.forEach { point ->
        val summary = point.summary.trim()
        if (summary.isEmpty() || evidenceRepeatsGroupTitle(summary, groupTitle)) return@forEach
        val host = point.sourceHost.trim()
        // 有网址时不能借用同站另一篇的本地身份或发布时间。
        val matched = if (point.url.isNotBlank()) {
            evidence.firstOrNull { it.url.trim() == point.url.trim() }
        } else {
            evidence.firstOrNull { it.title.trim() == summary && it.url !in usedUrls } ?: evidence.firstOrNull {
                it.host.equals(host, ignoreCase = true) && it.url.isNotBlank() && it.url !in usedUrls
            }
        }
        val url = point.url.trim().ifBlank { matched?.url?.trim().orEmpty() }
        if (url.isNotEmpty()) usedUrls.add(url)
        val cachedFromPoint = point.cachedArticleLink.isNotBlank()
        val sourceDate = matched?.dateOrRelTime.orEmpty()
        val date = if (sourceDate.isEvidenceTimestamp()) sourceDate else point.dateOrRelTime.ifBlank { sourceDate }
        nodes += draftNode(
            whenLabel = mergeEvidenceDate(extractEvidenceUrlDate(url), date).orEmpty(),
            title = summary,
            site = host.ifBlank { matched?.host?.trim().orEmpty() },
            link = url,
            nowMillis = nowMillis,
            cachedArticleLink = if (cachedFromPoint) point.cachedArticleLink else matched?.cachedArticleLink.orEmpty(),
            cachedArticleSource = if (cachedFromPoint) point.cachedArticleSource else matched?.cachedArticleSource.orEmpty(),
            cachedArticlePubDate = if (cachedFromPoint) point.cachedArticlePubDate else matched?.cachedArticlePubDate.orEmpty(),
        )
    }
    evidence.forEach { source ->
        val title = source.title.trim()
        val url = source.url.trim()
        if (title.isEmpty() || evidenceRepeatsGroupTitle(title, groupTitle) || url in usedUrls) return@forEach
        if (nodes.any { it.title == title }) return@forEach
        if (url.isNotEmpty()) usedUrls.add(url)
        nodes += draftNode(
            whenLabel = mergeEvidenceDate(extractEvidenceUrlDate(url), source.dateOrRelTime).orEmpty(),
            title = title,
            site = source.host.trim(),
            link = url,
            nowMillis = nowMillis,
            cachedArticleLink = source.cachedArticleLink,
            cachedArticleSource = source.cachedArticleSource,
            cachedArticlePubDate = source.cachedArticlePubDate,
        )
    }
    attachMembers(nodes, members, groupTitle, nowMillis)
    nodes.sortWith(
        compareByDescending<EvidenceChainNode> { it.sortMillis ?: Long.MIN_VALUE }
            .thenBy { it.key },
    )
    val unique = ArrayList<EvidenceChainNode>(nodes.size)
    val seenKeys = HashSet<String>(nodes.size)
    for (node in nodes) {
        if (seenKeys.add(node.key)) unique.add(node)
    }
    return unique.mapIndexed { index, node ->
        node.copy(emphasizeDot = index == 0)
    }
}

private fun attachMembers(
    nodes: ArrayList<EvidenceChainNode>,
    members: List<EvidenceChainMember>,
    groupTitle: String,
    nowMillis: Long,
) {
    if (members.isEmpty()) return
    val memberByKey = LinkedHashMap<String, EvidenceChainMember>(members.size)
    for (member in members) {
        val key = evidenceLinkKey(member.link)
        if (key.isNotEmpty()) memberByKey.putIfAbsent(key, member)
    }
    if (memberByKey.isEmpty()) return
    val used = HashSet<String>()
    for (index in nodes.indices) {
        val node = nodes[index]
        val key = evidenceLinkKey(node.cachedArticleLink.ifBlank { node.link })
        val member = memberByKey[key] ?: continue
        used.add(key)
        val sort = member.sortMillis ?: node.sortMillis
        nodes[index] = node.copy(
            whenLabel = member.pubDate.ifBlank { node.whenLabel },
            title = member.title.ifBlank { node.title },
            site = member.source.ifBlank { node.site },
            link = member.link.ifBlank { node.link },
            sortMillis = sort,
            dayStartMillis = sort?.let(::evidenceDayStartMillis),
            cachedArticleLink = member.link,
            cachedArticleSource = member.source.ifBlank { node.cachedArticleSource },
            cachedArticlePubDate = member.pubDate.ifBlank { node.cachedArticlePubDate },
            bucket = member.bucket,
            key = member.link.ifBlank { node.key },
        )
    }
    for ((key, member) in memberByKey) {
        if (key in used) continue
        val title = member.title.trim()
        if (title.isEmpty() || evidenceRepeatsGroupTitle(title, groupTitle)) continue
        nodes += draftNode(
            whenLabel = member.pubDate,
            title = title,
            site = member.source,
            link = member.link,
            nowMillis = nowMillis,
            cachedArticleLink = member.link,
            cachedArticleSource = member.source,
            cachedArticlePubDate = member.pubDate,
            bucket = member.bucket,
            sortMillisOverride = member.sortMillis,
        )
    }
}

private fun draftNode(
    whenLabel: String,
    title: String,
    site: String,
    link: String,
    nowMillis: Long,
    cachedArticleLink: String = "",
    cachedArticleSource: String = "",
    cachedArticlePubDate: String = "",
    bucket: String = "",
    sortMillisOverride: Long? = null,
): EvidenceChainNode {
    val resolvedWhen = when {
        cachedArticlePubDate.isNotBlank() -> cachedArticlePubDate
        whenLabel.isNotBlank() -> whenLabel
        else -> extractEvidenceUrlDate(link).orEmpty()
    }
    val sortMillis = sortMillisOverride
        ?: evidenceTimeMillis(cachedArticlePubDate, nowMillis)
        ?: evidenceTimeMillis(whenLabel, nowMillis)
        ?: evidenceTimeMillis(resolvedWhen, nowMillis)
        ?: extractEvidenceUrlDate(link)?.let { evidenceTimeMillis(it, nowMillis) }
    return EvidenceChainNode(
        whenLabel = resolvedWhen.ifBlank { whenLabel },
        title = title,
        site = site,
        link = link,
        sortMillis = sortMillis,
        dayStartMillis = sortMillis?.let(::evidenceDayStartMillis),
        emphasizeDot = false,
        key = if (link.isNotBlank()) link else "$resolvedWhen|$title|$site",
        cachedArticleLink = cachedArticleLink,
        cachedArticleSource = cachedArticleSource,
        cachedArticlePubDate = cachedArticlePubDate,
        bucket = bucket,
    )
}

internal fun evidenceTimeMillis(label: String, nowMillis: Long): Long? {
    val text = label.trim()
    if (text.isEmpty()) return null
    Regex("""^(\d{1,2})\s*分钟前$""").matchEntire(text)?.let { match ->
        return nowMillis - match.groupValues[1].toLong() * 60_000L
    }
    Regex("""^(\d{1,2})\s*小时前$""").matchEntire(text)?.let { match ->
        return nowMillis - match.groupValues[1].toLong() * 3_600_000L
    }
    when (text) {
        "刚刚", "今天", "今日" -> return nowMillis
        "昨天", "昨日" -> return nowMillis - 86_400_000L
        "前天" -> return nowMillis - 2 * 86_400_000L
    }
    Regex("""^(\d{4})[-/.](\d{1,2})[-/.](\d{1,2})$""").matchEntire(text)?.let { match ->
        return startOfDay(match.groupValues[1].toInt(), match.groupValues[2].toInt(), match.groupValues[3].toInt())
    }
    evidenceMonthOnly(text)?.let { (year, month) -> return startOfDay(year, month, 1) }
    Regex("""^(\d{4})\s*年\s*(\d{1,2})\s*月(?:\s*(\d{1,2})\s*日)?$""").matchEntire(text)?.let { match ->
        val day = match.groupValues[3].toIntOrNull() ?: 1
        return startOfDay(match.groupValues[1].toInt(), match.groupValues[2].toInt(), day)
    }
    Regex("""^(\d{1,2})\s*月\s*(\d{1,2})\s*日$""").matchEntire(text)?.let { match ->
        val today = Instant.ofEpochMilli(nowMillis).atZone(ZoneId.systemDefault()).toLocalDate()
        val month = match.groupValues[1].toInt()
        val day = match.groupValues[2].toInt()
        val dated = runCatching { LocalDate.of(today.year, month, day) }.getOrNull() ?: return null
        val resolved = if (dated.isAfter(today.plusDays(1))) dated.minusYears(1) else dated
        return resolved.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
    val rfc = parsePubDateForLabel(text)
    return rfc.takeIf { it > 0L }
}

/**
 * 证据卡时间文案：RSS/RFC822/ISO 走 [formatPubDateDisplay]；
 * 相对/中文能解毫秒则经 epoch 再格式化；解不出返回空（不造假）。
 */
internal fun formatEvidenceTimeLabel(raw: String, nowMillis: Long = System.currentTimeMillis()): String {
    val text = raw.trim()
    if (text.isEmpty()) return ""
    evidenceMonthOnly(text)?.let { (year, month) -> return "${year}年${month}月" }
    if (text.isEvidenceMidnightPlaceholder() || isEvidenceDateOnlyLabel(text)) {
        val ms = evidenceTimeMillis(text, nowMillis) ?: parsePubDateForLabel(text).takeIf { it > 0L }
        return ms?.let { getDateLabelFromEpoch(it, nowMillis) }.orEmpty()
    }
    if (parsePubDateForLabel(text) > 0L) return formatPubDateDisplay(text, nowMillis)
    val ms = evidenceTimeMillis(text, nowMillis) ?: return ""
    val asRfc = epochMillisToRfc822PubDate(ms)
    if (asRfc.isBlank()) return ""
    return formatPubDateDisplay(asRfc, nowMillis)
}

private val ChineseDateOnly = Regex("""^(?:\d{4}\s*年\s*)?\d{1,2}\s*月\s*\d{1,2}\s*日$""")

internal fun isEvidenceDateOnlyLabel(text: String): Boolean {
    val value = text.trim()
    return (value.length == 10 && value[4] == '-' && value[7] == '-') || ChineseDateOnly.matches(value)
}

internal fun evidenceDayStartMillis(millis: Long): Long {
    val zone = ZoneId.systemDefault()
    return Instant.ofEpochMilli(millis).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
}

private fun startOfDay(year: Int, month: Int, day: Int): Long? = try {
    LocalDate.of(year, month, day).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
} catch (_: DateTimeException) {
    null
}
