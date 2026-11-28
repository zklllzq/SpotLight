package com.xmankevin.lightspot.data.insight.topic
import com.xmankevin.lightspot.data.llm.engine.OnDeviceEmbedding
import com.xmankevin.lightspot.data.llm.summary.SummaryInferenceStages
import com.xmankevin.lightspot.data.llm.prevec.VectorStore
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.util.time.parsePubDateForLabel
/**
 * 统一主题加权选材：关键词 OR + KNN 并集，按相关度 + 时间排序后 cap 截断。
 * 多文摘要（每日 / 7 天 / 收藏）与话题播客共用。
 *
 * - keyword OR 仅认 [tokens]（收藏摘要决策 B：聚合标签不进 OR）
 * - [embedExtraTerms] 仅进入 embed query（如收藏 aggregatedFavoriteTags）
 * - encode 失败时回退纯关键词
 */
object TopicSourceMatcher {

    private const val KNN_K = 50
    private const val EMBED_QUERY_MAX = 1500
    /** 仅关键词命中、无 KNN 分数时的排序权重（排在有 KNN 分数的结果之后）。 */
    private const val KEYWORD_ONLY_RANK = 0f

    suspend fun canUseEmbeddingKnn(vectorStore: VectorStore, embedding: OnDeviceEmbedding): Boolean =
        vectorStore.isAvailable() &&
            vectorStore.getDimension() > 0 &&
            embedding.isLoaded()

    fun normalizeTokens(tokens: List<String>): List<String> =
        tokens.map { it.trim() }.filter { it.length >= 2 }.distinctBy { it.lowercase() }

    fun parseMatchTokensFromQuery(query: String): List<String> =
        normalizeTokens(query.split(Regex("[\\s,，、]+")))

    fun parseMatchTokensFromQueryAndTags(query: String, tags: List<String>?): List<String> {
        val fromQuery = query.split(Regex("[\\s,，、]+"))
            .map { it.trim() }
            .filter { it.length >= 2 }
        val fromTags = tags.orEmpty().map { it.trim() }.filter { it.isNotBlank() }
        return normalizeTokens(fromQuery + fromTags)
    }

    fun buildEmbedQuery(matchTokens: List<String>, embedExtraTerms: List<String> = emptyList()): String =
        normalizeTokens(matchTokens + embedExtraTerms).joinToString(" ").take(EMBED_QUERY_MAX)

    fun keywordMatches(item: FeedItem, tokens: List<String>): Boolean {
        if (tokens.isEmpty()) return false
        val haystack = "${item.title}\n${item.description}"
        return tokens.any { token -> haystack.contains(token, ignoreCase = true) }
    }

    private fun rankKeywordMatches(keywordMatched: List<FeedItem>, cap: Int): List<FeedItem> =
        keywordMatched
            .sortedByDescending { parsePubDateForLabel(it.pubDate) }
            .take(cap)

    private fun mergeKeywordAndKnn(
        keywordMatched: List<FeedItem>,
        knnResults: List<Pair<String, Float>>,
        candidates: List<FeedItem>,
        cap: Int,
    ): List<FeedItem> {
        val scoreByLink = knnResults.associate { it.first to it.second }
        val knnLinks = knnResults.map { it.first }.toSet()
        val keywordLinks = keywordMatched.map { it.link }.toSet()
        val mergedLinks = (keywordLinks + knnLinks).toSet()
        if (mergedLinks.isEmpty()) return emptyList()
        val byLink = candidates.associateBy { it.link }
        return mergedLinks.mapNotNull { link -> byLink[link] }
            .sortedWith(
                compareByDescending<FeedItem> { item ->
                    scoreByLink[item.link]
                        ?: if (item.link in keywordLinks) KEYWORD_ONLY_RANK else -1f
                }.thenByDescending { parsePubDateForLabel(it.pubDate) },
            )
            .take(cap)
    }

    suspend fun select(
        candidates: List<FeedItem>,
        tokens: List<String>,
        embedExtraTerms: List<String> = emptyList(),
        vectorStore: VectorStore,
        embedding: OnDeviceEmbedding,
        cap: Int,
        stageRecorder: ((stageId: String, label: String, durationMs: Long) -> Unit)? = null,
    ): List<FeedItem> {
        if (candidates.isEmpty() || cap <= 0) return emptyList()
        val normalized = normalizeTokens(tokens)
        if (normalized.isEmpty()) return emptyList()

        val keywordMatched = candidates.filter { keywordMatches(it, normalized) }
        if (!canUseEmbeddingKnn(vectorStore, embedding)) {
            val keywordStartedAt = System.currentTimeMillis()
            val ranked = rankKeywordMatches(keywordMatched, cap)
            stageRecorder?.invoke(
                SummaryInferenceStages.STAGE_SOURCE_SELECTION,
                SummaryInferenceStages.LABEL_SOURCE_SELECTION,
                (System.currentTimeMillis() - keywordStartedAt).coerceAtLeast(1L),
            )
            return ranked
        }

        val embedQuery = buildEmbedQuery(normalized, embedExtraTerms)
        val encodeStartedAt = System.currentTimeMillis()
        val queryVector = embedding.encode(embedQuery)
        if (queryVector == null) {
            stageRecorder?.invoke(
                SummaryInferenceStages.STAGE_SOURCE_SELECTION,
                SummaryInferenceStages.LABEL_SOURCE_SELECTION,
                (System.currentTimeMillis() - encodeStartedAt).coerceAtLeast(1L),
            )
            return rankKeywordMatches(keywordMatched, cap)
        }
        stageRecorder?.invoke(
            SummaryInferenceStages.STAGE_EMBED_ENCODE,
            SummaryInferenceStages.LABEL_EMBED_ENCODE,
            (System.currentTimeMillis() - encodeStartedAt).coerceAtLeast(1L),
        )

        val knnStartedAt = System.currentTimeMillis()
        val knnResults = vectorStore.search(queryVector, KNN_K.coerceAtLeast(cap))
        stageRecorder?.invoke(
            SummaryInferenceStages.STAGE_EMBED_KNN,
            SummaryInferenceStages.LABEL_EMBED_KNN,
            (System.currentTimeMillis() - knnStartedAt).coerceAtLeast(1L),
        )

        return mergeKeywordAndKnn(keywordMatched, knnResults, candidates, cap)
    }
}
