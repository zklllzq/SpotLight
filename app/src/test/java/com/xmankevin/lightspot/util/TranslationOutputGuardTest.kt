package com.xmankevin.lightspot.data.llm.translate

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationOutputGuardTest {

    @Test
    fun `accepts a normal translated title`() {
        assertTrue(
            TranslationOutputGuard.isAcceptableTranslatedTitle(
                translatedTitle = "全球 AI 公司加速布局",
                sourceTitle = "Global AI firms accelerate deployment"
            )
        )
    }

    @Test
    fun `rejects a title that only copies the source`() {
        assertFalse(
            TranslationOutputGuard.isAcceptableTranslatedTitle(
                translatedTitle = "Global AI firms accelerate deployment",
                sourceTitle = "Global AI firms accelerate deployment"
            )
        )
    }

    @Test
    fun `accepts a normal plain translation body`() {
        assertTrue(
            TranslationOutputGuard.isAcceptablePlainTranslation(
                translatedBody = "这是一段自然的中文译文，保留了完整意思，并且读起来顺畅。",
                sourceBody = "This is a natural Chinese translation that preserves the full meaning."
            )
        )
    }

    @Test
    fun `rejects repeated punctuation garbage`() {
        assertFalse(
            TranslationOutputGuard.isAcceptablePlainTranslation(
                translatedBody = "！！！！！！！！！！！！！！",
                sourceBody = "This is a real source paragraph."
            )
        )
    }

    @Test
    fun `accepts repaired html translation body`() {
        assertTrue(
            TranslationOutputGuard.isAcceptableHtmlTranslation(
                translatedBodyHtml = "<p>这是一段<b>保留标签</b>的译文。</p>",
                sourceBody = "<p>Original text with <b>markup</b>.</p>"
            )
        )
    }

    @Test
    fun `rejects empty html translation body`() {
        assertFalse(
            TranslationOutputGuard.isAcceptableHtmlTranslation(
                translatedBodyHtml = "",
                sourceBody = "<p>Original text with <b>markup</b>.</p>"
            )
        )
    }
}
