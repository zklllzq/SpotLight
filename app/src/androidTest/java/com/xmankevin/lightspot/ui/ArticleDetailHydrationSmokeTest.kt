package com.xmankevin.lightspot.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xmankevin.lightspot.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 详情页首帧烟雾测试：从首页打开文章后，确认详情壳和正文容器都稳定落位。
 * 这个测试是对「先显示再闪一下」回归的最小保护。
 */
@RunWith(AndroidJUnit4::class)
class ArticleDetailHydrationSmokeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun waitForFeedItems() {
        composeRule.waitUntil(timeoutMillis = 30_000) {
            composeRule.onAllNodesWithTag("feed_item").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun openFirstFeedItem_rendersArticleShellAndBody() {
        waitForFeedItems()
        composeRule.onNodeWithTag("feed_item", useUnmergedTree = true).performClick()
        composeRule.waitUntil(timeoutMillis = 30_000) {
            composeRule.onAllNodesWithTag("article_screen").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("article_screen").assertIsDisplayed()
        composeRule.waitUntil(timeoutMillis = 30_000) {
            composeRule.onAllNodesWithTag("article_detail_body").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("article_detail_body").assertIsDisplayed()
    }
}
