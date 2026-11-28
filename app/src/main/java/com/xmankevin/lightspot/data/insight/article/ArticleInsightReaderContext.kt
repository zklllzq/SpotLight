package com.xmankevin.lightspot.data.insight.article
import com.xmankevin.lightspot.data.insight.profile.AiUserProfile
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryDataStore
import com.xmankevin.lightspot.data.prefs.FavoriteAutoSummaryEntry
import com.xmankevin.lightspot.data.prefs.FavoritesDataStore
import com.xmankevin.lightspot.data.prefs.ReadLinksDataStore
import com.xmankevin.lightspot.data.prefs.TopicClassificationDataStore
import com.xmankevin.lightspot.data.source.FeedRepository
import com.xmankevin.lightspot.util.time.formatSummaryGeneratedAtDisplay
import com.xmankevin.lightspot.util.time.getDateLabel
import com.xmankevin.lightspot.util.time.parsePubDateForLabelWithFallback
import com.xmankevin.lightspot.data.insight.profile.AiProfileReadingFactRecord
import com.xmankevin.lightspot.data.insight.profile.AiUserProfileConsumer
import com.xmankevin.lightspot.data.insight.profile.FollowMatchSlice
import com.xmankevin.lightspot.data.insight.profile.filterRecentReadingFactsForInsight
import com.xmankevin.lightspot.data.insight.store.isNearDuplicateInsightText
private data class ArticleInsightPeerReference(
    val item: FeedItem,
    val score: Int,
    val hitSignals: List<String>,
    val favoriteSummary: FavoriteAutoSummaryEntry? = null,
)

/** 与本篇标题/实体可核验重合的最近一条已读（供速览 prompt）。 */
data class ArticleInsightRecentReadMatch(
    val item: FeedItem,
    val readAtLabel: String,
    val hitSignals: List<String>,
)

private fun isStrongEnoughRecentReadEntityMatch(specificSharedTerms: List<String>): Boolean {
    if (specificSharedTerms.isEmpty()) return false
    if (specificSharedTerms.any { it.length >= 4 }) return true
    if (specificSharedTerms.size >= 2) return true
    return specificSharedTerms.single().length >= 3
}
/** 从 B-阅读 facts 中解析与本篇实体重合的最近一条已读（不查 Feed 缓存）。 */
fun resolveEntityMatchedRecentReadFromReadingFacts(
    currentItem: FeedItem,
    facts: List<AiProfileReadingFactRecord>,
    now: Long = System.currentTimeMillis(),
): ArticleInsightRecentReadMatch? {
    val recent = filterRecentReadingFactsForInsight(facts, now)
    if (recent.isEmpty()) return null
    val currentText = stripNewsSiteBoilerplateForPeerMatching("${currentItem.title}\n${currentItem.description}")
    val currentTerms = extractArticleInsightTerms(currentText)
        .filterNot { isLowSpecificityInsightTerm(it) }
    if (currentTerms.isEmpty()) return null
    val best = recent.asSequence()
        .filter { it.link != currentItem.link }
        .mapNotNull { fact ->
            val candidateText = stripNewsSiteBoilerplateForPeerMatching(
                fact.peerMatchText.ifBlank { "${fact.title}\n" },
            )
            if (hasAutomotiveOemBrandDisjointConflict(currentText, candidateText)) return@mapNotNull null
            val candidateTerms = extractArticleInsightTerms(candidateText)
            val sharedTerms = currentTerms.intersect(candidateTerms)
                .filter { it.length >= 2 }
                .sortedByDescending { it.length }
            val specificShared = sharedTerms.filterNot { isLowSpecificityInsightTerm(it) }
            if (!isStrongEnoughRecentReadEntityMatch(specificShared)) return@mapNotNull null
            val stubItem = FeedItem(
                title = fact.title,
                link = fact.link,
                description = fact.peerMatchText,
                source = fact.source,
                pubDate = "",
            )
            ArticleInsightRecentReadMatch(
                item = stubItem,
                readAtLabel = formatSummaryGeneratedAtDisplay(fact.lastReadAtMillis),
                hitSignals = specificShared.take(4),
            ) to fact.lastReadAtMillis
        }
        .maxByOrNull { it.second }
        ?.first
    return best
}
fun resolveEntityMatchedRecentReadForInsight(
    currentItem: FeedItem,
    retainedReadLinks: Map<String, Long>,
    cachedByLink: Map<String, FeedItem>,
): ArticleInsightRecentReadMatch? {
    if (retainedReadLinks.isEmpty()) return null
    val currentText = stripNewsSiteBoilerplateForPeerMatching("${currentItem.title}\n${currentItem.description}")
    val currentTerms = extractArticleInsightTerms(currentText)
        .filterNot { isLowSpecificityInsightTerm(it) }
    if (currentTerms.isEmpty()) return null
    val best = retainedReadLinks.asSequence()
        .filter { (link, _) -> link != currentItem.link }
        .mapNotNull { (link, readTs) ->
            val item = cachedByLink[link] ?: return@mapNotNull null
            val candidateText = stripNewsSiteBoilerplateForPeerMatching("${item.title}\n${item.description}")
            if (hasAutomotiveOemBrandDisjointConflict(currentText, candidateText)) return@mapNotNull null
            val candidateTerms = extractArticleInsightTerms(candidateText)
            val sharedTerms = currentTerms.intersect(candidateTerms)
                .filter { it.length >= 2 }
                .sortedByDescending { it.length }
            val specificShared = sharedTerms.filterNot { isLowSpecificityInsightTerm(it) }
            if (!isStrongEnoughRecentReadEntityMatch(specificShared)) return@mapNotNull null
            ArticleInsightRecentReadMatch(
                item = item,
                readAtLabel = formatSummaryGeneratedAtDisplay(readTs),
                hitSignals = specificShared.take(4),
            ) to readTs
        }
        .maxByOrNull { it.second }
        ?.first
    return best
}
fun buildArticleInsightFollowTerms(
    tagToTopic: Map<String, String>,
    customTopics: Set<String>,
): Set<String> = (customTopics.map { it.trim() } + tagToTopic.keys.map { it.trim() } + tagToTopic.values.map { it.trim() })
    .filter { it.length >= 2 }
    .toSet()
/**
 * 抽 peer 词前剥离 IT 之家等站导语，避免「日消息」「X月X日讯」在多篇稿中误重合。
 */
private fun stripNewsSiteBoilerplateForPeerMatching(text: String): String {
    var s = text
    s = s.replace(Regex("""IT之家\s*\d{1,2}月\d{1,2}日消息"""), " ")
    s = s.replace(Regex("""IT之家\s*\d{1,2}月\d{1,2}日讯"""), " ")
    s = s.replace(Regex("""\d{1,2}月\d{1,2}日消息"""), " ")
    s = s.replace(Regex("""\d{1,2}月\d{1,2}日讯"""), " ")
    return s
}
private fun extractArticleInsightTerms(text: String): Set<String> =
    Regex("""[\u4e00-\u9fff]{2,8}|[A-Za-z0-9][A-Za-z0-9+._-]{1,20}""")
        .findAll(text)
        .map { it.value.trim() }
        .filter { it.length >= 2 }
        .toSet()
private fun matchedArticleInsightSignals(text: String, signals: Set<String>, max: Int = 4): List<String> =
    signals.filter { it.isNotBlank() && text.contains(it, ignoreCase = true) }
        .sortedByDescending { it.length }
        .distinct()
        .take(max)
/** 同类样本候选池：近 3 天本地缓存资讯（按发布时间）+ 同期收藏条目，排除当前篇在 [collectArticleInsightPeerReferences] 内处理。 */
internal fun narrowArticleInsightPeerPool(
    cachedFeedItems: List<FeedItem>,
    favoriteLinks: Set<String>,
    favoriteSummaries: Map<String, FavoriteAutoSummaryEntry>,
    nowMs: Long = System.currentTimeMillis(),
): Triple<List<FeedItem>, Set<String>, Map<String, FavoriteAutoSummaryEntry>> {
    val cutoff = nowMs - ReadLinksDataStore.READ_LINK_INSIGHT_RECENT_MS
    val recentFeed = cachedFeedItems.filter { item ->
        parsePubDateForLabelWithFallback(item.pubDate, nowMs) >= cutoff
    }
    val recentLinkSet = recentFeed.map { it.link }.toSet()
    val recentFavoriteLinks = favoriteLinks.intersect(recentLinkSet)
    val recentFavoriteSummaries = favoriteSummaries.filterKeys { it in recentFavoriteLinks }
    return Triple(recentFeed, recentFavoriteLinks, recentFavoriteSummaries)
}
private fun collectArticleInsightPeerReferences(
    currentItem: FeedItem,
    cachedFeedItems: List<FeedItem>,
    favoriteLinks: Set<String>,
    favoriteSummaries: Map<String, FavoriteAutoSummaryEntry>,
    followTerms: Set<String>,
    peerPoolAnchorMs: Long = System.currentTimeMillis(),
): List<ArticleInsightPeerReference> {
    val (recentFeedItems, recentFavoriteLinks, recentFavoriteSummaries) = narrowArticleInsightPeerPool(
        cachedFeedItems = cachedFeedItems,
        favoriteLinks = favoriteLinks,
        favoriteSummaries = favoriteSummaries,
        nowMs = peerPoolAnchorMs,
    )
    val currentText = stripNewsSiteBoilerplateForPeerMatching("${currentItem.title}\n${currentItem.description}")
    val currentTerms = extractArticleInsightTerms(currentText)
    val currentFollowHits = matchedArticleInsightSignals(currentText, followTerms, max = 6).toSet()
    return recentFeedItems.asSequence()
        .filter { it.link != currentItem.link }
        .mapNotNull { candidate ->
            val candidateText = stripNewsSiteBoilerplateForPeerMatching("${candidate.title}\n${candidate.description}")
            if (hasAutomotiveOemBrandDisjointConflict(currentText, candidateText)) return@mapNotNull null
            val candidateTerms = extractArticleInsightTerms(candidateText)
            val sharedTerms = currentTerms.intersect(candidateTerms).filter { it.length >= 2 }.sortedByDescending { it.length }
            val specificSharedTerms = sharedTerms.filter { !isLowSpecificityInsightTerm(it) }.sortedByDescending { it.length }
            val candidateFollowHits = matchedArticleInsightSignals(candidateText, followTerms, max = 6).toSet()
            val sharedFollowHits = currentFollowHits.intersect(candidateFollowHits).sortedByDescending { it.length }
            val favoriteSummary = recentFavoriteSummaries[candidate.link]
            val favoriteTagHits = favoriteSummary?.tags.orEmpty()
                .map { it.trim() }
                .filter { it.length >= 2 && (currentText.contains(it, ignoreCase = true) || candidateText.contains(it, ignoreCase = true)) }
                .distinct()
            val favoriteTagHitsFiltered = favoriteTagHits.filter { !isLowSpecificityInsightTerm(it) }
            val titleNearDup = isNearDuplicateInsightText(currentItem.title, candidate.title)
            val titleNearDuplicateScore = if (titleNearDup) 5 else 0
            val substantiveFollow = sharedFollowHits.filterNot { isBroadFollowTermForPeerMatching(it) }
            val specTermScore = specificSharedTerms.sumOf { len -> minOf(len.length, 8) }.coerceAtMost(18)
            val score = substantiveFollow.size * 8 + favoriteTagHitsFiltered.size * 4 + specTermScore + titleNearDuplicateScore
            if (score <= 0) return@mapNotNull null
            val isFavoriteCandidate = candidate.link in recentFavoriteLinks
            val strongEnough = isStrongEnoughArticleInsightPeer(
                titleNearDuplicate = titleNearDup,
                sharedFollowHitsAll = sharedFollowHits,
                specificSharedTerms = specificSharedTerms,
                favoriteTagHitsFiltered = favoriteTagHitsFiltered,
                isFavoriteCandidate = isFavoriteCandidate,
            )
            if (!strongEnough) return@mapNotNull null
            val hitSignals = buildList {
                addAll(substantiveFollow)
                addAll(favoriteTagHitsFiltered)
                addAll(specificSharedTerms)
            }.distinct().filterNot { isUnusableInsightComparisonSignal(it) }.take(4)
            ArticleInsightPeerReference(
                item = candidate,
                score = score,
                hitSignals = hitSignals,
                favoriteSummary = if (candidate.link in recentFavoriteLinks) favoriteSummary else null,
            )
        }
        .sortedWith(
            compareByDescending<ArticleInsightPeerReference> { it.score }
                .thenByDescending { it.favoriteSummary != null }
        )
        .take(5)
        .toList()
}
fun buildArticleChangeFallbackLineFromSnapshot(
    currentItem: FeedItem,
    cachedFeedItems: List<FeedItem>,
    favoriteLinks: Set<String>,
    favoriteSummaries: Map<String, FavoriteAutoSummaryEntry>,
    followTerms: Set<String>,
    peerPoolAnchorMs: Long = System.currentTimeMillis(),
): String {
    val peers = collectArticleInsightPeerReferences(
        currentItem = currentItem,
        cachedFeedItems = cachedFeedItems,
        favoriteLinks = favoriteLinks,
        favoriteSummaries = favoriteSummaries,
        followTerms = followTerms,
        peerPoolAnchorMs = peerPoolAnchorMs,
    )
    val favoritePeer = peers.firstOrNull { it.favoriteSummary != null }
    if (favoritePeer != null) {
        val signal = favoritePeer.hitSignals.firstOrNull { !isUnusableInsightComparisonSignal(it) }.orEmpty()
        val summarySnippet = favoritePeer.favoriteSummary?.oneLineSummary?.trim().orEmpty()
        return when {
            signal.isNotBlank() ->
                "相较已收藏《${favoritePeer.item.title.take(14)}》，补充「$signal」新进展".take(40)
            summarySnippet.isNotBlank() ->
                "相较已收藏《${favoritePeer.item.title.take(14)}》，补充${summarySnippet.take(10)}".take(40)
            else -> ""
        }
    }
    val feedPeer = peers.firstOrNull() ?: return ""
    val signal = feedPeer.hitSignals.firstOrNull { !isUnusableInsightComparisonSignal(it) }.orEmpty()
    return when {
        signal.isNotBlank() -> "相较列表里《${feedPeer.item.title.take(14)}》，补充「$signal」变化".take(40)
        else -> ""
    }
}

/** 速览 prompt 中「读者上下文」的组装范围。 */
enum class ArticleInsightReaderContextMode {
    /** B-关注 slice + 近期阅读 + 同类样本（云侧默认；不含 AI 画像 A 层与 B-NI，分流已过滤 NI）。 */
    Full,
    /** 仅 B-关注 slice（端侧速览；不含画像总结与 NI 特征）。 */
    FollowSliceOnly,
}

fun buildArticleInsightReaderContextBlockFromSnapshot(
    currentItem: FeedItem,
    tagToTopic: Map<String, String>,
    customTopics: Set<String>,
    recentReadItems: List<Pair<FeedItem, String>>,
    recentReadHitSignals: List<String> = emptyList(),
    cachedFeedItems: List<FeedItem>,
    favoriteLinks: Set<String>,
    favoriteSummaries: Map<String, FavoriteAutoSummaryEntry>,
    profile: AiUserProfile? = null,
    slice: FollowMatchSlice? = null,
    mode: ArticleInsightReaderContextMode = ArticleInsightReaderContextMode.Full,
    peerPoolAnchorMs: Long = System.currentTimeMillis(),
): String {
    if (mode == ArticleInsightReaderContextMode.FollowSliceOnly) {
        return buildArticleInsightFollowSliceOnlyContextBlock(profile, slice)
    }
    val resolvedSlice = slice
    val followTerms = if (resolvedSlice != null &&
        (resolvedSlice.topicNamesForMatch.isNotEmpty() || resolvedSlice.tagsForMatch.isNotEmpty())
    ) {
        (resolvedSlice.topicNamesForMatch + resolvedSlice.tagsForMatch)
            .map { it.trim() }
            .filter { it.length >= 2 }
            .toSet()
    } else {
        buildArticleInsightFollowTerms(tagToTopic, customTopics)
    }
    val priorityTopics = resolvedSlice?.topicNamesForMatch?.map { it.trim() }?.filter { it.isNotBlank() }?.sorted().orEmpty()
    val priorityTags = resolvedSlice?.tagsForMatch?.map { it.trim() }?.filter { it.isNotBlank() }?.sorted().orEmpty()
    val topicFollowCount = resolvedSlice?.topicFollowCount ?: profile?.followTopicCount ?: 0
    val tagFollowCount = resolvedSlice?.tagFollowCount ?: profile?.followTagMappingCount ?: 0
    val currentText = "${currentItem.title}\n${currentItem.description}"
    val matchedTopics = matchedArticleInsightSignals(currentText, priorityTopics.toSet())
    val matchedTags = matchedArticleInsightSignals(currentText, priorityTags.toSet())
    val matchedFollowFallback = if (matchedTopics.isEmpty() && matchedTags.isEmpty()) {
        matchedArticleInsightSignals(currentText, followTerms, max = 6)
    } else {
        emptyList()
    }
    val peerRefs = collectArticleInsightPeerReferences(
        currentItem = currentItem,
        cachedFeedItems = cachedFeedItems,
        favoriteLinks = favoriteLinks,
        favoriteSummaries = favoriteSummaries,
        followTerms = followTerms,
        peerPoolAnchorMs = peerPoolAnchorMs,
    )
    val favoritePeerRefs = peerRefs.filter { it.favoriteSummary != null }.take(2)
    val feedPeerRefs = peerRefs.filter { it.favoriteSummary == null }.take(3)

    return buildString {
        appendLine("【读者个性化上下文（须用于 relevanceReason / changeSummary；须写可查的具体名词、主题名、标签名、关注数或同类资讯标题，禁止空泛套话）】")
        appendLine("- 主题侧关注数（有效主题名去重）=$topicFollowCount；标签侧关注数（标签—主题映射条数）=$tagFollowCount。")
        if (priorityTopics.isNotEmpty()) {
            appendLine("- 关注度优先主题名（画像/snapshot，输出 relevanceReason 时优先引用）：${priorityTopics.joinToString("、")}")
        }
        if (priorityTags.isNotEmpty()) {
            appendLine("- 关注度优先标签（同上）：${priorityTags.joinToString("、")}")
        }
        if (matchedTopics.isNotEmpty()) {
            appendLine("- 当前资讯命中的关注主题（共${matchedTopics.size}项）：${matchedTopics.joinToString("、")}")
        }
        if (matchedTags.isNotEmpty()) {
            appendLine("- 当前资讯命中的关注标签（共${matchedTags.size}项）：${matchedTags.joinToString("、")}")
        }
        if (matchedFollowFallback.isNotEmpty()) {
            appendLine("- 当前资讯命中的关注词（共${matchedFollowFallback.size}项）：${matchedFollowFallback.joinToString("、")}")
        }
        if (priorityTopics.isEmpty() && priorityTags.isEmpty() && matchedFollowFallback.isEmpty()) {
            appendLine("- （当前无可用 B-关注 slice；relevanceReason 若无法从下文「近期阅读」写具体关系，可填空字符串。）")
        }
        val pubLabel = getDateLabel(currentItem.pubDate).ifBlank { "未知" }
        appendLine("- 本篇资讯日期分组：$pubLabel（可用于「今天」「本轮」等时间锚点，须与标题/摘要事实一致）。")
        appendLine()
        appendLine("【近期阅读（3 天内已读且与本篇标题/实体可核验重合；取命中条目里已读时间最近的一条；若写 relevanceReason 须引用下列标题中的实体词与相对时间）】")
        if (recentReadItems.isEmpty()) {
            appendLine("（3 天内无与本篇标题/实体可核验重合、且本地缓存仍可用的已读条目；请勿编造「昨天读过」等连续性。）")
        } else {
            val (item, whenStr) = recentReadItems.first()
            val src = item.source.trim().take(12)
            val srcPart = if (src.isNotEmpty()) "｜$src" else ""
            val signalPart = recentReadHitSignals.takeIf { it.isNotEmpty() }
                ?.joinToString("、")
                ?.let { "｜重合实体：$it" }
                .orEmpty()
            appendLine("· $whenStr《${item.title.trim().take(48)}》$srcPart$signalPart")
        }
        appendLine()
        appendLine("【资讯列表/已收藏资讯中的同类信息（近 3 天；须用于 changeSummary；若写增量、补充、分歧或延续，必须引用下列标题、标签或一句话摘要线索，禁止凭空比较）】")
        if (feedPeerRefs.isEmpty() && favoritePeerRefs.isEmpty()) {
            appendLine("（当前未找到足够接近的列表/收藏样本；changeSummary 若无可靠比较对象可填空字符串。）")
        } else {
            if (feedPeerRefs.isNotEmpty()) {
                appendLine("- 资讯列表里的同类条目：")
                for (ref in feedPeerRefs) {
                    val signals = ref.hitSignals.joinToString("、").ifBlank { "无明确命中词" }
                    val timeLabel = getDateLabel(ref.item.pubDate).ifBlank { "未知时间" }
                    appendLine("· $timeLabel《${ref.item.title.trim().take(44)}》｜${ref.item.source.trim().take(12)}｜重合线索：$signals")
                }
            }
            if (favoritePeerRefs.isNotEmpty()) {
                appendLine("- 已收藏的同类条目：")
                for (ref in favoritePeerRefs) {
                    val tags = ref.favoriteSummary?.tags.orEmpty().take(4).joinToString("、")
                    val summary = ref.favoriteSummary?.oneLineSummary?.trim().orEmpty().take(36)
                    val tagsPart = tags.takeIf { it.isNotBlank() }?.let { "｜标签：$it" }.orEmpty()
                    val summaryPart = summary.takeIf { it.isNotBlank() }?.let { "｜一句话：$it" }.orEmpty()
                    appendLine("· 已收藏《${ref.item.title.trim().take(44)}》$tagsPart$summaryPart")
                }
            }
        }
        appendLine()
        appendLine("【硬性要求】relevanceReason：若写与关注的关系，必须出现上列 B-关注 slice 中某一主题名或标签原词，并优先结合「主题侧关注数 / 标签侧关注数」或「当前资讯命中的关注主题/标签」来写；若写与阅读史的关系，必须包含上表某条「近期阅读」中的具体产品/事件/话题词与相对时间。")
        appendLine("【硬性要求】changeSummary：仅当「同类信息」中的条目与本文**同一主语/同一公司/同一主题**时可写相对增量，并须引用该条标题或标签中的**具体实体词**；禁止仅因个别高频词重合就对比其他领域文章；若没有可靠比较对象则输出空字符串。")
    }
}

private fun buildArticleInsightFollowSliceOnlyContextBlock(
    profile: AiUserProfile?,
    slice: FollowMatchSlice?,
): String {
    val resolvedSlice = slice
    val priorityTopics = resolvedSlice?.topicNamesForMatch?.map { it.trim() }?.filter { it.isNotBlank() }?.sorted().orEmpty()
    val priorityTags = resolvedSlice?.tagsForMatch?.map { it.trim() }?.filter { it.isNotBlank() }?.sorted().orEmpty()
    val topicFollowCount = resolvedSlice?.topicFollowCount ?: profile?.followTopicCount ?: 0
    val tagFollowCount = resolvedSlice?.tagFollowCount ?: profile?.followTagMappingCount ?: 0
    return buildString {
        appendLine("【读者关注上下文（须用于 relevanceReason；须写可查的主题名、标签名或关注数，禁止空泛套话）】")
        appendLine("- 主题侧关注数=$topicFollowCount；标签侧关注数=$tagFollowCount。")
        if (priorityTopics.isNotEmpty()) {
            appendLine("- 关注度优先主题名（输出 relevanceReason 时优先引用）：${priorityTopics.joinToString("、")}")
        }
        if (priorityTags.isNotEmpty()) {
            appendLine("- 关注度优先标签（同上）：${priorityTags.joinToString("、")}")
        }
        if (priorityTopics.isEmpty() && priorityTags.isEmpty()) {
            appendLine("- （当前无可用 B-关注 slice；relevanceReason 须填空字符串。）")
        }
        appendLine()
        appendLine("【硬性要求】relevanceReason：若写与读者的关系，须引用上列优先主题/标签中的**原词**；否则必须 \"\"。")
        appendLine("【硬性要求】changeSummary：必须精确为 \"\"（端侧速览不提供同类样本，**禁止**输出任何字）。")
    }
}

/**
 * 为单篇 AI 速览提供可核验的读者侧上下文（关注主题/标签原文 + 近期已读标题与时间），
 * 使 relevanceReason / changeSummary 能写出具体名词与时间，而非「和你关注相关」类空话。
 */
suspend fun buildArticleInsightReaderContextBlock(
    currentItem: FeedItem,
    topicClassificationDataStore: TopicClassificationDataStore,
    readLinksDataStore: ReadLinksDataStore,
    feedRepository: FeedRepository,
    favoritesDataStore: FavoritesDataStore,
    favoriteAutoSummaryDataStore: FavoriteAutoSummaryDataStore,
    /**
     * 为 false 时跳过 [ReadLinksDataStore.pruneOldReads]（首页批量速览整批只清理一次时用）；
     * Full 模式「近期阅读」仅读 B-阅读 [AiUserProfile.readingFacts]，不读 ReadLinks。
     */
    pruneExpiredReadLinks: Boolean = true,
    mode: ArticleInsightReaderContextMode = ArticleInsightReaderContextMode.Full,
): String {
    val bundle = AiUserProfileConsumer.resolveForConsumption()
    val profile = bundle.profile
    val slice = bundle.slice
    if (mode == ArticleInsightReaderContextMode.FollowSliceOnly) {
        return buildArticleInsightReaderContextBlockFromSnapshot(
            currentItem = currentItem,
            tagToTopic = emptyMap(),
            customTopics = emptySet(),
            recentReadItems = emptyList(),
            cachedFeedItems = emptyList(),
            favoriteLinks = emptySet(),
            favoriteSummaries = emptyMap(),
            profile = profile,
            slice = slice,
            mode = mode,
        )
    }
    val tagToTopic = topicClassificationDataStore.getTagToTopic()
    val customTopics = topicClassificationDataStore.getCustomTopics()
    val favoriteLinks = favoritesDataStore.getFavoriteLinks()
    val cachedFeedItems = feedRepository.getCachedOnly()
    val favoriteSummaries = favoriteAutoSummaryDataStore.getAll()
    val readingFacts = profile?.readingFacts.orEmpty()
    val recentReadMatch = resolveEntityMatchedRecentReadFromReadingFacts(
        currentItem = currentItem,
        facts = readingFacts,
    )
    val recentReadItems = recentReadMatch?.let { match ->
        listOf(match.item to match.readAtLabel)
    }.orEmpty()
    val recentReadHitSignals = recentReadMatch?.hitSignals.orEmpty()
    return buildArticleInsightReaderContextBlockFromSnapshot(
        currentItem = currentItem,
        tagToTopic = tagToTopic,
        customTopics = customTopics,
        recentReadItems = recentReadItems,
        recentReadHitSignals = recentReadHitSignals,
        cachedFeedItems = cachedFeedItems,
        favoriteLinks = favoriteLinks,
        favoriteSummaries = favoriteSummaries,
        profile = profile,
        slice = slice,
        mode = mode,
    )
}

/** 与 [buildArticleInsightReaderContextBlockFromSnapshot] 同义，供速览 prompt 组装使用。 */
fun toArticleInsightContextBlock(
    currentItem: FeedItem,
    tagToTopic: Map<String, String>,
    customTopics: Set<String>,
    recentReadItems: List<Pair<FeedItem, String>>,
    recentReadHitSignals: List<String> = emptyList(),
    cachedFeedItems: List<FeedItem>,
    favoriteLinks: Set<String>,
    favoriteSummaries: Map<String, FavoriteAutoSummaryEntry>,
    profile: AiUserProfile? = null,
    slice: FollowMatchSlice? = null,
    mode: ArticleInsightReaderContextMode = ArticleInsightReaderContextMode.Full,
    peerPoolAnchorMs: Long = System.currentTimeMillis(),
): String = buildArticleInsightReaderContextBlockFromSnapshot(
    currentItem = currentItem,
    tagToTopic = tagToTopic,
    customTopics = customTopics,
    recentReadItems = recentReadItems,
    recentReadHitSignals = recentReadHitSignals,
    cachedFeedItems = cachedFeedItems,
    favoriteLinks = favoriteLinks,
    favoriteSummaries = favoriteSummaries,
    profile = profile,
    slice = slice,
    mode = mode,
    peerPoolAnchorMs = peerPoolAnchorMs,
)
