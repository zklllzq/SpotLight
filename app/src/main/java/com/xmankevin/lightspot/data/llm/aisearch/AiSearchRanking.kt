package com.xmankevin.lightspot.data.llm.aisearch

/**
 * 方案 B：先按向量分取 top N，再只在子集内做轻量标题加分。
 * 标题加分封顶，禁止把子集外条目翻进结果，也禁止用大额加分压过明显领先的向量第一。
 */
object AiSearchRanking {
    const val TITLE_BOOST_CAP = 0.12f

    fun rerankVectorSubset(
        vectorTop: List<Pair<String, Float>>,
        titleBoostById: Map<String, Float>,
    ): List<String> {
        if (vectorTop.isEmpty()) return emptyList()
        return vectorTop
            .map { (id, score) ->
                val boost = (titleBoostById[id] ?: 0f).coerceIn(0f, TITLE_BOOST_CAP)
                id to (score + boost)
            }
            .sortedByDescending { it.second }
            .map { it.first }
    }

    fun resolveSkippingBrokenHits(
        rankedIds: List<String>,
        resolve: (String) -> Boolean,
    ): List<String> = rankedIds.filter(resolve)

    /**
     * 相关度门：标题命中原句或实体别名，或向量分达到无标题命中门槛，才留下。
     * 正文里顺带出现品牌/泛化扩展词不算标题命中。不够 [topN] 条就少显示，不用弱相关条目凑数。
     */
    fun filterByRelevanceFloor(
        rankedIds: List<String>,
        scoreById: Map<String, Float>,
        lexicalHit: (String) -> Boolean,
        topN: Int = 20,
    ): List<String> {
        if (rankedIds.isEmpty()) return emptyList()
        val topScore = rankedIds.maxOf { scoreById[it] ?: 0f }
        return rankedIds.filter { id ->
            val score = scoreById[id] ?: 0f
            val lexical = lexicalHit(id)
            when {
                lexical && score >= LEXICAL_HARD_FLOOR -> true
                !lexical && score >= maxOf(VECTOR_KEEP_WITHOUT_LEXICAL, topScore - VECTOR_RELATIVE_SLACK) -> true
                else -> false
            }
        }.take(topN.coerceAtLeast(1))
    }

    const val LEXICAL_HARD_FLOOR = 0.30f
    const val VECTOR_KEEP_WITHOUT_LEXICAL = 0.50f
    const val VECTOR_RELATIVE_SLACK = 0.15f
}

fun resolveAiSearchResultMode(
    dispatch: AiSearchDispatch,
    usedKeywordFallback: Boolean,
    queryExpansionParticipated: Boolean,
): AiSearchResultMode {
    if (usedKeywordFallback) return AiSearchResultMode.KEYWORD
    return when (dispatch) {
        AiSearchDispatch.RUN_NOW_CLOUD -> AiSearchResultMode.CLOUD
        AiSearchDispatch.RUN_NOW_EMBED -> AiSearchResultMode.ON_DEVICE_SEMANTIC
        AiSearchDispatch.RUN_NOW_FULL ->
            if (queryExpansionParticipated) AiSearchResultMode.ON_DEVICE_ENHANCED
            else AiSearchResultMode.ON_DEVICE_SEMANTIC
    }
}

fun historyModeWithoutMarker(): AiSearchResultMode = AiSearchResultMode.ON_DEVICE_SEMANTIC
