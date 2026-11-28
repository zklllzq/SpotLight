package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.data.insight.store.topicAttentionScore

/*
 * 关注主题页的标签数据模型：收藏文章 → 标签快照、主题排序 / 计数、主题下标签、重命名候选、链接集求解。
 * 纯函数，无 Compose 依赖；由 [TopicClassificationScreen] 与 [TopicClassificationViewModel] 消费。
 */

internal data class TopicClassificationTagSnapshot(
    val tagToLinks: Map<String, Set<String>>,
    val tagMentionCounts: Map<String, Int>,
)

internal fun buildTopicClassificationTagSnapshot(
    summaryTagsByLink: Map<String, List<String>>,
    favoriteLinks: Set<String>,
    hiddenTags: Set<String>,
): TopicClassificationTagSnapshot {
    val tagToLinks = mutableMapOf<String, MutableSet<String>>()
    val mentionCounts = mutableMapOf<String, Int>()
    for ((link, tags) in summaryTagsByLink) {
        if (link !in favoriteLinks) continue
        for (tag in tags) {
            if (tag in hiddenTags) continue
            tagToLinks.getOrPut(tag) { mutableSetOf() }.add(link)
            mentionCounts[tag] = (mentionCounts[tag] ?: 0) + 1
        }
    }
    return TopicClassificationTagSnapshot(
        tagToLinks = tagToLinks.mapValues { it.value.toSet() },
        tagMentionCounts = mentionCounts.toMap()
    )
}

internal fun tagsAvailableForRename(
    tagMentionCounts: Map<String, Int>,
    currentTag: String,
): List<String> =
    tagMentionCounts.keys
        .filter { it != currentTag }
        .sortedWith(
            compareByDescending<String> { tagMentionCounts[it] ?: 0 }
                .thenBy { it },
        )

internal fun selectedRenameTagFromInput(
    renameInput: String,
    existingTags: List<String>,
): Set<String> {
    val trimmed = renameInput.trim()
    return if (trimmed in existingTags) setOf(trimmed) else emptySet()
}

internal fun tagBelongsToFollowTopic(
    tag: String,
    topic: String,
    tagToTopic: Map<String, String>,
    customTopics: Set<String>,
): Boolean {
    if (topic == "全部") return true
    val mappedTopic = tagToTopic[tag]
    val topicMatchesByMapping = mappedTopic == topic
    if (topic !in customTopics) return topicMatchesByMapping
    val topicMatchesByText = tag.contains(topic, ignoreCase = true) ||
        topic.contains(tag, ignoreCase = true)
    return topicMatchesByMapping || topicMatchesByText
}

internal fun buildFollowTopicsOrdered(
    tagToTopic: Map<String, String>,
    customTopics: Set<String>,
    hiddenTags: Set<String>,
    tagMentionCounts: Map<String, Int>,
): List<String> {
    fun topicScore(topic: String): Int =
        topicAttentionScore(
            topic = topic,
            tagToTopic = tagToTopic,
            customTopics = customTopics,
            hiddenTags = hiddenTags,
            tagMentionCounts = tagMentionCounts,
        )
    val classified = tagToTopic.values.distinct().toSet()
    val customSorted = customTopics.sortedWith(
        compareByDescending<String> { topicScore(it) }.thenBy { it },
    )
    val defaultSorted = classified
        .filter { it !in customTopics && it != "其他" }
        .filter { topic ->
            tagToTopic.any { (tag, t) -> t == topic && (tagMentionCounts[tag] ?: 0) > 0 }
        }
        .sortedWith(compareByDescending<String> { topicScore(it) }.thenBy { it })
    return listOf("全部") + customSorted + defaultSorted
}

internal fun buildFollowTopicDisplayCounts(
    topics: List<String>,
    tagToTopic: Map<String, String>,
    customTopics: Set<String>,
    hiddenTags: Set<String>,
    tagMentionCounts: Map<String, Int>,
): Map<String, Int> {
    val map = mutableMapOf<String, Int>()
    for (topic in topics) {
        val sum = when (topic) {
            "全部" ->
                tagToTopic.keys.filter { it !in hiddenTags }.sumOf { tagMentionCounts[it] ?: 0 }
            else ->
                topicAttentionScore(
                    topic = topic,
                    tagToTopic = tagToTopic,
                    customTopics = customTopics,
                    hiddenTags = hiddenTags,
                    tagMentionCounts = tagMentionCounts,
                )
        }
        map[topic] = sum
    }
    return map
}

internal fun buildTagsForFollowTopic(
    tagToTopic: Map<String, String>,
    selectedTopic: String,
    customTopics: Set<String>,
    hiddenTags: Set<String>,
    tagMentionCounts: Map<String, Int>,
): List<String> {
    val base = tagToTopic.keys.filter { tag ->
        tagBelongsToFollowTopic(tag, selectedTopic, tagToTopic, customTopics)
    }
    return base
        .filter { it !in hiddenTags && (tagMentionCounts[it] ?: 0) > 0 }
        .sortedWith(
            compareByDescending<String> { tagMentionCounts[it] ?: 0 }.thenBy { it },
        )
}

internal fun resolveTopicClassificationLinkSet(
    snapshot: TopicClassificationTagSnapshot,
    tagToTopic: Map<String, String>,
    customTopics: Set<String>,
    selectedTopic: String?,
    selectedTags: Set<String>,
    hiddenTags: Set<String>,
): Set<String> {
    val tagToLinks = snapshot.tagToLinks
    val isCustom = selectedTopic != null && selectedTopic != "全部" && selectedTopic in customTopics
    return when {
        selectedTags.isNotEmpty() -> {
            selectedTags.map { tagToLinks[it].orEmpty() }
                .fold<Set<String>, MutableSet<String>?>(null) { acc, set ->
                    if (acc == null) set.toMutableSet() else acc.apply { retainAll(set) }
                }
                .orEmpty()
        }
        selectedTopic != null && selectedTopic != "全部" && isCustom -> {
            selectedTopic.let { st ->
                tagToTopic.keys
                    .asSequence()
                    .filter { tag ->
                        (tag.contains(st, ignoreCase = true) || st.contains(tag, ignoreCase = true)) &&
                            tag !in hiddenTags
                    }
                    .flatMap { tagToLinks[it].orEmpty().asSequence() }
                    .toMutableSet()
            }
        }
        selectedTopic != null && selectedTopic != "全部" -> {
            tagToTopic.asSequence()
                .filter { (tag, topic) -> topic == selectedTopic && tag !in hiddenTags }
                .flatMap { (tag, _) -> tagToLinks[tag].orEmpty().asSequence() }
                .toMutableSet()
        }
        else -> tagToLinks.values.flatMapTo(mutableSetOf()) { it }
    }
}
