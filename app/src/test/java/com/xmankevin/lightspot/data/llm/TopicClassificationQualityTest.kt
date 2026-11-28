package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.favoritesummary.evaluateTopicClassificationQuality
import com.xmankevin.lightspot.data.llm.favoritesummary.normalizeTopicClassificationLines
class TopicClassificationQualityTest {

    @Test
    fun `行数不足应判定不通过`() {
        val result = evaluateTopicClassificationQuality(
            batchSize = 5,
            topics = listOf("科技", "商业")
        )
        assertFalse(result.accepted)
        assertEquals("insufficient_lines", result.reason)
    }

    @Test
    fun `大量可疑行应判定不通过`() {
        val result = evaluateTopicClassificationQuality(
            batchSize = 6,
            topics = listOf("444444444444", "！！！？？？！！！", "%%%%%%%%%%%%", "科技", "商业", "AI")
        )
        assertFalse(result.accepted)
        assertEquals("too_many_suspicious_lines", result.reason)
    }

    @Test
    fun `高质量输出应通过`() {
        val result = evaluateTopicClassificationQuality(
            batchSize = 6,
            topics = listOf("科技", "商业", "AI", "政策", "硬件", "创业")
        )
        assertTrue(result.accepted)
        assertEquals("ok", result.reason)
    }

    @Test
    fun `规范化应去掉序号和标签前缀`() {
        val normalized = normalizeTopicClassificationLines(
            raw = "1. 标签A：科技\n2) 标签B: 商业\n- 标签C → AI",
            inputTags = listOf("标签A", "标签B", "标签C")
        )
        assertEquals(listOf("科技", "商业", "AI"), normalized)
    }
}
