package com.xmankevin.lightspot.data.insight.profile

import com.xmankevin.lightspot.data.insight.store.cosineSimilarityFloatVectors

internal const val READING_INSIGHT_VECTOR_MATCH_MIN = 0.82f

data class ReadingInsightMatchInputs(
    val favoriteLinks: Set<String> = emptySet(),
    val favoriteTagsByLink: Map<String, List<String>> = emptyMap(),
    val tagToTopic: Map<String, String> = emptyMap(),
    val articleVectorsByLink: Map<String, FloatArray> = emptyMap(),
    val followCentroids: Map<String, FloatArray> = emptyMap(),
    val heapTitleByLink: Map<String, String> = emptyMap(),
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ReadingInsightMatchInputs) return false
        return favoriteLinks == other.favoriteLinks &&
            favoriteTagsByLink == other.favoriteTagsByLink &&
            tagToTopic == other.tagToTopic &&
            heapTitleByLink == other.heapTitleByLink &&
            floatArrayMapsEqual(articleVectorsByLink, other.articleVectorsByLink) &&
            floatArrayMapsEqual(followCentroids, other.followCentroids)
    }

    override fun hashCode(): Int {
        var result = favoriteLinks.hashCode()
        result = 31 * result + favoriteTagsByLink.hashCode()
        result = 31 * result + tagToTopic.hashCode()
        result = 31 * result + heapTitleByLink.hashCode()
        result = 31 * result + floatArrayMapHash(articleVectorsByLink)
        result = 31 * result + floatArrayMapHash(followCentroids)
        return result
    }
}

internal fun floatArrayMapsEqual(
    left: Map<String, FloatArray>,
    right: Map<String, FloatArray>,
): Boolean {
    if (left.size != right.size) return false
    return left.all { (key, value) ->
        val other = right[key] ?: return false
        value.contentEquals(other)
    }
}

private fun floatArrayMapHash(map: Map<String, FloatArray>): Int =
    map.entries.fold(0) { acc, (key, value) ->
        acc + key.hashCode() * 31 + value.contentHashCode()
    }

/** 一篇有效阅读走一遍优先级后的结果：占比取最高一路的一个名字，盲点收这一篇对上的全部关注名。 */
data class ReadingInsightFactMatch(
    val shareName: String?,
    val followHits: Set<String>,
)

fun matchReadingInsightFact(
    fact: AiProfileReadingFactRecord,
    shareTopics: List<String>,
    followNames: List<String>,
    inputs: ReadingInsightMatchInputs = ReadingInsightMatchInputs(),
): ReadingInsightFactMatch {
    val share = shareTopics.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    val follow = followNames.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    val allNames = (share + follow).distinct()
    val favoriteHits = favoriteFollowHits(fact, allNames, inputs)
    val heapHits = heapFollowHits(fact, allNames, inputs)
    val vectorHits = vectorFollowHits(fact, allNames, inputs)
    val titleHits = titleFollowHits(fact, allNames)
    val shareName = firstNameIn(share, favoriteHits)
        ?: firstNameIn(share, heapHits)
        ?: completeHeapShareName(fact, inputs)
        ?: firstNameIn(share, vectorHits)
        ?: firstNameIn(share, titleHits)
        ?: readingInsightPhraseFromTitle(fact.title)
    val hitNames = (favoriteHits + heapHits + vectorHits + titleHits).toSet()
    return ReadingInsightFactMatch(
        shareName = shareName,
        followHits = follow.filter { it in hitNames }.toCollection(linkedSetOf()),
    )
}

private fun firstNameIn(ordered: List<String>, hits: List<String>): String? =
    ordered.firstOrNull { it in hits }

private fun favoriteFollowHits(
    fact: AiProfileReadingFactRecord,
    followNames: List<String>,
    inputs: ReadingInsightMatchInputs,
): List<String> {
    if (fact.link !in inputs.favoriteLinks) return emptyList()
    val tags = inputs.favoriteTagsByLink[fact.link].orEmpty().map { it.trim() }.filter { it.isNotEmpty() }
    if (tags.isEmpty()) return emptyList()
    val mapped = tags.mapNotNull { tag -> inputs.tagToTopic[tag]?.trim()?.takeIf { it.isNotEmpty() } }
    val haystack = (tags + mapped).joinToString("\n")
    return followNames.filter { name -> haystack.contains(name) }
}

private fun heapFollowHits(
    fact: AiProfileReadingFactRecord,
    followNames: List<String>,
    inputs: ReadingInsightMatchInputs,
): List<String> {
    val heapTitle = fact.heapTitle.ifBlank { inputs.heapTitleByLink[fact.link].orEmpty() }.trim()
    if (heapTitle.isEmpty()) return emptyList()
    return followNames.filter { name -> heapTitle.contains(name) }
}

private fun completeHeapShareName(
    fact: AiProfileReadingFactRecord,
    inputs: ReadingInsightMatchInputs,
): String? {
    val heapTitle = fact.heapTitle.ifBlank { inputs.heapTitleByLink[fact.link].orEmpty() }
    return qualifyReadingInsightPhrase(heapTitle)
}

private fun vectorFollowHits(
    fact: AiProfileReadingFactRecord,
    followNames: List<String>,
    inputs: ReadingInsightMatchInputs,
): List<String> {
    val vector = inputs.articleVectorsByLink[fact.link] ?: return emptyList()
    if (vector.isEmpty() || inputs.followCentroids.isEmpty()) return emptyList()
    return followNames.filter { name ->
        val centroid = inputs.followCentroids[name] ?: return@filter false
        if (centroid.isEmpty()) return@filter false
        cosineSimilarityFloatVectors(vector, centroid) >= READING_INSIGHT_VECTOR_MATCH_MIN
    }
}

private fun titleFollowHits(
    fact: AiProfileReadingFactRecord,
    followNames: List<String>,
): List<String> {
    val haystack = fact.title + fact.peerMatchText
    return followNames.filter { name -> haystack.contains(name) }
}
