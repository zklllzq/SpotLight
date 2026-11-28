package com.xmankevin.lightspot.data.tts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TtsTextNormalizerTest {

    @Test
    fun normalize_numbersAndLexicon() {
        val t = TtsTextNormalizer.normalizeForChineseOfflineTts("GPT-4 有123个参数")
        assertTrue(t.contains("吉皮提四"))
        assertTrue(t.contains("一百二十三"))
        assertTrue(t.contains("参数"))
    }

    @Test
    fun normalize_chineseLongestMatch() {
        val t = TtsTextNormalizer.normalizeForChineseOfflineTts("机器学习算法")
        assertEquals("机器学习算法", t)
    }

    @Test
    fun normalize_systemTts_keepsEnglishWords_notSpelledAsChineseSyllables() {
        val t = TtsTextNormalizer.normalizeForSystemTts("今天聊聊 machine learning 的话题")
        assertTrue(t.contains("machine"))
        assertTrue(t.contains("learning"))
        assertTrue(t.contains("今天聊聊"))
    }

    @Test
    fun normalize_systemTts_stillAppliesLexiconAndNumbers() {
        val t = TtsTextNormalizer.normalizeForSystemTts("GPT-4 有99个参数")
        assertTrue(t.contains("吉皮提四"))
        assertTrue(t.contains("九十九") || t.contains("九"))
        assertTrue(t.contains("参数"))
    }

    @Test
    fun normalize_offlineTts_spellsUnknownLatin() {
        val t = TtsTextNormalizer.normalizeForChineseOfflineTts("word 测试")
        assertTrue(t.contains("测试"))
        assertTrue(t.contains("达布留") || t.contains("欧") || t.contains("艾耳"))
    }

    @Test
    fun normalize_systemTts_preservesAiAbbreviation() {
        val t = TtsTextNormalizer.normalizeForSystemTts("进入AI时代")
        assertTrue(t.contains("AI"))
        assertTrue(!t.contains("诶艾"))
    }

    @Test
    fun normalize_systemTts_yearWithSpace_usesDigitByDigitYearReading() {
        val t = TtsTextNormalizer.normalizeForSystemTts("截至2026 年")
        assertTrue(t.contains("二"))
        assertTrue(t.contains("六"))
        assertTrue(!t.contains("二千"))
    }

    @Test
    fun normalize_podcastSystemTts_unitsAndComma() {
        val t = TtsTextNormalizer.normalizeForPodcastSystemTts("屏幕120Hz，电池5000mAh。")
        assertTrue(t.contains("赫兹"))
        assertTrue(t.contains("毫安时"))
        assertTrue(t.contains('，'))
        assertTrue(t.contains("。"))
        // 词连接符：中文数字与单位之间
        assertTrue(t.contains("\u2060"))
    }

    @Test
    fun normalize_systemTts_hotBrand_chatgpt() {
        val t = TtsTextNormalizer.normalizeForSystemTts("试试ChatGPT和Claude")
        assertTrue(t.contains("恰特吉皮提"))
        assertTrue(t.contains("克劳德"))
    }
}
