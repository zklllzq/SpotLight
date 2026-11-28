package com.xmankevin.lightspot.data.insight

import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.store.buildInboxTriagePromptSnippetForModel
class InboxTriagePromptSnippetTest {

    @Test
    fun shortDescription_mergesTitleAndDesc() {
        val item = FeedItem(
            title = "某公司完成新一轮融资",
            description = "36氪讯",
            link = "https://example.com/a",
            pubDate = "",
            source = "36氪",
        )
        val s = buildInboxTriagePromptSnippetForModel(item)
        assertTrue(s.contains("融资"))
        assertTrue(s.contains("36氪讯") || s.contains("36氪"))
        assertTrue(s.contains("·"))
    }

    @Test
    fun longDescription_usesDescriptionOnly() {
        val longDesc = "这是一段足够长的摘要内容，用于测试当摘要超过四十八个字符时不再与标题合并，避免重复信息。" +
            "继续补充一些文字以满足长度要求。"
        val item = FeedItem(
            title = "标题",
            description = longDesc,
            link = "https://example.com/b",
            pubDate = "",
            source = "源",
        )
        val s = buildInboxTriagePromptSnippetForModel(item)
        assertEquals(longDesc.take(120), s)
    }

    @Test
    fun emptyDescription_usesTitle() {
        val item = FeedItem(
            title = "仅标题可用",
            description = "",
            link = "https://example.com/c",
            pubDate = "",
            source = "源",
        )
        assertEquals("仅标题可用", buildInboxTriagePromptSnippetForModel(item))
    }
}
