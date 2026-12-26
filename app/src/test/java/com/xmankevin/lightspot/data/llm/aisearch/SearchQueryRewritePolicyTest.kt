package com.xmankevin.lightspot.data.llm.aisearch

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchQueryRewritePolicyTest {

    @Test
    fun expansion_gate_keeps_model_terms_without_alias_table() {
        assertTrue(passesQueryExpansionTermGate("FSD 入华", "特斯拉"))
        assertTrue(passesQueryExpansionTermGate("FSD 入华", "Tesla"))
        assertTrue(passesQueryExpansionTermGate("芯片出口", "半导体"))
        assertTrue(passesQueryExpansionTermGate("芯片出口", "export control"))
        assertFalse(passesQueryExpansionTermGate("FSD 入华", "的"))
        assertFalse(passesQueryExpansionTermGate("FSD 入华", "aaaa"))
        assertFalse(passesQueryExpansionTermGate("FSD 入华", "x"))
    }

    @Test
    fun relevance_anchors_use_query_and_model_terms_not_builtin_aliases() {
        val beforeExpansion = searchDistinctiveAnchorTerms("FSD 入华")
        assertTrue(beforeExpansion.contains("fsd"))
        assertTrue(beforeExpansion.contains("入华"))
        assertFalse(beforeExpansion.contains("特斯拉"))
        assertFalse(beforeExpansion.contains("tesla"))
        val afterExpansion = searchRelevanceAnchorTerms("FSD 入华", listOf("特斯拉", "Tesla"))
        assertTrue(afterExpansion.contains("特斯拉"))
        assertTrue(afterExpansion.contains("tesla"))
        val retrieval = buildAiSearchRetrievalQuery("FSD 入华", searchRetrievalAnchorTerms("FSD 入华", listOf("特斯拉")))
        assertTrue(retrieval.contains("特斯拉"))
        assertFalse(buildAiSearchRetrievalQuery("FSD 入华", emptyList()).contains("特斯拉"))
    }

    @Test
    fun expansion_parser_splits_comma_and_numbered_lines() {
        val terms = parseQueryExpansionTerms("1. 特斯拉，Tesla\n自动驾驶")
        assertTrue(terms.contains("特斯拉"))
        assertTrue(terms.contains("Tesla"))
        assertTrue(terms.contains("自动驾驶"))
    }
}
