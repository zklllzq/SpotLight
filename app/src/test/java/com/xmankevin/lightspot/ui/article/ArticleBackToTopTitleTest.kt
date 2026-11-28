package com.xmankevin.lightspot.ui.article

import com.xmankevin.lightspot.data.article.resolveArticleTopBarTitleVisible
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleBackToTopTitleTest {

    @Test
    fun backToTopInProgress_hidesTitleEvenIfIndexNotZero() {
        assertFalse(
            resolveArticleTopBarTitleVisible(
                backToTopInProgress = true,
                firstVisibleItemIndex = 12,
            ),
        )
    }

    @Test
    fun atTrueTop_hidesTitle() {
        assertFalse(
            resolveArticleTopBarTitleVisible(
                backToTopInProgress = false,
                firstVisibleItemIndex = 0,
            ),
        )
    }

    @Test
    fun scrolledPastTitle_showsTitle() {
        assertTrue(
            resolveArticleTopBarTitleVisible(
                backToTopInProgress = false,
                firstVisibleItemIndex = 1,
            ),
        )
    }
}
