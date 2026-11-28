package com.xmankevin.lightspot.core.startup

import com.xmankevin.lightspot.data.insight.triage.buildVisibleTopicHeaps
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapMember
import com.xmankevin.lightspot.data.prefs.InboxTriageHeapRecord

/**
 * 用完整资讯把 AI 组排成切模式后那套新度序，并带上未分类组成员。
 * 结果只进 inbox 快照，不得改日期前缀 `items`。
 */
internal fun ColdStartInboxLayout.seatedOnCompleteFeed(
    items: List<FeedItem>,
    followedTitles: Set<String> = emptySet(),
    includeLeftover: Boolean = true,
): ColdStartInboxLayout {
    if (!ColdStartWorkPolicy.shouldPinCompleteInboxHeapMembersOnFirstScreen()) {
        return copy(heapRecords = trustedHeapRecords(), seated = true)
    }
    val records = trustedHeapRecords().ifEmpty { heapRecords }
    if (items.isEmpty() || records.isEmpty()) {
        return copy(heapRecords = records, seated = true)
    }
    val topic = buildVisibleTopicHeaps(
        feedItems = items,
        records = records,
        includeUncategorizedLeftover = includeLeftover,
        followedTitles = followedTitles,
        followedTopicCount = followedTitles.size,
        preserveRecordOrder = false,
    )
    val byLink = LinkedHashMap<String, FeedItem>(items.size)
    for (item in items) {
        val link = item.link
        if (link.isBlank() || byLink.containsKey(link)) continue
        byLink[link] = item
    }
    val pin = ArrayList<FeedItem>(topic.sumOf { it.articles.size } + anomalyAlerts.size * 4)
    val seen = HashSet<String>(pin.size * 2)
    fun pinAll(item: FeedItem?) {
        if (item == null) return
        val link = item.link
        if (link.isBlank() || !seen.add(link)) return
        pin.add(item)
    }
    for (heap in topic) {
        for (article in heap.articles) pinAll(article.item)
    }
    for (alert in anomalyAlerts) {
        for (link in alert.evidenceLinks) pinAll(byLink[link])
    }
    val seatedRecords = topic.map { heap ->
        InboxTriageHeapRecord(
            heapId = heap.heapId,
            title = heap.title,
            members = heap.articles.map { article ->
                InboxTriageHeapMember(link = article.item.link, bucket = article.bucket)
            },
        )
    }
    return copy(
        heapRecords = seatedRecords,
        memberItems = pin,
        seated = true,
    )
}

internal fun mergeStoreMembersIntoSeatedOrder(
    seated: List<InboxTriageHeapRecord>,
    store: List<InboxTriageHeapRecord>,
): List<InboxTriageHeapRecord> {
    if (seated.isEmpty()) return store
    if (store.isEmpty()) return seated
    val storeById = HashMap<String, InboxTriageHeapRecord>(store.size)
    for (heap in store) {
        val id = heap.heapId.trim()
        if (id.isEmpty() || storeById.containsKey(id)) continue
        storeById[id] = heap
    }
    return seated.map { snap ->
        val incoming = storeById[snap.heapId] ?: return@map snap
        snap.copy(
            title = incoming.title.trim().ifBlank { snap.title },
            members = mergeHeapMembersSeatedFirst(snap.members, incoming.members),
        )
    }
}

private fun mergeHeapMembersSeatedFirst(
    seated: List<InboxTriageHeapMember>,
    store: List<InboxTriageHeapMember>,
): List<InboxTriageHeapMember> {
    if (store.isEmpty()) return seated
    val byLink = LinkedHashMap<String, InboxTriageHeapMember>(seated.size + store.size)
    for (member in seated) {
        val link = member.link
        if (link.isBlank() || byLink.containsKey(link)) continue
        byLink[link] = member
    }
    for (member in store) {
        val link = member.link
        if (link.isBlank()) continue
        byLink[link] = member
    }
    val out = ArrayList<InboxTriageHeapMember>(byLink.size)
    val seen = HashSet<String>(byLink.size)
    for (member in seated) {
        val link = member.link
        if (link.isBlank() || !seen.add(link)) continue
        out.add(byLink.getValue(link))
    }
    for (member in store) {
        val link = member.link
        if (link.isBlank() || !seen.add(link)) continue
        out.add(byLink.getValue(link))
    }
    return out
}
