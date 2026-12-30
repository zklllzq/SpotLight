package com.xmankevin.lightspot.data.insight.profile

import com.xmankevin.lightspot.data.llm.prevec.VectorStore
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.InboxTriageDataStore
import com.xmankevin.lightspot.data.prefs.TopicClassificationDataStore

/** 阅读洞察匹配要读的几个库。书房、习惯页、画像任务和对照平均共用这一份。 */
data class ReadingInsightMatchStores(
    val favorites: FavoritesDataStore,
    val favoriteSummaries: FavoriteAutoSummaryDataStore,
    val topicClassification: TopicClassificationDataStore,
    val inboxTriage: InboxTriageDataStore,
    val vectors: VectorStore,
) {
    /** 仍在收藏里、且 AI 收藏摘要成功写出标签的文章。 */
    suspend fun favoriteTagsByLink(): Map<String, List<String>> {
        val favoriteLinks = favorites.getFavoriteLinks()
        return favoriteSummaries.getAll().mapNotNull { (link, entry) ->
            if (link !in favoriteLinks || !entry.hasSuccessfulEnhancePayload()) return@mapNotNull null
            val tags = entry.tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            if (tags.isEmpty()) null else link to tags
        }.toMap()
    }

    /** 只读库里已有的向量，不现场编码。 */
    suspend fun storedVectors(links: Set<String>): Map<String, FloatArray> =
        if (links.isEmpty() || !vectors.isAvailable()) emptyMap() else vectors.getVectorsByIds(links)

    /** 当前分流库里的档位；没有档位的文章不出现。 */
    suspend fun liveTriageLabels(): Map<String, InboxTriageLabelAtRead> =
        inboxTriage.loadTriageLabelsForExport().mapNotNull { (link, raw) ->
            when (raw.uppercase()) {
                "NOW" -> link to InboxTriageLabelAtRead.NOW
                "LATER" -> link to InboxTriageLabelAtRead.LATER
                "SKIP" -> link to InboxTriageLabelAtRead.SKIP
                else -> null
            }
        }.toMap()
}

/** 只装 [facts] 这批阅读用得到的收藏标签、组名和已有向量，不随全部收藏和全部分组一起变大。 */
suspend fun loadReadingInsightMatchInputs(
    stores: ReadingInsightMatchStores,
    facts: List<AiProfileReadingFactRecord>,
    followCentroids: Map<String, FloatArray> = ReadingInsightCentroidStore.current(),
): ReadingInsightMatchInputs {
    val links = facts.mapTo(HashSet()) { it.link }
    return ReadingInsightMatchInputs(
        favoriteLinks = stores.favorites.getFavoriteLinks().filterTo(HashSet()) { it in links },
        favoriteTagsByLink = stores.favoriteTagsByLink().filterKeys { it in links },
        tagToTopic = stores.topicClassification.getTagToTopic(),
        articleVectorsByLink = if (followCentroids.isEmpty()) emptyMap() else stores.storedVectors(links),
        followCentroids = followCentroids,
        heapTitleByLink = loadReadingFactHeapLookup(stores.inboxTriage).namedTitleByLink().filterKeys { it in links },
    )
}

/**
 * 给每个盲点找一篇未收藏、还没读过的文章，和 [blindSpots] 同序。
 * 只有盲点主题自己有对照平均时才去取候选文章的向量。
 */
suspend fun loadReadingInsightFillLinks(
    stores: ReadingInsightMatchStores,
    blindSpots: List<String>,
    cachedItems: List<FeedItem>,
    readLinks: Set<String>,
    favoriteLinks: Set<String>,
    followCentroids: Map<String, FloatArray> = ReadingInsightCentroidStore.current(),
): List<String?> {
    if (blindSpots.isEmpty()) return emptyList()
    val candidates = readingInsightFillCandidateItems(cachedItems, readLinks, favoriteLinks)
    val needles = blindSpotNeedles(blindSpots)
    val centroids = followCentroids.filterKeys { it in needles }
    return readingInsightBlindSpotFillLinks(
        blindSpots = blindSpots,
        candidates = candidates,
        matchInputs = ReadingInsightMatchInputs(
            articleVectorsByLink = if (centroids.isEmpty()) {
                emptyMap()
            } else {
                stores.storedVectors(candidates.mapTo(HashSet()) { it.link })
            },
            followCentroids = centroids,
            heapTitleByLink = loadReadingFactHeapLookup(stores.inboxTriage).namedTitleByLink(),
        ),
    )
}
