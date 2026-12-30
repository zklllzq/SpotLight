package com.xmankevin.lightspot.data.insight.profile

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val MinVectorsPerFollowCentroid = 2

/** 每个关注标签、关注主题各记向量加总和篇数。收藏增减、改标签、换向量时只动这一篇，平均随取随算。 */
internal class ReadingInsightCentroidLedgerStore {
    private var followTags: List<String> = emptyList()
    private var followTopics: List<String> = emptyList()
    private var tagToTopic: Map<String, String> = emptyMap()
    private val tagsByLink = linkedMapOf<String, List<String>>()
    private val vectorsByLink = linkedMapOf<String, FloatArray>()
    private val tagSums = linkedMapOf<String, FloatArray>()
    private val tagCounts = linkedMapOf<String, Int>()
    private val topicSums = linkedMapOf<String, FloatArray>()
    private val topicCounts = linkedMapOf<String, Int>()

    fun snapshotVectors(): Map<String, FloatArray> = vectorsByLink.toMap()

    fun replaceAll(
        followTags: List<String>,
        followTopics: List<String>,
        tagToTopic: Map<String, String>,
        favoriteTagsByLink: Map<String, List<String>>,
        articleVectorsByLink: Map<String, FloatArray>,
    ): Map<String, FloatArray> {
        this.followTags = followTags.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        this.followTopics = followTopics.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        this.tagToTopic = tagToTopic
        tagsByLink.clear()
        vectorsByLink.clear()
        tagSums.clear()
        tagCounts.clear()
        topicSums.clear()
        topicCounts.clear()
        favoriteTagsByLink.forEach { (link, tags) ->
            applyLink(link, tags, articleVectorsByLink[link])
        }
        return currentCentroids()
    }

    fun sync(
        followTags: List<String>,
        followTopics: List<String>,
        tagToTopic: Map<String, String>,
        favoriteTagsByLink: Map<String, List<String>>,
        articleVectorsByLink: Map<String, FloatArray>,
    ): Map<String, FloatArray> {
        val nextTags = followTags.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val nextTopics = followTopics.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (nextTags != this.followTags || nextTopics != this.followTopics || tagToTopic != this.tagToTopic) {
            return replaceAll(nextTags, nextTopics, tagToTopic, favoriteTagsByLink, articleVectorsByLink)
        }
        val nextLinks = favoriteTagsByLink.keys
        (tagsByLink.keys - nextLinks).forEach { link -> applyLink(link, emptyList(), null) }
        nextLinks.forEach { link ->
            val tags = favoriteTagsByLink.getValue(link)
            val vector = articleVectorsByLink[link]
            val oldTags = tagsByLink[link]
            val oldVector = vectorsByLink[link]
            if (oldTags != tags || !sameVector(oldVector, vector)) {
                applyLink(link, tags, vector)
            }
        }
        return currentCentroids()
    }

    private fun applyLink(link: String, tags: List<String>, vector: FloatArray?) {
        val previousTags = tagsByLink[link].orEmpty()
        val previousVector = vectorsByLink[link]
        if (previousVector != null) {
            subtractMembership(previousTags, previousVector)
        }
        val cleaned = tags.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty() || vector == null || vector.isEmpty()) {
            tagsByLink.remove(link)
            vectorsByLink.remove(link)
            return
        }
        tagsByLink[link] = cleaned
        vectorsByLink[link] = vector
        addMembership(cleaned, vector)
    }

    private fun addMembership(tags: List<String>, vector: FloatArray) {
        tags.forEach { tag ->
            if (tag in followTags) addSum(tagSums, tagCounts, tag, vector)
        }
        topicsFor(tags).forEach { topic ->
            addSum(topicSums, topicCounts, topic, vector)
        }
    }

    private fun subtractMembership(tags: List<String>, vector: FloatArray) {
        tags.forEach { tag ->
            if (tag in followTags) subtractSum(tagSums, tagCounts, tag, vector)
        }
        topicsFor(tags).forEach { topic ->
            subtractSum(topicSums, topicCounts, topic, vector)
        }
    }

    private fun topicsFor(tags: List<String>): Set<String> = tags.mapNotNull { tag ->
        when {
            tag in followTopics -> tag
            else -> tagToTopic[tag]?.trim()?.takeIf { it in followTopics }
        }
    }.toSet()

    private fun currentCentroids(): Map<String, FloatArray> {
        val out = linkedMapOf<String, FloatArray>()
        followTags.forEach { tag ->
            averageOf(tagSums[tag], tagCounts[tag] ?: 0)?.let { out[tag] = it }
        }
        followTopics.forEach { topic ->
            averageOf(topicSums[topic], topicCounts[topic] ?: 0)?.let { out[topic] = it }
        }
        return out
    }
}

private fun addSum(
    sums: MutableMap<String, FloatArray>,
    counts: MutableMap<String, Int>,
    name: String,
    vector: FloatArray,
) {
    val current = sums[name]
    if (current == null || current.size != vector.size) {
        sums[name] = vector.copyOf()
        counts[name] = 1
        return
    }
    for (i in vector.indices) current[i] += vector[i]
    counts[name] = (counts[name] ?: 0) + 1
}

private fun subtractSum(
    sums: MutableMap<String, FloatArray>,
    counts: MutableMap<String, Int>,
    name: String,
    vector: FloatArray,
) {
    val current = sums[name] ?: return
    if (current.size != vector.size) return
    for (i in vector.indices) current[i] -= vector[i]
    val next = (counts[name] ?: 1) - 1
    if (next <= 0) {
        sums.remove(name)
        counts.remove(name)
    } else {
        counts[name] = next
    }
}

private fun averageOf(sum: FloatArray?, count: Int): FloatArray? {
    if (sum == null || count < MinVectorsPerFollowCentroid) return null
    val n = count.toFloat()
    return FloatArray(sum.size) { i -> sum[i] / n }
}

private fun sameVector(left: FloatArray?, right: FloatArray?): Boolean {
    if (left == null || right == null) return left == null && right == null
    return left.contentEquals(right)
}

/** 关注名对照平均的当前结果。只由 [ReadingInsightCentroidCoordinator] 写，书房、习惯页和画像任务读。 */
object ReadingInsightCentroidStore {
    private val saved = MutableStateFlow<Map<String, FloatArray>>(emptyMap())

    val centroids: StateFlow<Map<String, FloatArray>> = saved.asStateFlow()

    fun current(): Map<String, FloatArray> = saved.value

    /** 内容没变就不下发，页面不会跟着白算一遍。 */
    fun save(centroids: Map<String, FloatArray>) {
        if (!floatArrayMapsEqual(saved.value, centroids)) saved.value = centroids
    }
}
