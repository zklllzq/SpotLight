package com.xmankevin.lightspot.data.insight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.topic.TopicClassificationUserContext
import com.xmankevin.lightspot.data.insight.topic.buildTopicClassificationPromptExtras
import com.xmankevin.lightspot.data.insight.topic.buildTopicClassificationTopicListHint
import com.xmankevin.lightspot.data.insight.topic.filterTagsForClassification
import com.xmankevin.lightspot.data.insight.topic.resolveClassifiedTopic
class TopicClassificationInferenceContextTest {

    @Test
    fun filterTagsForClassification_excludesHiddenAndMappedNonOther() {
        val ctx = TopicClassificationUserContext(
            customTopics = emptySet(),
            hiddenTags = setOf("隐藏"),
            tagToTopic = mapOf("已映射" to "科技"),
        )
        val filtered = filterTagsForClassification(
            listOf("隐藏", "已映射", "新标签", " 新标签 "),
            ctx,
        )
        assertEquals(listOf("新标签"), filtered)
    }

    @Test
    fun resolveClassifiedTopic_respectsCustomTopic() {
        val ctx = TopicClassificationUserContext(
            customTopics = setOf("我的主题"),
            hiddenTags = emptySet(),
            tagToTopic = emptyMap(),
        )
        assertEquals("我的主题", resolveClassifiedTopic("我的主题", "t", ctx))
        assertEquals("其他", resolveClassifiedTopic("", "t", ctx))
    }

    @Test
    fun resolveClassifiedTopic_customBeforeDefault50() {
        val ctx = TopicClassificationUserContext(
            customTopics = setOf("科技"),
            hiddenTags = emptySet(),
            tagToTopic = emptyMap(),
        )
        assertEquals("科技", resolveClassifiedTopic("科技", "t", ctx))
    }

    @Test
    fun buildTopicClassificationTopicListHint_prioritizesCustom() {
        val hint = buildTopicClassificationTopicListHint(listOf("我的主题"))
        assertTrue(hint.contains("优先"))
        assertTrue(hint.contains("我的主题"))
    }

    @Test
    fun buildTopicClassificationPromptExtras_includesFewShot() {
        val ctx = TopicClassificationUserContext(
            customTopics = setOf("自定义"),
            hiddenTags = emptySet(),
            tagToTopic = mapOf("芯片" to "科技"),
        )
        val extras = buildTopicClassificationPromptExtras(ctx, maxExamples = 5)
        assertTrue(extras.contains("芯片 → 科技"))
        assertTrue(extras.contains("自定义"))
    }
}
