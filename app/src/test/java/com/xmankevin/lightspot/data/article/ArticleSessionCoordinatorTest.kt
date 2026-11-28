package com.xmankevin.lightspot.data.article

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleSessionCoordinatorTest {

    @Test
    fun persistableLink_trimsAndRejectsBlank() {
        assertEquals("https://a", ArticleSessionCoordinator.persistableLink(" https://a "))
        assertEquals(null, ArticleSessionCoordinator.persistableLink("  "))
    }

    @Test
    fun shouldBlockReopenAfterTranslationDismiss_onlyWhenEmptyAndNotClosing() {
        assertTrue(
            ArticleSessionCoordinator.shouldBlockReopenAfterTranslationDismiss(
                link = "https://a",
                suppressLink = "https://a",
                selectedNull = true,
                isClosing = false,
            ),
        )
        assertFalse(
            ArticleSessionCoordinator.shouldBlockReopenAfterTranslationDismiss(
                link = "https://a",
                suppressLink = "https://a",
                selectedNull = false,
                isClosing = false,
            ),
        )
    }

    @Test
    fun shouldClearSuppressOnTranslationFinished_onlyMatchingLink() {
        assertTrue(
            ArticleSessionCoordinator.shouldClearSuppressOnTranslationFinished("https://a", "https://a"),
        )
        assertFalse(
            ArticleSessionCoordinator.shouldClearSuppressOnTranslationFinished("https://a", "https://b"),
        )
    }
}
