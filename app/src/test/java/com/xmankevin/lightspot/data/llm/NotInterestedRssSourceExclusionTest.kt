package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.readCode
import com.xmankevin.lightspot.test.guard.SourceGuard

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.NotInterestedReasonType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.aiprofile.AiProfileRunner
import com.xmankevin.lightspot.data.llm.prevec.NotInterestedRssSourceCleanup
import com.xmankevin.lightspot.data.llm.prevec.NotInterestedTagContext
import com.xmankevin.lightspot.data.llm.prevec.NotInterestedVectorTextBuilder
/**
 * v14810 优化1/5：RSS 源名不得进入不感兴趣向量/画像主题；用户输入优先；历史清理边界。
 */
class NotInterestedRssSourceExclusionTest {

    private fun item(source: String) = FeedItem(
        title = "标题", link = "https://example.com/a", description = "正文描述",
        pubDate = "2026-09-01", source = source, imageUrl = null,
    )

    @Test
    fun `subject segment never contains rss source name`() {
        val text = NotInterestedVectorTextBuilder.buildVectorText(
            feedItem = item("IT之家"),
            types = setOf(NotInterestedReasonType.SUBJECT),
            note = "",
            tagContext = NotInterestedTagContext(),
        )
        assertFalse("SUBJECT 段不得含 RSS 订阅名", text.contains("IT之家"))
    }

    @Test
    fun `format fallback never uses rss source name`() {
        val text = NotInterestedVectorTextBuilder.buildVectorText(
            feedItem = item("IT之家"),
            types = setOf(NotInterestedReasonType.FORMAT),
            note = "",
            tagContext = NotInterestedTagContext(),
        )
        assertFalse("FORMAT 兜底不得含 RSS 订阅名", text.contains("IT之家"))
    }

    @Test
    fun `empty types falls back to document content`() {
        val text = NotInterestedVectorTextBuilder.buildVectorText(
            feedItem = item("IT之家"),
            types = emptySet(),
            note = "",
            tagContext = NotInterestedTagContext(),
        )
        assertTrue(text.contains("正文描述"))
    }

    @Test
    fun `confirm enabled for any combination including none`() {
        assertTrue(
            com.xmankevin.lightspot.ui.business.notInterestedConfirmEnabled(emptySet()),
        )
    }

    @Test
    fun `viewmodel does not reject empty types`() {
        val src = (
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/screens/HomeViewModel.kt")
                .takeIf { it.isFile }
                ?: SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/ui/screens/HomeViewModel.kt")
            ).readCode()
        val fn = src.substringAfter("fun confirmNotInterested")
        assertFalse(
            "confirmNotInterested 不得空集 early return",
            fn.substringBefore("performConfirmNotInterested(pending").hasCode("types.isEmpty()) return"),
        )
    }

    @Test
    fun `profile features never add rss source as theme`() {
        val src = (
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/data/insight/profile/AiProfileNotInterestedFeatures.kt")
                .takeIf { it.isFile }
                ?: SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/data/insight/profile/AiProfileNotInterestedFeatures.kt")
            ).readCode()
        val fn = src.substringAfter("extractUserAnnotatedThemes")
        assertFalse(
            "画像主题不得再从 item.source 添加",
            fn.hasCode("item?.source"),
        )
    }

    @Test
    fun `purge removes rss source themes but keeps manual input equal to rss name`() {
        val themes = listOf("IT之家", "数码", "少数派", "AI")
        val rssNames = setOf("IT之家", "少数派", "36氪")
        val manualInputs = setOf("少数派") // 用户手动输入过「少数派」
        val purged = NotInterestedRssSourceCleanup.purgeProfileThemes(themes, rssNames, manualInputs)
        assertFalse(purged.contains("IT之家"))
        assertTrue("手动输入等于 RSS 源名时保留", purged.contains("少数派"))
        assertTrue(purged.contains("数码"))
        assertTrue(purged.contains("AI"))
        assertEquals(3, purged.size)
    }

    @Test
    fun `profile runner invokes rss source cleanup`() {
        val src = (
            SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/data/llm/aiprofile/AiProfileRunner.kt")
                .takeIf { it.isFile }
                ?: SourceGuard.repoFile("app/src/main/java/com/xmankevin/lightspot/data/llm/aiprofile/AiProfileRunner.kt")
            ).readCode()
        assertTrue(
            "画像生成前须执行一次 RSS 源名历史清理",
            src.hasCode("NotInterestedRssSourceCleanup"),
        )
    }
}
