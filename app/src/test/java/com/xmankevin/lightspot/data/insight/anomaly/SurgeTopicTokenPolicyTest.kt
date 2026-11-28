package com.xmankevin.lightspot.data.insight.anomaly

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SurgeTopicTokenPolicyTest {

    @Test
    fun dropsSymbolsSingleCharLatinFragmentAndHardCutTrigrams() {
        assertTrue(SurgeTopicTokenPolicy.tokensInTitle("！！！").isEmpty())
        assertTrue(SurgeTopicTokenPolicy.tokensInTitle("A").isEmpty())
        assertTrue(SurgeTopicTokenPolicy.tokensInTitle("ing").isEmpty())
        assertFalse(SurgeTopicTokenPolicy.tokensInTitle("今日芯片涨价").contains("日芯"))
        assertFalse(SurgeTopicTokenPolicy.tokensInTitle("今日芯片涨价").any { it.length == 3 })
    }

    @Test
    fun keepsAReadableWord() {
        assertEquals(listOf("芯片"), SurgeTopicTokenPolicy.tokensInTitle("芯片"))
    }

    @Test
    fun longChineseClauseKeepsHeadAndTailInsteadOfOnlyTheShortEnding() {
        val tokens = SurgeTopicTokenPolicy.tokensInTitle("阿里加速转向国产算力的核心逻辑，被严重误读了")
        assertTrue(tokens.contains("阿里加速转向国产"))
        assertTrue(tokens.contains("算力的核心逻辑"))
        assertTrue(tokens.contains("被严重误读了"))
        assertFalse(tokens.contains("阿里加速转向国产算力的核心逻辑"))
    }

    @Test
    fun dropsLeadInWordsThatAreNotTopics() {
        val tokens = SurgeTopicTokenPolicy.tokensInTitle("读懂 OpenAI")
        assertFalse(tokens.contains("读懂"))
        assertTrue(tokens.contains("OpenAI"))
        assertEquals(listOf("芯片"), SurgeTopicTokenPolicy.tokensInTitle("芯片"))
        assertEquals(listOf("华为"), SurgeTopicTokenPolicy.tokensInTitle("华为"))
    }

    @Test
    fun dropsEnglishFunctionWords() {
        val tokens = SurgeTopicTokenPolicy.tokensInTitle("After the launch of Claude")
        assertFalse(tokens.any { it.equals("After", ignoreCase = true) })
        assertTrue(tokens.contains("Claude"))
        assertTrue(tokens.contains("launch"))
    }
}
