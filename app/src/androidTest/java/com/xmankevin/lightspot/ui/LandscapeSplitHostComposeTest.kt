package com.xmankevin.lightspot.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assert.assertTrue
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xmankevin.lightspot.ui.unified.chrome.LandscapePaneUnderDetailHost
import com.xmankevin.lightspot.ui.unified.chrome.LandscapeSplitHomeListHost
import com.xmankevin.lightspot.ui.unified.chrome.LocalListUnderOverlayActive
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 「左列表 + 右文章」与全屏 overlay 冻结的 Compose 守卫：
 * 分栏 host 保留子内容可组合；全屏 host 在 overlay 激活时不组合子树。
 *
 * 本地执行：./gradlew :app:connectedDebugAndroidTest --tests LandscapeSplitHostComposeTest
 */
@RunWith(AndroidJUnit4::class)
class LandscapeSplitHostComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun splitHost_keepsChildComposable_whenArticlePaneOpen() {
        composeRule.setContent {
            LandscapeSplitHomeListHost(articlePaneOpen = true, modifier = Modifier.fillMaxSize()) {
                Box(Modifier.testTag("split_child"))
            }
        }
        composeRule.onNodeWithTag("landscape_split_home_list_host").assertIsDisplayed()
        composeRule.onNodeWithTag("split_child").assertIsDisplayed()
    }

    @Test
    fun splitHost_setsListUnderOverlayActive_whenArticlePaneOpen() {
        var underOverlay: Boolean? = null
        composeRule.setContent {
            LandscapeSplitHomeListHost(articlePaneOpen = true) {
                underOverlay = LocalListUnderOverlayActive.current
            }
        }
        composeRule.waitForIdle()
        assertEquals(true, underOverlay)
    }

    @Test
    fun paneUnderDetailHost_hidesChild_whenOverlayActive() {
        composeRule.setContent {
            LandscapePaneUnderDetailHost(detailOverlayActive = true, modifier = Modifier.fillMaxSize()) {
                Box(Modifier.testTag("freeze_child"))
            }
        }
        composeRule.onNodeWithTag("landscape_pane_under_detail_host").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithTag("freeze_child", useUnmergedTree = true)
                .fetchSemanticsNodes()
                .isEmpty(),
        )
    }
}
