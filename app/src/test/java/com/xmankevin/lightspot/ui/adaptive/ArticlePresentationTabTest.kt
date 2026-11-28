package com.xmankevin.lightspot.ui.adaptive

import com.xmankevin.lightspot.data.article.ArticlePresentationTab
import com.xmankevin.lightspot.data.article.homePaneArticle

import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.ui.screens.ArticleState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ArticlePresentationTabTest {

    @Test
    fun homePaneArticle_onlyWhenPresentationTabIsHome() {
        val item = FeedItem(
            title = "t",
            link = "https://example.com",
            description = "",
            pubDate = "d",
            source = "s",
        )
        val settingsOwned = ArticleState(
            selectedArticle = item,
            presentationTab = ArticlePresentationTab.SETTINGS,
        )
        assertNull(settingsOwned.homePaneArticle())
        val homeOwned = ArticleState(
            selectedArticle = item,
            presentationTab = ArticlePresentationTab.HOME,
        )
        assertEquals(item, homeOwned.homePaneArticle())
    }
}
