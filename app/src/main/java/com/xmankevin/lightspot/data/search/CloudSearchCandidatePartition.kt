package com.xmankevin.lightspot.data.search

import com.xmankevin.lightspot.data.model.FeedItem

/**
 * 云侧 AI 搜索候选分层：仅从已通过关键词/同义匹配的 [keywordMatchedSorted] 中取 layer1+layer2，
 * [recentCandidates] 仅当 [includeRecentItem] 为真时纳入（与 layer1 相同匹配标准），避免无关「最近资讯」灌入 prompt。
 */
fun partitionCloudSemanticCandidates(
    keywordMatchedSorted: List<FeedItem>,
    recentCandidates: List<FeedItem>,
    n1: Int = 20,
    recentCap: Int = 20,
    maxTotal: Int = 50,
    includeRecentItem: (FeedItem) -> Boolean,
): List<FeedItem> {
    val layer1 = keywordMatchedSorted.take(n1)
    val layer1Links = layer1.map { it.link }.toSet()
    val layer2 = keywordMatchedSorted.filter { it.link !in layer1Links }.take(n1)
    val usedLinks = layer1Links + layer2.map { it.link }.toSet()
    val layer3 = recentCandidates
        .filter { it.link !in usedLinks && includeRecentItem(it) }
        .take(recentCap)
    return (layer1 + layer2 + layer3).distinctBy { it.link }.take(maxTotal)
}
