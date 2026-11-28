package com.xmankevin.lightspot.ui.screens

import com.xmankevin.lightspot.test.guard.hasText
import com.xmankevin.lightspot.test.guard.hasCode
import com.xmankevin.lightspot.test.guard.SourceGuard
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleOverflowTranslateMenuLabelTest {

    @Test
    fun labels_followFullPartialAndIdleStates() {
        assertEquals(
            "翻译中",
            articleOverflowTranslateMenuLabel(
                isTranslating = true,
                translationFailed = false,
                translatedTitle = "题",
                translatedBody = "文",
                showOriginal = true,
                translationPartial = true,
            ),
        )
        assertEquals(
            "翻译失败，点击重试",
            articleOverflowTranslateMenuLabel(
                isTranslating = false,
                translationFailed = true,
                translatedTitle = "",
                translatedBody = "",
                showOriginal = true,
                translationPartial = false,
            ),
        )
        assertEquals(
            "查看原文",
            articleOverflowTranslateMenuLabel(
                isTranslating = false,
                translationFailed = false,
                translatedTitle = "题",
                translatedBody = "文",
                showOriginal = false,
                translationPartial = true,
            ),
        )
        assertEquals(
            "查看部分译文",
            articleOverflowTranslateMenuLabel(
                isTranslating = false,
                translationFailed = false,
                translatedTitle = "题",
                translatedBody = "文",
                showOriginal = true,
                translationPartial = true,
            ),
        )
        assertEquals(
            "查看译文",
            articleOverflowTranslateMenuLabel(
                isTranslating = false,
                translationFailed = false,
                translatedTitle = "题",
                translatedBody = "文",
                showOriginal = true,
                translationPartial = false,
            ),
        )
        assertEquals(
            "翻译",
            articleOverflowTranslateMenuLabel(
                isTranslating = false,
                translationFailed = false,
                translatedTitle = "",
                translatedBody = "",
                showOriginal = true,
                translationPartial = false,
            ),
        )
    }

    @Test
    fun articleScreen_usesSharedMenuLabel() {
        val screen = readMain("ui/screens/ArticleScreen.kt")
        assertTrue(screen.hasCode("articleOverflowTranslateMenuLabel("))
        assertTrue(screen.hasCode("translationPartial = state.translation.translationPartial"))
        val list = readMain("ui/screens/InferenceTaskListScreen.kt") +
            readMain("ui/screens/InferenceTaskListCards.kt")
        assertTrue(list.hasText("重试失败部分"))
        assertTrue(list.hasCode("onRetryFailedTranslation"))
    }

    private fun readMain(relative: String): String = SourceGuard.readFamily(relative)

}
