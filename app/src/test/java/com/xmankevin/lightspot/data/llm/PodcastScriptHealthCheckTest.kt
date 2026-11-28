package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.podcast.buildPodcastRewriteSourceFallback
import com.xmankevin.lightspot.data.llm.podcast.podcastScriptUnhealthyReasonImpl
/**
 * 健康度检测 [podcastScriptUnhealthyReasonImpl] 的单元测试。
 *
 * 目标：锁定以下语义，避免回归：
 * - 真实采集到的端侧乱码样本（高熵 ASCII 噪声）必须被判不健康。
 * - 正常中文播报（单人或 JSON 对话）不会被误伤。
 * - requireJson 模式下，只要包含 `speaker/text` 关键字即视为可通过 normalize 的结构。
 */
class PodcastScriptHealthCheckTest {

    @Test
    fun shortRawText_flagged_byTooShort() {
        val reason = podcastScriptUnhealthyReasonImpl("太短", requireJson = false)
        assertNotNull(reason)
        assertTrue(reason!!.startsWith("too_short"))
    }

    @Test
    fun pureAsciiNoise_flagged_byLowChineseOrHighNoise() {
        val raw = "/+-%0)(22#&'2,. is the main difference between your response and your%&. !+%*, !(*0)!2."
                    .repeat(3)
        val reason = podcastScriptUnhealthyReasonImpl(raw, requireJson = false)
        assertNotNull("should flag high-entropy ASCII noise", reason)
    }

    @Test
    fun mostlyEnglishSentence_flagged_byLowChineseRatio() {
        val raw = "Hello everyone, welcome to our podcast. Today we will discuss artificial intelligence and the future."
        val reason = podcastScriptUnhealthyReasonImpl(raw, requireJson = false)
        assertNotNull(reason)
        assertTrue(reason!!.startsWith("low_chinese_ratio"))
    }

    @Test
    fun normalChineseNarration_passes() {
        val raw = "大家好，欢迎收听本期节目。今天我们来聊聊人工智能的最新进展，" +
            "以及它对我们日常生活的影响。希望听完之后你能有所收获。"
        val reason = podcastScriptUnhealthyReasonImpl(raw, requireJson = false)
        assertNull("valid Chinese narration should pass: $reason", reason)
    }

    @Test
    fun normalDualDialogueJson_passes_withRequireJson() {
        val raw = """
            [
              {"speaker":"主持人","text":"大家好，今天我们聊聊人工智能的最新进展。"},
              {"speaker":"嘉宾","text":"好的，我觉得最大的变化在于端侧模型能力越来越强。"}
            ]
        """.trimIndent()
        val reason = podcastScriptUnhealthyReasonImpl(raw, requireJson = true)
        assertNull("valid dialogue JSON should pass: $reason", reason)
    }

    @Test
    fun plainChineseWithoutJson_flagged_byMissingStructure_whenRequireJson() {
        val raw = "大家好，欢迎收听本期节目，今天我们聊聊人工智能的最新进展。" +
            "希望这一期内容能够对你有所启发和帮助，同时也期待你的反馈与建议。"
        val reason = podcastScriptUnhealthyReasonImpl(raw, requireJson = true)
        assertNotNull(reason)
        assertTrue("expected missing_json_structure, got=$reason", reason == "missing_json_structure")
    }

    /**
     * 回归：2026-04-17 线上日志中，CPU 兜底产出完全合格的中文播报，却被 `maxEntropy=8.0` 误杀
     * 为 `high_entropy(8.211)`，导致 `播客文案改写生成失败，请重试`。
     * 中文文本熵天然偏高（汉字词表大），8–10 bits 属正常区间。此用例锁死该阈值不可再被调低。
     */
    @Test
    fun longChineseNarration_withNaturalHighEntropy_passes() {
        val raw = "大家好，我是你们的老朋友。今天咱们聊个特别有意思的话题，也是最近游戏圈里" +
            "大家最关心、甚至有点吵成一片的话题——那就是任天堂那个万众期待的 Switch 2。" +
            "说实话，刚看到这个消息的时候，我也跟着大伙儿一起大跌眼镜，毕竟现在网上全是" +
            "\u201C冰火两重天\u201D的说法，一边吹它上市神速，一边又愁国际市场的表现一般。" +
            "咱们今天就透过这层迷雾，好好聊聊这到底是喜是忧，以及背后到底藏着什么玄机。" +
            "先说销量层面，首发表现确实炸裂，但海外渠道反馈却远比预期冷淡，这种割裂才是值得" +
            "深究的地方。我个人觉得，短期爆发与长期续航是两回事，不能只盯着首月数据下定论。"
        val reason = podcastScriptUnhealthyReasonImpl(raw, requireJson = false)
        assertNull("long legitimate Chinese narration should pass, got=$reason", reason)
    }

    @Test
    fun highNoiseWithSomeChinese_flagged_byAsciiNoise() {
        val raw = "你好 !#$%&'*+/<>=\\|@^~` !#$%&'*+/<>=\\|@^~` !#$%&'*+/<>=\\|@^~` 世界 !#$%&'*+/<>=\\|@^~`"
        val reason = podcastScriptUnhealthyReasonImpl(raw, requireJson = false)
        assertNotNull(reason)
        assertTrue(
            "expected ascii noise or low chinese, got=$reason",
            reason!!.startsWith("high_ascii_noise") || reason.startsWith("low_chinese_ratio")
        )
    }

    @Test
    fun sourceFallback_addsPrefixAndTruncatesToMaxChars() {
        val long = "章".repeat(5000)
        val fb = buildPodcastRewriteSourceFallback(long, maxChars = 120)
        assertNotNull(fb)
        assertEquals(120, fb!!.length)
        assertTrue(fb.startsWith("端侧改写未成功，以下为原文节选。"))
    }

    @Test
    fun sourceFallback_whitespaceOnly_returnsNull() {
        assertNull(buildPodcastRewriteSourceFallback("  \n\t  ", 500))
    }

    @Test
    fun sourceFallback_whenMaxCharsSmallerThanPrefix_truncatesBodyOnly() {
        val fb = buildPodcastRewriteSourceFallback("abcdefghij", maxChars = 5)
        assertEquals("abcde", fb)
    }
}
