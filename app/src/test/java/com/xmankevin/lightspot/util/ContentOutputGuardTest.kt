package com.xmankevin.lightspot.data.llm.translate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentOutputGuardTest {

    @Test
    fun `accepts linewise output`() {
        val lines = ContentOutputGuard.acceptLinewiseOutput(
            raw = "第一条\n第二条\n第三条",
            minLines = 2,
            maxLines = 3,
        )
        assertNotNull(lines)
        assertEquals(listOf("第一条", "第二条", "第三条"), lines)
    }

    @Test
    fun `rejects linewise garbage`() {
        val lines = ContentOutputGuard.acceptLinewiseOutput(
            raw = "！！！！！！！！！！！！！！",
            minLines = 2,
            maxLines = 3,
        )
        assertEquals(null, lines)
    }

    @Test
    fun `validates favorite summary and tags`() {
        val result = ContentOutputGuard.validateFavoriteSummaryResult(
            summary = "这篇文章聚焦于 AI 基础设施的稳定性改进。",
            tags = listOf("AI", "稳定性", "基础设施"),
            title = "AI 基础设施稳定性改进"
        )
        assertTrue(result.isSuccess)
    }

    @Test
    fun `accepts favorite tags up to 24 chars english phrase`() {
        val result = ContentOutputGuard.validateFavoriteSummaryResult(
            summary = "文章讨论摩托罗拉折叠屏新品与涨价。",
            tags = listOf("Motorola", "Razr-foldables"),
            title = "Motorola 2026 Razr"
        )
        assertTrue(result.isSuccess)
        val pair = result.getOrNull()
        assertNotNull(pair)
        assertEquals(2, pair!!.second.size)
    }

    @Test
    fun `validateFavoriteTagsOnly accepts tags independently of summary length`() {
        // 200 字仅为模型 prompt 目标；客户端不对 summary 做字数校验或截断
        val fakeLongInsight = (1..80).joinToString("") { "测${it}标" }
        val tags = listOf("科技", "产业", "创新")
        val onlyTags = ContentOutputGuard.validateFavoriteTagsOnly(tags)
        assertTrue(onlyTags.isSuccess)
        assertEquals(tags, onlyTags.getOrNull())
        val full = ContentOutputGuard.validateFavoriteSummaryResult(
            summary = fakeLongInsight,
            tags = tags,
            title = "短标题",
        )
        assertTrue(full.isSuccess)
        val pair = full.getOrNull()
        assertNotNull(pair)
        assertEquals(fakeLongInsight, pair!!.first)
    }

    @Test
    fun `rejects favorite summary that copies title`() {
        val result = ContentOutputGuard.validateFavoriteSummaryResult(
            summary = "AI 基础设施稳定性改进",
            tags = listOf("AI", "稳定性"),
            title = "AI 基础设施稳定性改进"
        )
        assertFalse(result.isSuccess)
    }

    @Test
    fun `sanitizes spaced english tags instead of failing whole favorite task`() {
        // 复现 2026-08-26 云端收藏失败：DeepSeek V4 返回 "Android XR" 含空格，旧逻辑整单「标签异常」
        val result = ContentOutputGuard.validateFavoriteSummaryResult(
            summary = "谷歌计划为 Android XR 智能眼镜引入聆听区域设置，优化实时翻译拾音。",
            tags = listOf("Android XR", "实时翻译", "智能眼镜"),
            title = "谷歌 Android XR 拟升级实时翻译：“仅前方”拾音增强一对一对话",
        )
        assertTrue(result.isSuccess)
        val pair = result.getOrNull()
        assertNotNull(pair)
        assertEquals(listOf("AndroidXR", "实时翻译", "智能眼镜"), pair!!.second)
    }

    @Test
    fun `validateFavoriteTagsOnly sanitizes spaced tags`() {
        val result = ContentOutputGuard.validateFavoriteTagsOnly(
            listOf("Android XR", "Google Translate", "拾音"),
        )
        assertTrue(result.isSuccess)
        assertEquals(listOf("AndroidXR", "GoogleTranslate", "拾音"), result.getOrNull())
    }

    @Test
    fun `validates podcast single script`() {
        val result = ContentOutputGuard.validatePodcastSingleScript(
            script = "今天我们聊一个重要话题：内容稳定性。",
            maxChars = 120
        )
        assertTrue(result.isSuccess)
    }

    @Test
    fun `rejects podcast dual dialogue garbage`() {
        val result = ContentOutputGuard.validatePodcastDualDialogueScript(
            cleaned = """[
              {"speaker":"主持人","text":"！！！！！！！！！！！！！！"},
              {"speaker":"嘉宾","text":"！！！"},
              {"speaker":"主持人","text":"！！！"},
              {"speaker":"嘉宾","text":"！！！"}
            ]""".trimIndent(),
            maxChars = 300
        )
        assertFalse(result.isSuccess)
    }
}
