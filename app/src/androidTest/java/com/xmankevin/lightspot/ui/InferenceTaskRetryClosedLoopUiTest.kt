package com.xmankevin.lightspot.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xmankevin.lightspot.AppContainer
import com.xmankevin.lightspot.MainActivity
import com.xmankevin.lightspot.data.llm.InterruptedTaskDescriptor
import com.xmankevin.lightspot.data.prefs.ModelSlot
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.Assert.assertTrue

/**
 * 崩溃恢复待重试闭环：列表显示原因 -> 点击重试 -> 卡片/原因消失（状态收敛）。
 */
@RunWith(AndroidJUnit4::class)
class InferenceTaskRetryClosedLoopUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun retryCrashRecoveredTask_removesReasonCardAndListItem() {
        val taskId = "ui_retry_closed_loop"
        runBlocking {
            AppContainer.interruptedTaskDataStore.clearAll()
            AppContainer.interruptedTaskDataStore.upsert(
                InterruptedTaskDescriptor(
                    taskId = taskId,
                    slot = ModelSlot.SUMMARY,
                    taskType = "未知任务",
                    articleTitle = "测试任务",
                    articleLink = "https://example.com/retry-test",
                    failureType = "CRASH_RECOVERED",
                    failureReason = "应用异常退出或进程被杀，任务已中断",
                    failedAt = System.currentTimeMillis(),
                )
            )
        }

        composeRule.waitUntil(timeoutMillis = 25_000) {
            composeRule.onAllNodesWithTag("bottom_tab_2").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("bottom_tab_2").performClick()
        composeRule.onNodeWithTag("inference_tasks_entry", useUnmergedTree = true)
            .performScrollTo()
            .performClick()

        composeRule.onNodeWithTag("inference_task_list_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("interrupted_status_$taskId").assertIsDisplayed()
        composeRule.onNodeWithTag("interrupted_reason_$taskId").assertIsDisplayed()
        composeRule.onNodeWithTag("interrupted_retry_$taskId").performClick()

        composeRule.waitUntil(timeoutMillis = 20_000) {
            composeRule.onAllNodesWithTag("interrupted_task_$taskId").fetchSemanticsNodes().isEmpty()
        }

        assertTrue(composeRule.onAllNodesWithTag("interrupted_task_$taskId").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("interrupted_status_$taskId").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("interrupted_reason_$taskId").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithText("当前没有推理任务").assertIsDisplayed()
    }
}
