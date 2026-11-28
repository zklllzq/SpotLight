package com.xmankevin.lightspot.data.insight.store
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.TopicClassificationDataStore

import com.xmankevin.lightspot.data.insight.article.isLowSpecificityInsightTerm
/** 分流匹配时参与字面比对的主题名数量上限（按关注度排序）。 */
internal const val INBOX_TRIAGE_MATCH_TOPICS_MAX = 10

/** 分流匹配时参与字面比对的标签数量上限（按关注度排序）。 */
internal const val INBOX_TRIAGE_MATCH_TAGS_MAX = 20

/** 主题分类未分组桶，不参与画像/分流 Top 主题选取与展示排序。 */
internal const val UNGROUPED_FOLLOW_TOPIC_NAME = "其他"

internal fun isEligibleFollowTopicForRanking(topic: String): Boolean {
    val t = topic.trim()
    return t.isNotBlank() && t != UNGROUPED_FOLLOW_TOPIC_NAME
}

internal fun filterEligibleFollowTopicsForRanking(topics: Iterable<String>): List<String> =
    topics.map { it.trim() }.filter { isEligibleFollowTopicForRanking(it) }

/**
 * AI 分流送入模型的「摘要片段」：短摘要数据源（如部分 RSS）仅截断 description 易让模型误判。
 * [FeedItem.description] 不足 48 字时合并「标题 · 摘要」，保证标题关键词进入判断文本。
 */
fun buildInboxTriagePromptSnippetForModel(item: FeedItem): String {
    val title = item.title.replace('\n', ' ').trim()
    val desc = item.description.replace('\n', ' ').trim()
    val merged = when {
        desc.length >= 48 -> desc
        title.isNotBlank() && desc.isNotBlank() -> "$title · $desc"
        desc.isNotBlank() -> desc
        else -> title
    }
    return merged.take(120)
}

/** 与关注主题页「主题下标签提及数」口径一致：映射主题按映射标签累计；自定义主题按标签名与主题名包含关系累计。 */
internal fun topicAttentionScore(
    topic: String,
    tagToTopic: Map<String, String>,
    customTopics: Set<String>,
    hiddenTags: Set<String>,
    tagMentionCounts: Map<String, Int>,
): Int {
    return if (topic in customTopics) {
        tagToTopic.keys
            .filter { tag ->
                tag !in hiddenTags &&
                    (tag.contains(topic, ignoreCase = true) || topic.contains(tag, ignoreCase = true))
            }
            .sumOf { tagMentionCounts[it] ?: 0 }
    } else {
        tagToTopic
            .filter { it.value == topic && it.key !in hiddenTags }
            .keys
            .sumOf { tagMentionCounts[it] ?: 0 }
    }
}

internal fun selectTopTopicsForInboxTriageMatch(
    allTopicNames: List<String>,
    tagToTopic: Map<String, String>,
    customTopics: Set<String>,
    hiddenTags: Set<String>,
    tagMentionCounts: Map<String, Int>,
    max: Int,
): Set<String> {
    val eligible = filterEligibleFollowTopicsForRanking(allTopicNames)
    if (eligible.isEmpty()) return emptySet()
    val scored = eligible.map { topic ->
        topic to topicAttentionScore(topic, tagToTopic, customTopics, hiddenTags, tagMentionCounts)
    }.sortedWith(
        compareByDescending<Pair<String, Int>> { it.second }
            .thenBy { it.first }
    )
    if (scored.all { it.second == 0 }) {
        return eligible.sorted().take(max).toSet()
    }
    return scored.take(max).map { it.first }.toSet()
}

/** 按关注度降序返回 Top 主题列表（与关注主题页排序口径一致）。 */
internal fun selectTopTopicsOrderedByAttention(
    allTopicNames: List<String>,
    tagToTopic: Map<String, String>,
    customTopics: Set<String>,
    hiddenTags: Set<String>,
    tagMentionCounts: Map<String, Int>,
    max: Int,
): List<String> {
    val eligible = filterEligibleFollowTopicsForRanking(allTopicNames)
    if (eligible.isEmpty()) return emptyList()
    val scored = eligible.map { topic ->
        topic to topicAttentionScore(topic, tagToTopic, customTopics, hiddenTags, tagMentionCounts)
    }.sortedWith(
        compareByDescending<Pair<String, Int>> { it.second }
            .thenBy { it.first },
    )
    if (scored.all { it.second == 0 }) {
        return eligible.sorted().take(max)
    }
    return scored.take(max).map { it.first }
}

/** 按提及数降序返回 Top 标签列表（与关注主题页标签排序口径一致）。 */
internal fun selectTopTagsOrderedByAttention(
    candidateTags: Set<String>,
    hiddenTags: Set<String>,
    tagMentionCounts: Map<String, Int>,
    max: Int,
): List<String> {
    val tags = candidateTags.map { it.trim() }.filter { it.isNotBlank() && it !in hiddenTags }
    if (tags.isEmpty()) return emptyList()
    val scored = tags.map { tag -> tag to (tagMentionCounts[tag] ?: 0) }
        .sortedWith(
            compareByDescending<Pair<String, Int>> { it.second }
                .thenBy { it.first },
        )
    if (scored.all { it.second == 0 }) {
        return tags.sorted().take(max)
    }
    return scored.take(max).map { it.first }
}

/** 将已有主题列表按关注度降序排列（用于展示历史快照等）。 */
internal fun sortTopicsByAttention(
    topics: List<String>,
    tagToTopic: Map<String, String>,
    customTopics: Set<String>,
    hiddenTags: Set<String>,
    tagMentionCounts: Map<String, Int>,
): List<String> =
    filterEligibleFollowTopicsForRanking(topics).distinct().sortedWith(
        compareByDescending<String> {
            topicAttentionScore(it, tagToTopic, customTopics, hiddenTags, tagMentionCounts)
        }.thenBy { it },
    )

/** 将已有标签列表按提及数降序排列（用于展示历史快照等）。 */
internal fun sortTagsByAttention(
    tags: List<String>,
    hiddenTags: Set<String>,
    tagMentionCounts: Map<String, Int>,
): List<String> =
    tags.map { it.trim() }.filter { it.isNotBlank() && it !in hiddenTags }.distinct().sortedWith(
        compareByDescending<String> { tagMentionCounts[it] ?: 0 }.thenBy { it },
    )

internal fun selectTopTagsForInboxTriageMatch(
    candidateTags: Set<String>,
    hiddenTags: Set<String>,
    tagMentionCounts: Map<String, Int>,
    max: Int,
): Set<String> {
    val tags = candidateTags.map { it.trim() }.filter { it.isNotBlank() && it !in hiddenTags }
    if (tags.isEmpty()) return emptySet()
    val scored = tags.map { tag -> tag to (tagMentionCounts[tag] ?: 0) }
        .sortedWith(
            compareByDescending<Pair<String, Int>> { it.second }
                .thenBy { it.first }
        )
    if (scored.all { it.second == 0 }) {
        return tags.sorted().take(max).toSet()
    }
    return scored.take(max).map { it.first }.toSet()
}

/**
 * 是否允许向模型索要并展示「与读者关注」类相关性：
 * 须在标题+摘要中与**非泛化**的关注主题名或标签字面重合，且达到**可核验强度**（见下），
 * 避免单条 2 字泛锚或一次弱命中就整段推理相关性。
 */
fun articleInsightRelevanceEligibleForDisplay(
    item: FeedItem,
    tagToTopic: Map<String, String>,
    customTopics: Set<String>,
): Boolean {
    val hay = (item.title + item.description).replace('\n', ' ')
    val topicNames = (customTopics.map { it.trim() } + tagToTopic.values.map { it.trim() })
        .filter { it.length >= 2 }
        .distinct()
    val tags = tagToTopic.keys.map { it.trim() }.filter { it.length >= 2 }
    val matchedTopics = topicNames.filter { hay.contains(it) && !isLowSpecificityInsightTerm(it) }
    val matchedTags = tags.filter { hay.contains(it) && !isLowSpecificityInsightTerm(it) }
    val all = matchedTopics + matchedTags
    if (all.isEmpty()) return false
    if (all.any { it.length >= 4 }) return true
    if (all.size >= 2) return true
    return all.single().length >= 3
}

/**
 * 仅依据已配置主题名/标签与标题+摘要的字面重合生成可核对表述（**泛化词**不输出）。
 * 注意：AI 速览落库路径**不再**用本函数兜底填充 [ArticleInsight.relevanceReason]；保留供测试或将来显式调用。
 */
fun buildArticleRelevanceFallbackLineFromSnapshot(
    item: FeedItem,
    tagToTopic: Map<String, String>,
    customTopics: Set<String>,
): String {
    val hay = (item.title + item.description).replace('\n', ' ')
    val topicNames = (customTopics.map { it.trim() } + tagToTopic.values.map { it.trim() })
        .filter { it.length >= 2 }
        .distinct()
    val matchedTopics = topicNames.filter { hay.contains(it) && !isLowSpecificityInsightTerm(it) }.take(2)
    val tags = tagToTopic.keys.map { it.trim() }.filter { it.length >= 2 }
    val matchedTags = tags.filter { hay.contains(it) && !isLowSpecificityInsightTerm(it) }.take(2)
    val line = when {
        matchedTopics.isNotEmpty() -> {
            val s = matchedTopics.joinToString("」「")
            "命中你关注主题「$s」（共${topicNames.size}项）"
        }
        matchedTags.isNotEmpty() -> {
            val s = matchedTags.joinToString("」「")
            "命中你关注标签「$s」（共${tags.size}项）"
        }
        else -> ""
    }
    return line.take(40)
}

suspend fun TopicClassificationDataStore.buildArticleRelevanceFallbackLine(item: FeedItem): String {
    return buildArticleRelevanceFallbackLineFromSnapshot(item, getTagToTopic(), getCustomTopics())
}

/**
 * 为「近期关注主题」相关性生成提供读者侧量化背景：主题分类关注数、标签关注数。
 * 主题数 = 自定义主题与标签映射中涉及的去重主题名数量；标签数 = 已建立标签—主题映射的标签条数。
 */
suspend fun TopicClassificationDataStore.buildInsightFollowPromptLine(): String {
    val tagToTopic = getTagToTopic()
    val customTopics = getCustomTopics()
    val topicNames = (customTopics.map { it.trim() } + tagToTopic.values.map { it.trim() })
        .filter { it.isNotBlank() }
        .toSet()
    val topicFollowCount = topicNames.size
    val tagFollowCount = tagToTopic.size
    return buildString {
        append("读者关注概况（须结合以下量化信息判断「与近期关注主题」是否成立，避免空泛套话；")
        append("若标题/摘要与下列主题或标签无明显交集，相关性理由应诚实写「弱相关」或从阅读价值角度说明，勿硬扯主题）：")
        append("\n- 主题分类侧关注数（有效主题名去重）=")
        append(topicFollowCount)
        append("；标签侧关注数（已建立标签—主题映射的标签条数）=")
        append(tagFollowCount)
        append("。")
    }
}
