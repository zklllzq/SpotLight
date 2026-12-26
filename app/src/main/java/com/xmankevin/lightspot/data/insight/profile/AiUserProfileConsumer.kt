package com.xmankevin.lightspot.data.insight.profile
import com.xmankevin.lightspot.data.model.FeedItem

import com.xmankevin.lightspot.data.insight.article.isLowSpecificityInsightTerm
import com.xmankevin.lightspot.data.insight.follow.FollowAttentionRank
import com.xmankevin.lightspot.data.insight.store.INBOX_TRIAGE_MATCH_TAGS_MAX
import com.xmankevin.lightspot.data.insight.store.INBOX_TRIAGE_MATCH_TOPICS_MAX
import com.xmankevin.lightspot.data.insight.store.InsightStoreGraph
import com.xmankevin.lightspot.data.insight.store.articleInsightRelevanceEligibleForDisplay
import com.xmankevin.lightspot.data.insight.store.filterEligibleFollowTopicsForRanking
import com.xmankevin.lightspot.data.insight.triage.computeNotInterestedSemanticAffinityByLink
/** 纯函数：profile / snapshot / rank 计数 → effectiveSlice（单测与 mock DataStore 共用）。 */
internal fun effectiveSliceFromSources(
    profile: AiUserProfile?,
    snapshot: FollowAttentionMatchSnapshot?,
    rankTopicCount: Int,
    rankTagCount: Int,
): FollowMatchSlice {
    if (profile != null && profile.hasFollowBLayer()) {
        return AiUserProfileConsumer.followMatchSliceFromProfile(profile)
    }
    if (snapshot != null &&
        (snapshot.topFollowTopics.isNotEmpty() || snapshot.topFollowTags.isNotEmpty())
    ) {
        return FollowMatchSlice(
            topicNamesForMatch = filterEligibleFollowTopicsForRanking(snapshot.topFollowTopics).toSet(),
            tagsForMatch = snapshot.topFollowTags.toSet(),
            topicFollowCount = snapshot.followTopicCount,
            tagFollowCount = snapshot.followTagMappingCount,
        )
    }
    return FollowMatchSlice(
        topicNamesForMatch = emptySet(),
        tagsForMatch = emptySet(),
        topicFollowCount = profile?.followTopicCount?.takeIf { it > 0 } ?: rankTopicCount,
        tagFollowCount = profile?.followTagMappingCount?.takeIf { it > 0 } ?: rankTagCount,
    )
}

/** 一次 IO：profile + 已解析 slice + 各业务开关（H0 消费包）。 */
data class AiProfileConsumptionBundle(
    val profile: AiUserProfile?,
    val slice: FollowMatchSlice,
    val useNiVectorAffinity: Boolean,
    val useReadLaterFollowAndNiExtras: Boolean,
) {
    fun relevanceAnchors(
        tagToTopic: Map<String, String>,
        customTopics: Set<String>,
    ): Pair<Map<String, String>, Set<String>> =
        AiUserProfileConsumer.relevanceAnchorTerms(profile, slice, tagToTopic, customTopics)
}

object AiUserProfileConsumer {
    private val rt get() = InsightStoreGraph.require()


    suspend fun loadProfile(): AiUserProfile? =
        rt.aiUserProfileDataStore.getProfile()

    suspend fun resolveForConsumption(): AiProfileConsumptionBundle {
        val profile = loadProfile()
        val slice = resolveEffectiveSlice(profile)
        return AiProfileConsumptionBundle(
            profile = profile,
            slice = slice,
            useNiVectorAffinity = shouldComputeNiVectorAffinityForInboxTriage(profile),
            useReadLaterFollowAndNiExtras = profile == null,
        )
    }

    /**
     * effectiveSlice：B-关注 非空 → 画像；否则 → 快照；再无 → 仅 C。
     */
    internal suspend fun resolveEffectiveSlice(profile: AiUserProfile?): FollowMatchSlice {
        val snapshot = rt.topicClassificationDataStore.getFollowAttentionMatchSnapshot()
        val needsRankFallback = (profile == null || !profile.hasFollowBLayer()) &&
            (
                snapshot == null ||
                    (snapshot.topFollowTopics.isEmpty() && snapshot.topFollowTags.isEmpty())
                )
        val rank = if (needsRankFallback) FollowAttentionRank.computeRankInputs() else null
        return effectiveSliceFromSources(
            profile = profile,
            snapshot = snapshot,
            rankTopicCount = rank?.topicFollowCount ?: 0,
            rankTagCount = rank?.tagFollowCount ?: 0,
        )
    }

    internal fun followMatchSliceFromProfile(profile: AiUserProfile): FollowMatchSlice =
        FollowMatchSlice(
            topicNamesForMatch = filterEligibleFollowTopicsForRanking(profile.topFollowTopics).toSet(),
            tagsForMatch = profile.topFollowTags.toSet(),
            topicFollowCount = profile.followTopicCount,
            tagFollowCount = profile.followTagMappingCount,
        )

    suspend fun resolveFollowMatchSliceForReadLaterGrouping(): FollowMatchSlice =
        resolveForConsumption().slice

    suspend fun resolveReadLaterSortPromptExtras(items: List<FeedItem>): ReadLaterSortPromptExtras {
        val bundle = resolveForConsumption()
        val itemLinks = items.map { it.link }.toSet()
        if (!bundle.useReadLaterFollowAndNiExtras) {
            return ReadLaterSortPromptExtras(
                followBlock = toTriagePromptBlock(bundle.profile, bundle.slice),
                notInterestedLinks = emptySet(),
                affinityByLink = emptyMap(),
            )
        }
        val notInterestedLinks = rt.notInterestedDataStore.getNotInterestedLinks()
        val affinity = if (bundle.useNiVectorAffinity) {
            runCatching {
                computeNotInterestedSemanticAffinityByLink(
                    rt.vectorStore,
                    rt.notInterestedVectorStore,
                    notInterestedLinks,
                    itemLinks,
                )
            }.getOrElse { emptyMap() }
        } else {
            emptyMap()
        }
        return ReadLaterSortPromptExtras(
            followBlock = toTriagePromptBlock(null, bundle.slice),
            notInterestedLinks = notInterestedLinks,
            affinityByLink = affinity,
        )
    }

    fun shouldComputeNiVectorAffinityForInboxTriage(profile: AiUserProfile?): Boolean =
        profile == null || !profile.hasNiBLayer()

    suspend fun resolveInboxTriageNiAffinityByLink(
        notInterestedLinks: Set<String>,
        feedLinks: Set<String>,
    ): Map<String, Float> {
        val bundle = resolveForConsumption()
        if (!bundle.useNiVectorAffinity) return emptyMap()
        return runCatching {
            computeNotInterestedSemanticAffinityByLink(
                rt.vectorStore,
                rt.notInterestedVectorStore,
                notInterestedLinks,
                feedLinks,
            )
        }.getOrElse { emptyMap() }
    }

    fun toTriagePromptBlock(profile: AiUserProfile?, slice: FollowMatchSlice): String = buildString {
        appendLine("【读者关注主题（来自「关注主题」设置，须据此判断 NOW/LATER/SKIP，禁止脱离该背景随意乱分）】")
        appendLine("- 全量配置：有效主题名去重=${slice.topicFollowCount}；标签—主题映射条数=${slice.tagFollowCount}。")
        if (profile?.hasReaderSummary() == true) {
            appendLine("- 读者画像总结：${profile.readerSummary.take(400)}")
        }
        if (profile?.hasNiBLayer() == true) {
            val themes = profile.notInterestedThemes.joinToString("、")
            val samples = profile.notInterestedSampleTitles.take(4).joinToString("；") { it.take(24) }
            if (themes.isNotBlank()) appendLine("- 排斥信号（主题概括）：$themes")
            if (samples.isNotBlank()) appendLine("- 排斥样例（不感兴趣标题）：$samples")
        } else if (profile == null) {
            appendLine("- （读者画像总结尚未生成，仍可按下列主题/标签匹配。）")
        }
        val profileHasSummary = profile?.hasReaderSummary() == true
        if (!profileHasSummary) {
            val topicsLine = slice.topicNamesForMatch.filter { it.isNotBlank() }.sorted().joinToString("、")
            val tagsLine = slice.tagsForMatch.filter { it.isNotBlank() }.sorted().joinToString("、")
            if (topicsLine.isNotBlank()) {
                appendLine("- 关注度优先主题名（至多 ${INBOX_TRIAGE_MATCH_TOPICS_MAX} 个）：$topicsLine")
            }
            if (tagsLine.isNotBlank()) {
                appendLine("- 关注度优先标签（至多 ${INBOX_TRIAGE_MATCH_TAGS_MAX} 个）：$tagsLine")
            }
            if (slice.topicFollowCount == 0 && slice.tagFollowCount == 0) {
                appendLine("（当前尚未配置关注主题与标签；请仅依据标题、摘要与来源判断阅读紧迫度。）")
            }
        }
        appendLine()
        appendLine("分流规则（必须遵守）：")
        appendLine("- NOW：与上述主题/标签有明显关联或时效性极强；")
        appendLine("- LATER：与关注有一定关联或确有阅读价值，但可安全推迟（勿把无关泛讯塞进 LATER）；")
        appendLine("- SKIP：与关注无明显交集、泛资讯、重复报道、今日不必看，或与排斥信号/不感兴趣样本高度相近。")
        if (profile?.hasReaderSummary() == true) {
            appendLine("- 分流须与「读者画像总结」中的阅读习惯/深度/分流一致性描述协调，禁止明显矛盾（如总结称常 SKIP 某类却将同类标 NOW）。")
        }
        if (profile?.hasReadingFactsLayer() == true && profile.hasReaderSummary()) {
            val since = System.currentTimeMillis() - READING_FACT_PROMPT_WINDOW_MS
            val recentCount = profile.readingFacts.count { it.lastReadAtMillis >= since }
            if (recentCount > 0) {
                appendLine("- 近 7 天有效阅读记录 $recentCount 条（已纳入画像总结，勿重复罗列标题）。")
            }
        }
    }

    fun scoreFollowMatch(item: FeedItem, slice: FollowMatchSlice): Int {
        val hay = (item.title + "\n" + item.description).replace('\n', ' ')
        var score = 0
        val needles = (slice.topicNamesForMatch + slice.tagsForMatch)
            .map { it.trim() }
            .filter { it.length >= 2 }
            .toSet()
        for (n in needles) {
            if (hay.contains(n)) score += 2
        }
        return score
    }

    fun matchedFollowSignals(item: FeedItem, slice: FollowMatchSlice): Pair<List<String>, List<String>> {
        val hay = (item.title + "\n" + item.description).replace('\n', ' ')
        val topics = slice.topicNamesForMatch.map { it.trim() }.filter { it.length >= 2 }.distinct()
        val tags = slice.tagsForMatch.map { it.trim() }.filter { it.length >= 2 }.distinct()
        val hitTopics = topics.filter { hay.contains(it) }.take(2)
        val hitTags = tags.filter { hay.contains(it) }.take(2)
        return hitTopics to hitTags
    }

    fun buildDataBackedReasonLine(item: FeedItem, slice: FollowMatchSlice): String {
        val (hitTopics, hitTags) = matchedFollowSignals(item, slice)
        return when {
            hitTopics.isNotEmpty() -> "主题「${hitTopics.joinToString("、")}」".take(28)
            hitTags.isNotEmpty() -> "标签「${hitTags.joinToString("、")}」".take(28)
            else -> ""
        }
    }

    fun relevanceAnchorTerms(
        profile: AiUserProfile?,
        slice: FollowMatchSlice,
        tagToTopic: Map<String, String>,
        customTopics: Set<String>,
    ): Pair<Map<String, String>, Set<String>> {
        val hasSliceAnchors = slice.topicNamesForMatch.isNotEmpty() || slice.tagsForMatch.isNotEmpty()
        if (!hasSliceAnchors) {
            return tagToTopic to customTopics
        }
        val topics = slice.topicNamesForMatch.map { it.trim() }.filter { it.length >= 2 }
        val tags = slice.tagsForMatch.map { it.trim() }.filter { it.length >= 2 }
        val syntheticTagToTopic = tags.associateWith { tag ->
            tagToTopic[tag]?.trim().orEmpty().ifBlank { tag }
        }
        val topicValues = tagToTopic.values.map { it.trim() }.filter { it.isNotBlank() }.toSet()
        val syntheticCustom = topics.filter { topic ->
            topic !in topicValues && topic !in tags
        }.toSet()
        return syntheticTagToTopic to syntheticCustom
    }

    suspend fun relevanceAnchorsForUi(
        tagToTopic: Map<String, String>,
        customTopics: Set<String>,
    ): Pair<Map<String, String>, Set<String>> {
        val bundle = resolveForConsumption()
        val hasSliceAnchors =
            bundle.slice.topicNamesForMatch.isNotEmpty() || bundle.slice.tagsForMatch.isNotEmpty()
        if (!hasSliceAnchors) {
            return tagToTopic to customTopics
        }
        return relevanceAnchorTerms(bundle.profile, bundle.slice, tagToTopic, customTopics)
    }

    fun articleInsightRelevanceEligible(
        item: FeedItem,
        profile: AiUserProfile?,
        slice: FollowMatchSlice,
        tagToTopic: Map<String, String>,
        customTopics: Set<String>,
    ): Boolean {
        val hay = (item.title + item.description).replace('\n', ' ')
        val hasSliceAnchors = slice.topicNamesForMatch.isNotEmpty() || slice.tagsForMatch.isNotEmpty()
        if (hasSliceAnchors) {
            val topicNames = slice.topicNamesForMatch.map { it.trim() }.filter { it.length >= 2 }.distinct()
            val tags = slice.tagsForMatch.map { it.trim() }.filter { it.length >= 2 }
            val matchedTopics = topicNames.filter { hay.contains(it) && !isLowSpecificityInsightTerm(it) }
            val matchedTags = tags.filter { hay.contains(it) && !isLowSpecificityInsightTerm(it) }
            val all = matchedTopics + matchedTags
            if (all.isEmpty()) return false
            if (all.any { it.length >= 4 }) return true
            if (all.size >= 2) return true
            return all.single().length >= 3
        }
        return articleInsightRelevanceEligibleForDisplay(item, tagToTopic, customTopics)
    }
}
