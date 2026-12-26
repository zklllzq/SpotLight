package com.xmankevin.lightspot.data.insight.profile

import com.xmankevin.lightspot.data.insight.store.cosineSimilarityFloatVectors

private const val OtherTopic = "其他"
private const val ArticleCosineSameTopic = 0.78f
private const val ArticleCosineCrossTopic = 0.85f
private const val PhraseCosineSameTopic = 0.82f
private const val MinArticleVectorsPerTag = 2
private const val MaxTagEdgesPerTag = 2
private const val MaxTagEdgesTotal = 12

data class ReadingInsightRelationCluster(
    val topic: String,
    val tags: List<String>,
)

data class ReadingInsightRelationEdge(
    val from: String,
    val to: String,
)

data class ReadingInsightRelationGraph(
    val clusters: List<ReadingInsightRelationCluster>,
    val orphanTags: List<String>,
    val topicTagEdges: List<ReadingInsightRelationEdge>,
    val tagEdges: List<ReadingInsightRelationEdge>,
    val avoids: List<String>,
) {
    fun isEmpty(): Boolean =
        clusters.isEmpty() && orphanTags.isEmpty() && avoids.isEmpty()
}

/**
 * 阅读洞察关系图：主题到标签走 tagToTopic；标签之间用收藏共现、文章向量平均、短语向量合成。
 * 父主题不在关注列表时补进图。排斥主题单独列出，不连线。
 */
fun buildReadingInsightRelationGraph(
    followTopics: List<String>,
    followTags: List<String>,
    niThemes: List<String>,
    tagToTopic: Map<String, String>,
    favoriteTagsByLink: Map<String, List<String>>,
    articleVectorsByLink: Map<String, FloatArray>,
    tagPhraseVectors: Map<String, FloatArray> = emptyMap(),
): ReadingInsightRelationGraph {
    val topics = followTopics.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    val tags = followTags.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    val avoids = niThemes.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    val parentOf = tags.associateWith { tag ->
        tagToTopic[tag]?.trim().orEmpty()
    }
    val clusterTopics = topics.toMutableList()
    tags.forEach { tag ->
        val parent = parentOf.getValue(tag)
        if (parent.isNotEmpty() && parent != OtherTopic && parent !in clusterTopics) {
            qualifyReadingInsightPhrase(parent)?.let { clusterTopics += it }
        }
    }
    val tagsByTopic = clusterTopics.associateWith { mutableListOf<String>() }
    val orphans = mutableListOf<String>()
    tags.forEach { tag ->
        val parent = parentOf.getValue(tag)
        val bucket = tagsByTopic[parent]
        if (bucket != null) bucket += tag else orphans += tag
    }
    val clusters = clusterTopics.map { topic ->
        ReadingInsightRelationCluster(topic = topic, tags = tagsByTopic.getValue(topic).toList())
    }.filter { it.tags.isNotEmpty() || it.topic in topics }
    val topicTagEdges = clusters.flatMap { cluster ->
        cluster.tags.map { tag -> ReadingInsightRelationEdge(from = cluster.topic, to = tag) }
    }
    val tagEdges = selectTagEdges(
        tags = tags,
        parentOf = parentOf,
        favoriteTagsByLink = favoriteTagsByLink,
        articleVectorsByLink = articleVectorsByLink,
        tagPhraseVectors = tagPhraseVectors,
    )
    return ReadingInsightRelationGraph(
        clusters = clusters,
        orphanTags = orphans,
        topicTagEdges = topicTagEdges,
        tagEdges = tagEdges,
        avoids = avoids,
    )
}

private data class TagEdgeCandidate(
    val from: String,
    val to: String,
    val score: Float,
)

private fun selectTagEdges(
    tags: List<String>,
    parentOf: Map<String, String>,
    favoriteTagsByLink: Map<String, List<String>>,
    articleVectorsByLink: Map<String, FloatArray>,
    tagPhraseVectors: Map<String, FloatArray>,
): List<ReadingInsightRelationEdge> {
    if (tags.size < 2) return emptyList()
    val tagSet = tags.toSet()
    val cooccur = cooccurCounts(tagSet, favoriteTagsByLink)
    val centroids = tagCentroids(tagSet, favoriteTagsByLink, articleVectorsByLink)
    val candidates = mutableListOf<TagEdgeCandidate>()
    for (i in tags.indices) {
        for (j in i + 1 until tags.size) {
            val a = tags[i]
            val b = tags[j]
            val co = cooccur[pairKey(a, b)] ?: 0
            val parentA = parentOf[a].orEmpty()
            val parentB = parentOf[b].orEmpty()
            val sameTopic = parentA.isNotEmpty() && parentA != OtherTopic && parentA == parentB
            val articleCos = cosineOrNull(centroids[a], centroids[b])
            val phraseCos = cosineOrNull(tagPhraseVectors[a], tagPhraseVectors[b])
            if (!acceptsTagEdge(co, sameTopic, articleCos, phraseCos)) continue
            val score = co * 10f + (articleCos ?: 0f) + (phraseCos ?: 0f) * 0.5f
            candidates += TagEdgeCandidate(from = a, to = b, score = score)
        }
    }
    val degree = mutableMapOf<String, Int>()
    val picked = mutableListOf<ReadingInsightRelationEdge>()
    candidates.sortedByDescending { it.score }.forEach { candidate ->
        if (picked.size >= MaxTagEdgesTotal) return@forEach
        val degA = degree[candidate.from] ?: 0
        val degB = degree[candidate.to] ?: 0
        if (degA >= MaxTagEdgesPerTag || degB >= MaxTagEdgesPerTag) return@forEach
        picked += ReadingInsightRelationEdge(candidate.from, candidate.to)
        degree[candidate.from] = degA + 1
        degree[candidate.to] = degB + 1
    }
    return picked
}

private fun acceptsTagEdge(
    cooccur: Int,
    sameTopic: Boolean,
    articleCos: Float?,
    phraseCos: Float?,
): Boolean {
    if (!sameTopic) {
        return cooccur >= 2 || ((articleCos ?: -1f) >= ArticleCosineCrossTopic && cooccur >= 1)
    }
    if (cooccur >= 2) return true
    if ((articleCos ?: -1f) >= ArticleCosineSameTopic && cooccur >= 1) return true
    return (phraseCos ?: -1f) >= PhraseCosineSameTopic
}

private fun cooccurCounts(
    tags: Set<String>,
    favoriteTagsByLink: Map<String, List<String>>,
): Map<String, Int> {
    val counts = mutableMapOf<String, Int>()
    favoriteTagsByLink.values.forEach { raw ->
        val present = raw.map { it.trim() }.filter { it in tags }.distinct().sorted()
        for (i in present.indices) {
            for (j in i + 1 until present.size) {
                val key = pairKey(present[i], present[j])
                counts[key] = (counts[key] ?: 0) + 1
            }
        }
    }
    return counts
}

private fun tagCentroids(
    tags: Set<String>,
    favoriteTagsByLink: Map<String, List<String>>,
    articleVectorsByLink: Map<String, FloatArray>,
): Map<String, FloatArray> {
    val buckets = tags.associateWith { mutableListOf<FloatArray>() }
    favoriteTagsByLink.forEach { (link, raw) ->
        val vector = articleVectorsByLink[link] ?: return@forEach
        if (vector.isEmpty()) return@forEach
        raw.map { it.trim() }.filter { it in tags }.distinct().forEach { tag ->
            buckets.getValue(tag) += vector
        }
    }
    return buckets.mapNotNull { (tag, vectors) ->
        averageVectors(vectors)?.let { tag to it }
    }.toMap()
}

private fun averageVectors(vectors: List<FloatArray>): FloatArray? {
    if (vectors.size < MinArticleVectorsPerTag) return null
    val dim = vectors.first().size
    if (dim == 0 || vectors.any { it.size != dim }) return null
    val acc = FloatArray(dim)
    vectors.forEach { vector ->
        for (i in 0 until dim) acc[i] += vector[i]
    }
    val n = vectors.size.toFloat()
    for (i in 0 until dim) acc[i] /= n
    return acc
}

private fun cosineOrNull(a: FloatArray?, b: FloatArray?): Float? {
    if (a == null || b == null) return null
    return cosineSimilarityFloatVectors(a, b)
}

private fun pairKey(a: String, b: String): String =
    if (a <= b) "$a\u0000$b" else "$b\u0000$a"
