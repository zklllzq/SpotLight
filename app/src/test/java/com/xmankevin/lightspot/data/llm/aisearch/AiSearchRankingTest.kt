package com.xmankevin.lightspot.data.llm.aisearch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AiSearchRankingTest {

    @Test
    fun title_boost_cannot_overturn_clear_vector_leader_or_add_outside_subset() {
        val ranked = AiSearchRanking.rerankVectorSubset(
            vectorTop = listOf("vec-first" to 0.92f, "vec-second" to 0.40f),
            titleBoostById = mapOf(
                "vec-second" to 1.55f,
                "outside" to 9f,
            ),
        )
        assertEquals(listOf("vec-first", "vec-second"), ranked)
        assertFalse(ranked.contains("outside"))
    }

    @Test
    fun broken_hits_are_skipped_not_whole_batch() {
        val kept = AiSearchRanking.resolveSkippingBrokenHits(
            listOf("ok-1", "bad", "ok-2"),
        ) { it != "bad" }
        assertEquals(listOf("ok-1", "ok-2"), kept)
    }

    @Test
    fun keyword_fallback_overrides_mode() {
        assertEquals(
            AiSearchResultMode.KEYWORD,
            resolveAiSearchResultMode(
                AiSearchDispatch.RUN_NOW_FULL,
                usedKeywordFallback = true,
                queryExpansionParticipated = true,
            ),
        )
    }

    @Test
    fun enhanced_only_when_expansion_participated() {
        assertEquals(
            AiSearchResultMode.ON_DEVICE_ENHANCED,
            resolveAiSearchResultMode(
                AiSearchDispatch.RUN_NOW_FULL,
                usedKeywordFallback = false,
                queryExpansionParticipated = true,
            ),
        )
        assertEquals(
            AiSearchResultMode.ON_DEVICE_SEMANTIC,
            resolveAiSearchResultMode(
                AiSearchDispatch.RUN_NOW_FULL,
                usedKeywordFallback = false,
                queryExpansionParticipated = false,
            ),
        )
        assertEquals(
            AiSearchResultMode.ON_DEVICE_SEMANTIC,
            historyModeWithoutMarker(),
        )
    }
}
