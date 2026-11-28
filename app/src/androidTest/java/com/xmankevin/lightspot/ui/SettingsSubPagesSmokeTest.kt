package com.xmankevin.lightspot.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xmankevin.lightspot.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 设置子页快速冒烟：自底部「设置」Tab 进入「问题盒子」「不感兴趣」，校验页面 testTag 与顶栏标题。
 * 本地/CI 执行：./gradlew :app:connectedDebugAndroidTest（需已连接设备或模拟器）。
 */
@RunWith(AndroidJUnit4::class)
class SettingsSubPagesSmokeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun waitForBottomNav() {
        composeRule.waitUntil(timeoutMillis = 25_000) {
            composeRule.onAllNodesWithTag("bottom_tab_0").fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun openSettingsTab() {
        composeRule.onNodeWithTag("bottom_tab_2").performClick()
        composeRule.waitForIdle()
    }

    private fun scrollSettingsToAndClickEntry(entryTag: String) {
        composeRule.onNodeWithTag(entryTag, useUnmergedTree = true)
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun myAiProfileScreen_opensFromSettings() {
        waitForBottomNav()
        openSettingsTab()
        scrollSettingsToAndClickEntry("my_ai_profile_entry")
        composeRule.onNodeWithTag("my_ai_profile_screen").assertIsDisplayed()
        composeRule.onNodeWithText("我的习惯").assertIsDisplayed()
    }

    @Test
    fun questionBoxScreen_opensFromSettings() {
        waitForBottomNav()
        openSettingsTab()
        scrollSettingsToAndClickEntry("question_box_entry")
        composeRule.onNodeWithTag("question_box_screen").assertIsDisplayed()
        composeRule.onNodeWithText("问题盒子").assertIsDisplayed()
    }

    @Test
    fun notInterestedScreen_opensFromSettings() {
        waitForBottomNav()
        openSettingsTab()
        scrollSettingsToAndClickEntry("not_interested_entry")
        composeRule.onNodeWithTag("not_interested_screen").assertIsDisplayed()
        composeRule.onNodeWithText("不感兴趣").assertIsDisplayed()
    }
}
