package com.xmankevin.lightspot.data.llm.inboxtriage

import com.xmankevin.lightspot.data.insight.store.buildInboxTriagePromptSnippetForModel
import com.xmankevin.lightspot.data.insight.triage.buildNotInterestedAffinityPromptAppendix
import com.xmankevin.lightspot.data.model.FeedItem

/**
 * 稍后阅读重排的 prompt 与顺序解析：端侧第二遍 `READLATER_ORDER:` 行协议、云端手动整理的「索引,索引…」协议。
 * 纯字符串拼接 / 解析，不调模型；由 [InboxTriageRunner] 的 read-later 排序遍与手动整理入口共用。
 */

/**
 * 与稍后阅读页手动整理共用解析：`READLATER_ORDER: 索引,...`
 */
internal fun parseReadLaterUnifiedOrderFromRaw(raw: String, readLaterList: List<FeedItem>): List<FeedItem>? {
    if (readLaterList.size < 2) return null
    val m = Regex("""READLATER_ORDER\s*[:：]\s*([0-9,\s，]+)""", RegexOption.IGNORE_CASE).find(raw) ?: return null
    val nums = m.groupValues[1]
        .split(',', '，', ' ', '\t')
        .mapNotNull { it.trim().toIntOrNull() }
        .filter { it in readLaterList.indices }
        .distinct()
    if (nums.isEmpty()) return null
    return nums.mapNotNull { readLaterList.getOrNull(it) } +
        readLaterList.filterIndexed { i, _ -> i !in nums.toSet() }
}

internal fun buildOnDeviceReadLaterSecondPassPrompt(
    readLaterForPrompt: List<FeedItem>,
    followBlock: String,
    notInterestedLinks: Set<String>,
    affinityByLink: Map<String, Float>,
): String {
    return buildString {
        if (followBlock.isNotBlank()) {
            appendLine(followBlock)
        }
        if (notInterestedLinks.isNotEmpty()) {
            appendLine("【用户已标记『不感兴趣』的资讯链接（排序时应将这些条目降权至最后）】")
            notInterestedLinks.take(ONDEVICE_NOT_INTERESTED_PROMPT_CAP).forEach { appendLine("- $it") }
            appendLine()
        }
        val rlAppendix = buildNotInterestedAffinityPromptAppendix(
            readLaterForPrompt,
            affinityByLink,
            ONDEVICE_AFFINITY_PROMPT_MIN_COSINE,
        )
        if (rlAppendix.isNotBlank()) {
            append(rlAppendix)
        }
        appendLine("请按「越值得优先读越靠前」重排下列「稍后阅读」资讯。")
        appendLine("只输出恰好一行，格式：READLATER_ORDER: 索引1,索引2,...（索引 0 到 ${readLaterForPrompt.lastIndex}；英文半角逗号分隔）")
        readLaterForPrompt.forEachIndexed { idx, item ->
            val snippet = buildInboxTriagePromptSnippetForModel(item)
            appendLine("$idx|${item.source}|${item.title.take(48)}|$snippet")
        }
    }
}

/** 稍后阅读页手动「整理」（云端 / runCapabilityPrompt 路径）的重排 prompt：只要求输出「索引,索引,…」。 */
internal fun buildReadLaterOrganizeQueuePrompt(
    compact: List<FeedItem>,
    followBlock: String,
    notInterestedLinksForReadLater: Set<String>,
    readLaterAffinity: Map<String, Float>,
): String = buildString {
    if (followBlock.isNotBlank()) {
        appendLine(followBlock)
    }
    if (notInterestedLinksForReadLater.isNotEmpty()) {
        appendLine("【用户已标记『不感兴趣』的资讯链接（排序时应将这些条目降权至最后）】")
        notInterestedLinksForReadLater.take(200).forEach { appendLine("- $it") }
        appendLine()
    }
    val rlAffinityAppendix = buildNotInterestedAffinityPromptAppendix(compact, readLaterAffinity)
    if (rlAffinityAppendix.isNotBlank()) {
        append(rlAffinityAppendix)
    }
    appendLine("请按“越值得优先读越靠前”重排下列资讯，只输出“索引,索引,索引...”")
    appendLine("须结合上文读者关注主题与标签，优先排与关注强相关、时效与信息增量更高的条目。")
    compact.forEachIndexed { idx, it ->
        val snippet = buildInboxTriagePromptSnippetForModel(it)
        appendLine("$idx|${it.source}|${it.title.take(48)}|$snippet")
    }
}

/** 解析「索引,索引,…」；无有效索引时按发布时间倒序兜底，未出现的索引按原序补在末尾。 */
internal fun parseReadLaterOrganizeQueueOrder(raw: String, compact: List<FeedItem>): List<FeedItem> {
    val order = raw.split(',', '，', ' ', '\n')
        .mapNotNull { it.trim().toIntOrNull() }
        .filter { it in compact.indices }
        .distinct()
    if (order.isEmpty()) return compact.sortedByDescending { it.pubDate }
    return order.mapNotNull { compact.getOrNull(it) } + compact.filterIndexed { index, _ -> index !in order.toSet() }
}
