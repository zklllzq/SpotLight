package com.xmankevin.lightspot.data.llm.aisearch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiSearchRelevanceFloorTest {

    @Test
    fun drops_weak_hits_instead_of_padding_to_twenty() {
        val ranked = (1..20).map { "id-$it" }
        val scores = ranked.associateWith { id ->
            when (id) {
                "id-1" -> 0.82f
                "id-2" -> 0.71f
                else -> 0.28f
            }
        }
        val kept = AiSearchRanking.filterByRelevanceFloor(
            rankedIds = ranked,
            scoreById = scores,
            lexicalHit = { it == "id-1" },
        )
        assertEquals(listOf("id-1", "id-2"), kept)
        assertFalse(kept.size == 20)
    }

    @Test
    fun lexical_hit_below_hard_floor_is_dropped() {
        val kept = AiSearchRanking.filterByRelevanceFloor(
            rankedIds = listOf("weak-title"),
            scoreById = mapOf("weak-title" to 0.12f),
            lexicalHit = { true },
        )
        assertEquals(emptyList<String>(), kept)
    }

    @Test
    fun body_only_brand_mention_is_not_title_hit() {
        val anchors = searchRelevanceAnchorTerms("FSD 入华")
        assertFalse(searchTitleHitsDistinctiveAnchor("实测Claude史上最强模型Fable 5，普通人慎用", anchors))
        assertTrue(searchTitleHitsDistinctiveAnchor("特斯拉 FSD 登陆瑞士", anchors))
        assertTrue(searchTitleHitsDistinctiveAnchor("FSD正开向全球，谁来给中国的智驾定价？", anchors))
        val afterModel = searchRelevanceAnchorTerms("FSD 入华", listOf("特斯拉"))
        assertTrue(searchTitleHitsDistinctiveAnchor("特斯拉发布新版本", afterModel))
        val kept = AiSearchRanking.filterByRelevanceFloor(
            rankedIds = listOf("fsd-title", "claude-body"),
            scoreById = mapOf("fsd-title" to 0.82f, "claude-body" to 0.55f),
            lexicalHit = { it == "fsd-title" },
        )
        assertEquals(listOf("fsd-title"), kept)
    }
}
