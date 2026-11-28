package com.xmankevin.lightspot.data.insight.profile
import com.xmankevin.lightspot.data.insight.triage.InboxTriageNotInterestedAffinity.MIN_VECTORIZED_NOT_INTERESTED_FOR_SEMANTIC_WEIGHT
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.insight.store.cosineSimilarityFloatVectors
import com.xmankevin.lightspot.data.prefs.NotInterestedEntry
import com.xmankevin.lightspot.data.prefs.NotInterestedReasonType

import com.xmankevin.lightspot.data.insight.store.InsightStoreGraph
private const val CLUSTER_COSINE_THRESHOLD = 0.94f
private const val MAX_THEMES = 10
private const val MAX_SAMPLE_TITLES = 8
private const val MAX_NOTE_SAMPLES = 5

data class AiProfileNiFeatures(
    val themes: List<String>,
    val sampleTitles: List<String>,
    val reasonTypeCounts: Map<NotInterestedReasonType, Int> = emptyMap(),
    val userAnnotatedThemes: List<String> = emptyList(),
    val noteSamples: List<String> = emptyList(),
)

/** NI 增删触发的画像刷新：B-NI 在上轮基础上合并，而非整表重算聚类。 */
fun isNiIncrementalProfileRefresh(trigger: AiProfileRefreshTrigger): Boolean =
    trigger == AiProfileRefreshTrigger.IncrementalNiConsolidation ||
        trigger == AiProfileRefreshTrigger.IncrementalNiRemoval ||
        trigger == AiProfileRefreshTrigger.IncrementalFollowAndNi

/**
 * 分类完成后的增量刷新：B-NI 原样沿用 [previous]；其余触发走 [mergeNiFeaturesForProfileRefresh]。
 */
fun resolveNiFeaturesForProfileRefresh(
    previous: AiUserProfile?,
    fresh: AiProfileNiFeatures,
    trigger: AiProfileRefreshTrigger,
    liveLinkCount: Int,
): AiProfileNiFeatures {
    if (liveLinkCount == 0) {
        return AiProfileNiFeatures(emptyList(), emptyList())
    }
    if (
        (isClassificationIncrementalProfileRefresh(trigger) ||
            isReadingFactsOnlyIncrementalProfileRefresh(trigger)) &&
        previous != null
    ) {
        return AiProfileNiFeatures(
            themes = previous.notInterestedThemes,
            sampleTitles = previous.notInterestedSampleTitles,
        )
    }
    return mergeNiFeaturesForProfileRefresh(
        previous = previous,
        fresh = fresh,
        trigger = niMergeTriggerForProfileRefresh(trigger),
    )
}

/**
 * @param fresh 当前链接表 + 向量聚类得到的候选 B-NI（全量重算结果，作增删对照）
 * @param previous 上一轮落库画像；为 null 或非 NI 增量触发时直接采用 [fresh]
 */
fun mergeNiFeaturesForProfileRefresh(
    previous: AiUserProfile?,
    fresh: AiProfileNiFeatures,
    trigger: AiProfileRefreshTrigger,
): AiProfileNiFeatures {
    if (previous == null || !isNiIncrementalProfileRefresh(trigger)) return fresh
    if (!previous.hasNiBLayer()) return fresh
    return mergeNiFeaturesPreservingPrevious(
        previousThemes = previous.notInterestedThemes,
        previousSamples = previous.notInterestedSampleTitles,
        fresh = fresh,
    )
}

/** 保留上轮顺序：去掉已不在 [fresh] 中的样例/主题，再追加 [fresh] 中新增项。 */
internal fun mergeNiFeaturesPreservingPrevious(
    previousThemes: List<String>,
    previousSamples: List<String>,
    fresh: AiProfileNiFeatures,
): AiProfileNiFeatures {
    if (previousThemes.isEmpty() && previousSamples.isEmpty()) return fresh
    val freshSampleKeys = fresh.sampleTitles.map { normalizeNiSampleKey(it) }.toSet()
    val keptSamples = previousSamples
        .filter { normalizeNiSampleKey(it) in freshSampleKeys }
        .take(MAX_SAMPLE_TITLES)
    val keptKeys = keptSamples.map { normalizeNiSampleKey(it) }.toSet()
    val newSamples = fresh.sampleTitles
        .filter { normalizeNiSampleKey(it) !in keptKeys }
    val mergedSamples = (keptSamples + newSamples)
        .distinctBy { normalizeNiSampleKey(it) }
        .take(MAX_SAMPLE_TITLES)

    val freshThemeSet = fresh.themes.toSet()
    val keptThemes = previousThemes.filter { theme ->
        theme in freshThemeSet ||
            mergedSamples.any { sample -> niThemeStillSupported(theme, sample, freshThemeSet) }
    }
    val newThemes = fresh.themes.filter { it !in keptThemes }
    val mergedThemes = (keptThemes + newThemes).take(MAX_THEMES)

    if (mergedThemes.isEmpty() && mergedSamples.isEmpty()) return fresh
    return AiProfileNiFeatures(
        themes = mergedThemes,
        sampleTitles = mergedSamples,
        reasonTypeCounts = fresh.reasonTypeCounts,
        userAnnotatedThemes = fresh.userAnnotatedThemes,
        noteSamples = fresh.noteSamples,
    )
}

private fun normalizeNiSampleKey(title: String): String =
    title.replace('\n', ' ').trim().take(48).lowercase()

private fun niThemeStillSupported(theme: String, sample: String, freshThemes: Set<String>): Boolean {
    if (theme in freshThemes) return true
    val t = theme.trim()
    if (t.isEmpty()) return false
    return sample.contains(t) || t.contains(sample.take(minOf(8, sample.length)))
}

object AiProfileNotInterestedFeatures {
    private val rt get() = InsightStoreGraph.require()


    suspend fun compute(): AiProfileNiFeatures {
        val entries = rt.notInterestedDataStore.getAllEntries()
        if (entries.isEmpty()) return AiProfileNiFeatures(emptyList(), emptyList())
        val links = entries.keys
        val reasonTypeCounts = aggregateReasonTypeCounts(entries)
        val snapshots = rt.notInterestedFeedItemSnapshotStore.getAll()
        val niStore = rt.notInterestedVectorStore
        val vectors = if (niStore.isAvailable()) {
            niStore.getVectorsByIds(links).filterValues { it.isNotEmpty() }
        } else {
            emptyMap()
        }
        val itemsByLink = resolveItemsByLink(links, snapshots)
        val userAnnotatedThemes = extractUserAnnotatedThemes(entries)
        val noteSamples = entries.values
            .mapNotNull { it.note.trim().takeIf { note -> note.isNotBlank() } }
            .distinct()
            .take(MAX_NOTE_SAMPLES)
            .map { it.take(48) }
        val clusteredTitles = if (vectors.size >= MIN_VECTORIZED_NOT_INTERESTED_FOR_SEMANTIC_WEIGHT) {
            clusterFromVectors(links, vectors, itemsByLink)
        } else {
            links.mapNotNull { link ->
                itemsByLink[link]?.title?.trim()?.takeIf { it.isNotBlank() }
            }.distinct()
        }
        return buildFeatures(
            titles = clusteredTitles,
            userAnnotatedThemes = userAnnotatedThemes,
            reasonTypeCounts = reasonTypeCounts,
            noteSamples = noteSamples,
        )
    }

    private fun aggregateReasonTypeCounts(
        entries: Map<String, NotInterestedEntry>,
    ): Map<NotInterestedReasonType, Int> {
        val counts = mutableMapOf<NotInterestedReasonType, Int>()
        entries.values.forEach { entry ->
            entry.reasonTypes.forEach { type ->
                counts[type] = (counts[type] ?: 0) + 1
            }
        }
        return counts
    }

    private suspend fun extractUserAnnotatedThemes(
        entries: Map<String, NotInterestedEntry>,
    ): List<String> {
        val tagToTopic = rt.topicClassificationDataStore.getTagToTopic()
        val favSummaries = rt.favoriteAutoSummaryDataStore.getAll()
        val themes = linkedSetOf<String>()
        for ((link, entry) in entries) {
            if (NotInterestedReasonType.TOPIC in entry.reasonTypes) {
                val tags = favSummaries[link]?.tags.orEmpty()
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                tags.forEach { tag -> themes.add(tag) }
                tags.mapNotNull { tagToTopic[it]?.trim()?.takeIf { t -> t.isNotBlank() } }
                    .forEach { topic -> themes.add(topic) }
            }
            // v14810 优化1：SUBJECT 不再把 RSS 订阅名（item.source）写入画像主题
        }
        return themes.take(MAX_THEMES)
    }

    private suspend fun resolveItemsByLink(
        links: Set<String>,
        snapshots: Map<String, FeedItem>,
    ): Map<String, FeedItem> {
        val result = mutableMapOf<String, FeedItem>()
        for (link in links) {
            val item = snapshots[link]
                ?: rt.feedRepository.getCachedItemByLink(link)
            if (item != null) result[link] = item
        }
        return result
    }

    private fun clusterFromVectors(
        links: Set<String>,
        vectors: Map<String, FloatArray>,
        itemsByLink: Map<String, FeedItem>,
    ): List<String> {
        val ids = vectors.keys.toList()
        val vecs = ids.map { vectors.getValue(it) }
        val n = ids.size
        val parent = IntArray(n) { it }
        fun find(i: Int): Int {
            var x = i
            while (parent[x] != x) x = parent[x]
            return x
        }
        fun union(a: Int, b: Int) {
            val ra = find(a)
            val rb = find(b)
            if (ra != rb) parent[rb] = ra
        }
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                if (cosineSimilarityFloatVectors(vecs[i], vecs[j]) >= CLUSTER_COSINE_THRESHOLD) union(i, j)
            }
        }
        val groups = ids.indices.groupBy { find(it) }
        val reps = groups.values.map { idxs ->
            val groupIds = idxs.map { ids[it] }
            groupIds.min()
        }.sorted()
        return reps.mapNotNull { link ->
            itemsByLink[link]?.title?.trim()?.takeIf { it.isNotBlank() }
        }
    }

    private fun buildFeatures(
        titles: List<String>,
        userAnnotatedThemes: List<String>,
        reasonTypeCounts: Map<NotInterestedReasonType, Int>,
        noteSamples: List<String>,
    ): AiProfileNiFeatures {
        if (titles.isEmpty() && userAnnotatedThemes.isEmpty()) {
            return AiProfileNiFeatures(
                themes = emptyList(),
                sampleTitles = emptyList(),
                reasonTypeCounts = reasonTypeCounts,
                userAnnotatedThemes = userAnnotatedThemes,
                noteSamples = noteSamples,
            )
        }
        val themes = userAnnotatedThemes.take(MAX_THEMES).ifEmpty { emptyList() }
        val sampleTitles = titles.take(MAX_SAMPLE_TITLES).map { it.take(48) }
        return AiProfileNiFeatures(
            themes = themes,
            sampleTitles = sampleTitles,
            reasonTypeCounts = reasonTypeCounts,
            userAnnotatedThemes = userAnnotatedThemes.take(MAX_THEMES),
            noteSamples = noteSamples,
        )
    }
}
