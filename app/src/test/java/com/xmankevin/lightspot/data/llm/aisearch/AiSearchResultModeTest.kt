package com.xmankevin.lightspot.data.llm.aisearch

import org.junit.Assert.assertEquals
import org.junit.Test

class AiSearchResultModeTest {

    @Test
    fun section_labels_are_four_exclusive_strings() {
        assertEquals("端侧语义搜索结果", AiSearchResultMode.ON_DEVICE_SEMANTIC.toSectionLabel())
        assertEquals("端侧增强语义搜索结果", AiSearchResultMode.ON_DEVICE_ENHANCED.toSectionLabel())
        assertEquals("云侧搜索结果", AiSearchResultMode.CLOUD.toSectionLabel())
        assertEquals("关键词匹配搜索结果", AiSearchResultMode.KEYWORD.toSectionLabel())
    }
}
