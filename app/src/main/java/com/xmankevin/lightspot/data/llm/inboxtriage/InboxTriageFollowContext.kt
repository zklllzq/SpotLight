package com.xmankevin.lightspot.data.llm.inboxtriage

import com.xmankevin.lightspot.data.insight.profile.AiUserProfileConsumer
import com.xmankevin.lightspot.data.insight.profile.FollowMatchSlice
import com.xmankevin.lightspot.data.insight.triage.compactInboxTriageHeapLabel
import com.xmankevin.lightspot.data.llm.orchestration.AiRunnerRuntime
import com.xmankevin.lightspot.data.model.FeedItem

/**
 * 分流一轮开跑前读入的上下文：读者画像关注切片（喂 prompt / 软推桶位）与专题目录种子（已关注主题 / 既有堆）。
 * 只读 DataStore 与画像消费者，不调模型；端云两条流水线共用。
 */

internal data class TriageFollowPromptContext(
    val profile: com.xmankevin.lightspot.data.insight.profile.AiUserProfile?,
    val slice: FollowMatchSlice,
) {
    fun toPromptBlock(): String = AiUserProfileConsumer.toTriagePromptBlock(profile, slice)
    fun scoreFeedItem(item: FeedItem): Int = AiUserProfileConsumer.scoreFollowMatch(item, slice)
    val topicFollowCount: Int get() = slice.topicFollowCount
    val tagFollowCount: Int get() = slice.tagFollowCount
}

internal suspend fun resolveTriageFollowForPrompt(): TriageFollowPromptContext {
    val bundle = AiUserProfileConsumer.resolveForConsumption()
    return TriageFollowPromptContext(bundle.profile, bundle.slice)
}

internal suspend fun loadInboxTriageFollowedCatalog(
    rt: AiRunnerRuntime,
    reuseExistingHeaps: Boolean,
): List<InboxTriageTopicEntry> {
    val titles = runCatching {
        rt.topicClassificationDataStore.getCustomTopics()
    }.getOrElse { emptySet() }
    val heaps = if (reuseExistingHeaps) {
        runCatching { rt.inboxTriageDataStore.loadHomeHeapRecords() }.getOrElse { emptyList() }
    } else {
        emptyList()
    }
    return seedTopicCatalogFromFollowedTitles(titles, heaps)
}

/**
 * 增量分流沿用既有堆作种子；重新分流（[reuseExisting] = false）不沿用既有堆，
 * 但合并规则两头的组始终进种子，保证重新分流后合并规则仍能认到组。
 */
internal suspend fun loadInboxTriageHeapSeedCatalog(
    rt: AiRunnerRuntime,
    reuseExisting: Boolean,
): List<InboxTriageTopicEntry> {
    val rules = runCatching { rt.inboxTriageDataStore.getUserRules() }.getOrElse {
        com.xmankevin.lightspot.data.insight.triage.InboxTriageUserRules.Empty
    }
    val existing = if (reuseExisting) {
        seedTopicCatalogFromHeapRecords(
            runCatching { rt.inboxTriageDataStore.loadHomeHeapRecords() }.getOrElse { emptyList() },
        )
    } else {
        emptyList()
    }
    val lockLead = rules.lockedHeapTitles.mapNotNull { lock ->
        val id = lock.heapId.trim()
        val title = lock.title.trim()
        if (id.isEmpty() || title.isEmpty() || id == com.xmankevin.lightspot.data.insight.triage.UNCATEGORIZED_HEAP_ID) {
            null
        } else {
            InboxTriageTopicEntry(id, title)
        }
    }
    val lead = unionInboxTriageTopicCatalogPreservingLead(lockLead, existing)
    val mergeSeeds = seedTopicCatalogFromMergeRules(rules.merges)
    if (mergeSeeds.isEmpty()) return lead
    val ids = lead.mapTo(HashSet()) { it.heapId.trim() }
    val titles = lead.mapTo(HashSet()) { compactInboxTriageHeapLabel(it.title) }
    val extra = mergeSeeds.filter { entry ->
        val titleKey = compactInboxTriageHeapLabel(entry.title)
        titleKey.isNotEmpty() && ids.add(entry.heapId) && titles.add(titleKey)
    }
    return lead + extra
}
