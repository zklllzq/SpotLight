package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomePaneArticleCoveringTest {

    private val item = FeedItem(
        title = "x",
        link = "https://lightspot.test/a",
        description = "",
        pubDate = "",
        source = "s",
    )

    @Test
    fun openHomeArticle_coversPaneBelow() {
        assertTrue(ArticleState(selectedArticle = item).homePaneArticleCovering())
    }

    @Test
    fun closingStarted_releasesPaneBelowBeforeSelectionClears() {
        val closing = ArticleState(selectedArticle = item, isArticleClosing = true)
        assertTrue(closing.homePaneArticle() != null)
        assertFalse(closing.homePaneArticleCovering())
    }

    @Test
    fun articleOwnedByOtherTab_doesNotCoverHomePane() {
        val settings = ArticleState(selectedArticle = item, presentationTab = ArticlePresentationTab.SETTINGS)
        assertFalse(settings.homePaneArticleCovering())
        assertTrue(settings.articleCovering())
    }

    @Test
    fun anyTabArticle_releasesCoverWhenClosingStarts() {
        val closing = ArticleState(
            selectedArticle = item,
            presentationTab = ArticlePresentationTab.PODCAST,
            isArticleClosing = true,
        )
        assertFalse(closing.articleCovering())
        assertFalse(ArticleState().articleCovering())
    }
}
