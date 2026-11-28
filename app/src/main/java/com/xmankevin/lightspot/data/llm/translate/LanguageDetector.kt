package com.xmankevin.lightspot.data.llm.translate

import java.util.Locale

/**
 * 基于字符分布简单判断文本主体语言，用于与系统语言比对（是否一致、是否需要翻译）。
 * 非精确检测，仅作「当前内容语言与系统语言一致」提示用。
 */
object LanguageDetector {

    /** 采样长度，避免长文全量扫描 */
    private const val SAMPLE_LEN = 500

    /**
     * 判断文本主体是否为 CJK（中日韩）字符为主。
     * @param text 标题或正文，会取前 [SAMPLE_LEN] 字符采样
     * @return 若采样中 CJK 占比超过一半返回 true，否则 false（视为拉丁等）
     */
    fun isProbablyCjk(text: String): Boolean {
        val sample = text.take(SAMPLE_LEN)
        if (sample.isBlank()) return false
        var cjkCount = 0
        var totalCount = 0
        for (c in sample) {
            if (Character.isLetter(c) || c in '\u4E00'..'\u9FFF' || c in '\u3000'..'\u303F') {
                totalCount++
                if (isCjk(c)) cjkCount++
            }
        }
        if (totalCount == 0) return false
        return cjkCount.toFloat() / totalCount >= 0.5f
    }

    private fun isCjk(c: Char): Boolean {
        return c in '\u4E00'..'\u9FFF' ||  // CJK Unified Ideographs
            c in '\u3400'..'\u4DBF' ||     // CJK Extension A
            c in '\u3000'..'\u303F' ||     // CJK Punctuation
            c in '\u3040'..'\u309F' ||     // Hiragana
            c in '\u30A0'..'\u30FF'        // Katakana
    }

    /**
     * 推断采样文本对应的系统语言标签（zh / en 等），用于与 [Locale.getDefault] 比对。
     */
    fun inferLanguageTag(text: String): String {
        return if (isProbablyCjk(text)) "zh" else "en"
    }

    /**
     * 判断内容主体语言是否与当前系统语言一致。
     * @param contentText 标题 + 正文拼接或任一部分
     */
    fun isSameAsSystemLanguage(contentText: String): Boolean {
        val systemLang = Locale.getDefault().language
        val contentLang = inferLanguageTag(contentText)
        return contentLang.equals(systemLang, ignoreCase = true)
    }
}
