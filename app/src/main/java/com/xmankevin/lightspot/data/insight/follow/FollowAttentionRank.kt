package com.xmankevin.lightspot.data.insight.follow

import com.xmankevin.lightspot.data.insight.profile.FollowAttentionMatchSnapshot
import com.xmankevin.lightspot.data.insight.store.INBOX_TRIAGE_MATCH_TAGS_MAX
import com.xmankevin.lightspot.data.insight.store.INBOX_TRIAGE_MATCH_TOPICS_MAX
import com.xmankevin.lightspot.data.insight.store.InsightStoreGraph
import com.xmankevin.lightspot.data.insight.store.selectTopTagsOrderedByAttention
import com.xmankevin.lightspot.data.insight.store.selectTopTopicsOrderedByAttention
import com.xmankevin.lightspot.data.insight.store.sortTagsByAttention
import com.xmankevin.lightspot.data.insight.store.sortTopicsByAttention
/**
 * Top10/20 关注度排序（收藏 mention 口径）；供画像 B-关注 与 AI 主题 snapshot 共用。
 */
object FollowAttentionRank {
    private val rt get() = InsightStoreGraph.require()


    suspend fun computeRankInputs(): RankInputs {
        val topicDs = rt.topicClassificationDataStore
        val tagToTopic = topicDs.getTagToTopic()
        val customTopics = topicDs.getCustomTopics()
        val hiddenTags = topicDs.getHiddenTags()
        val favoriteLinks = rt.favoritesDataStore.getFavoriteLinks()
        val summaryTagsByLink = rt.favoriteAutoSummaryDataStore.getAll().mapValues { it.value.tags }
        val tagMentionCounts = buildTagMentionCountsFromFavoriteSummaries(
            summaryTagsByLink,
            favoriteLinks,
            hiddenTags,
        )
        val allTopicNames = (customTopics.map { it.trim() } + tagToTopic.values.map { it.trim() })
            .filter { it.isNotBlank() }
            .distinct()
        return RankInputs(
            tagToTopic = tagToTopic,
            customTopics = customTopics,
            hiddenTags = hiddenTags,
            tagMentionCounts = tagMentionCounts,
            allTopicNames = allTopicNames,
            topicFollowCount = allTopicNames.size,
            tagFollowCount = tagToTopic.size,
        )
    }

    suspend fun computeForProfile(): Pair<List<String>, List<String>> {
        val inputs = computeRankInputs()
        val topTopics = selectTopTopicsOrderedByAttention(
            allTopicNames = inputs.allTopicNames,
            tagToTopic = inputs.tagToTopic,
            customTopics = inputs.customTopics,
            hiddenTags = inputs.hiddenTags,
            tagMentionCounts = inputs.tagMentionCounts,
            max = INBOX_TRIAGE_MATCH_TOPICS_MAX,
        )
        val topTags = selectTopTagsOrderedByAttention(
            candidateTags = inputs.tagToTopic.keys,
            hiddenTags = inputs.hiddenTags,
            tagMentionCounts = inputs.tagMentionCounts,
            max = INBOX_TRIAGE_MATCH_TAGS_MAX,
        )
        return topTopics to topTags
    }

    fun orderTopicsForDisplay(
        topics: List<String>,
        inputs: RankInputs,
    ): List<String> = sortTopicsByAttention(
        topics = topics,
        tagToTopic = inputs.tagToTopic,
        customTopics = inputs.customTopics,
        hiddenTags = inputs.hiddenTags,
        tagMentionCounts = inputs.tagMentionCounts,
    )

    fun orderTagsForDisplay(
        tags: List<String>,
        inputs: RankInputs,
    ): List<String> = sortTagsByAttention(
        tags = tags,
        hiddenTags = inputs.hiddenTags,
        tagMentionCounts = inputs.tagMentionCounts,
    )

    suspend fun refreshTopicSnapshot(): FollowAttentionMatchSnapshot {
        val inputs = computeRankInputs()
        val (topTopics, topTags) = computeForProfile()
        val snapshot = FollowAttentionMatchSnapshot(
            topFollowTopics = topTopics,
            topFollowTags = topTags,
            followTopicCount = inputs.topicFollowCount,
            followTagMappingCount = inputs.tagFollowCount,
            updatedAtMillis = System.currentTimeMillis(),
        )
        rt.topicClassificationDataStore.setFollowAttentionMatchSnapshot(snapshot)
        syncProfileFollowLayerFromRank(
            snapshot = snapshot,
            topTopics = topTopics,
            topTags = topTags,
            topicCount = inputs.topicFollowCount,
            tagCount = inputs.tagFollowCount,
        )
        return snapshot
    }

    data class RankInputs(
        val tagToTopic: Map<String, String>,
        val customTopics: Set<String>,
        val hiddenTags: Set<String>,
        val tagMentionCounts: Map<String, Int>,
        val allTopicNames: List<String>,
        val topicFollowCount: Int,
        val tagFollowCount: Int,
    )
}

private fun buildTagMentionCountsFromFavoriteSummaries(
    summaryTagsByLink: Map<String, List<String>>,
    favoriteLinks: Set<String>,
    hiddenTags: Set<String>,
): Map<String, Int> {
    val mentionCounts = mutableMapOf<String, Int>()
    for ((link, tags) in summaryTagsByLink) {
        if (link !in favoriteLinks) continue
        for (tag in tags) {
            if (tag in hiddenTags) continue
            val t = tag.trim()
            if (t.isBlank()) continue
            mentionCounts[t] = (mentionCounts[t] ?: 0) + 1
        }
    }
    return mentionCounts
}
