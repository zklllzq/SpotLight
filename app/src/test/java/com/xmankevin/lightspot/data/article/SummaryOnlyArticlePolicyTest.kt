package com.xmankevin.lightspot.data.article

import com.xmankevin.lightspot.data.model.FeedItem
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SummaryOnlyArticlePolicyTest {

    @Before
    fun setUp() {
        SummaryOnlyArticlePolicy.clearForTests()
    }

    @After
    fun tearDown() {
        SummaryOnlyArticlePolicy.clearForTests()
    }

    @Test
    fun knownSource_withoutActualFailure_isNotLabeled() {
        val item = arsItem()

        assertFalse(SummaryOnlyArticlePolicy.shouldLabelSummaryOnly(item))
    }

    @Test
    fun browserResolutionFailure_labelsOnlyFailedArticle() {
        val failed = arsItem("https://arstechnica.com/failed/")
        val untouched = arsItem("https://arstechnica.com/untouched/")

        SummaryOnlyArticlePolicy.markBrowserResolutionFailed(failed.link)

        assertTrue(SummaryOnlyArticlePolicy.shouldLabelSummaryOnly(failed))
        assertFalse(SummaryOnlyArticlePolicy.shouldLabelSummaryOnly(untouched))
    }

    @Test
    fun laterFullTextSuccess_clearsLabel() {
        val item = arsItem()
        SummaryOnlyArticlePolicy.markBrowserResolutionFailed(item.link)

        SummaryOnlyArticlePolicy.markFullTextResolved(item.link)

        assertFalse(SummaryOnlyArticlePolicy.shouldLabelSummaryOnly(item))
    }

    private fun arsItem(
        link: String = "https://arstechnica.com/example/",
    ) = FeedItem(
        title = "x",
        link = link,
        description = "",
        pubDate = "",
        source = "Ars Technica",
    )
}
