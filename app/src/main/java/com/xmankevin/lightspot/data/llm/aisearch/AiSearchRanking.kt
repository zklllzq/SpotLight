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
