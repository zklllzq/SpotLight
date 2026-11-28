package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.llm.InterruptedTaskDescriptor
import com.xmankevin.lightspot.data.llm.orchestration.InterruptedTaskIdentity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class InterruptedTaskRecoveryFlowTest {

    @Test
    fun interruptedTask_isRecoveredAfterRestart_andClearedAfterRetrySuccess() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()

        val firstProcessStore = InterruptedTaskDataStore(context, ListSqlStore(context))
        firstProcessStore.clearAll()
        firstProcessStore.upsert(
            InterruptedTaskDescriptor(
                taskId = "task-crash-1",
                slot = ModelSlot.SUMMARY,
                taskType = "翻译",
                articleTitle = "标题",
                articleLink = "https://example.com/a",
                failureType = "CRASH_RECOVERED",
                failureReason = "应用异常退出或进程被杀，任务已中断",
                failedAt = 1_717_000_001_000L,
            )
        )

        // 模拟进程重启：重新实例化 DataStore 读取链路
        val secondProcessStore = InterruptedTaskDataStore(context, ListSqlStore(context))
        val recovered = secondProcessStore.getList()
        assertEquals(1, recovered.size)
        assertEquals("task-crash-1", recovered.first().taskId)
        assertEquals("CRASH_RECOVERED", recovered.first().failureType)
        assertTrue(recovered.first().failureReason?.contains("中断") == true)

        // 模拟点击重试后执行成功，需清理待重试记录
        secondProcessStore.removeByTaskId("task-crash-1")

        val thirdProcessStore = InterruptedTaskDataStore(context, ListSqlStore(context))
        assertTrue(thirdProcessStore.getList().isEmpty())
    }

    @Test
    fun upsert_sameArticleAndFavoriteFamily_keepsSingleCard() = runBlocking {
        val store = InterruptedTaskDataStore(ApplicationProvider.getApplicationContext(), ListSqlStore(ApplicationProvider.getApplicationContext()))
        store.clearAll()
        store.upsert(
            InterruptedTaskDescriptor(
                taskId = "fav-1",
                slot = ModelSlot.SUMMARY,
                taskType = "收藏一句话+标签",
                articleTitle = "A",
                articleLink = "https://example.com/a",
                failureType = "EXECUTION_FAILED",
                failureReason = "第一次失败",
                failedAt = 1L,
            )
        )
        store.upsert(
            InterruptedTaskDescriptor(
                taskId = "fav-2",
                slot = ModelSlot.SUMMARY,
                taskType = "收藏标签（速览复用）",
                articleTitle = "A",
                articleLink = "https://example.com/a",
                failureType = "EXECUTION_FAILED",
                failureReason = "第二次失败",
                failedAt = 2L,
            )
        )
        val list = store.getList()
        assertEquals(1, list.size)
        assertEquals("fav-2", list.single().taskId)
        assertEquals("第二次失败", list.single().failureReason)
    }

    @Test
    fun upsert_differentArticles_keepsBoth() = runBlocking {
        val store = InterruptedTaskDataStore(ApplicationProvider.getApplicationContext(), ListSqlStore(ApplicationProvider.getApplicationContext()))
        store.clearAll()
        store.upsert(
            InterruptedTaskDescriptor(
                taskId = "fav-a",
                slot = ModelSlot.SUMMARY,
                taskType = "收藏一句话+标签",
                articleTitle = "A",
                articleLink = "https://example.com/a",
            )
        )
        store.upsert(
            InterruptedTaskDescriptor(
                taskId = "fav-b",
                slot = ModelSlot.SUMMARY,
                taskType = "收藏一句话+标签",
                articleTitle = "B",
                articleLink = "https://example.com/b",
            )
        )
        assertEquals(2, store.getList().size)
    }

    @Test
    fun legacyNpuGarbageFailure_readsAsOnDeviceOutputGarbage() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = InterruptedTaskDataStore(context, ListSqlStore(context))
        store.clearAll()
        store.upsert(
            InterruptedTaskDescriptor(
                taskId = "legacy-garbage",
                slot = ModelSlot.SUMMARY,
                taskType = "翻译",
                articleTitle = "A",
                articleLink = "https://example.com/a",
                failureType = "NPU_GARBAGE",
                failureReason = "NPU 输出异常（疑似乱码/垃圾内容）",
                failedAt = 1L,
            )
        )
        val restored = InterruptedTaskDataStore(context, ListSqlStore(context)).getList().single()
        assertEquals(OUTPUT_GARBAGE_FAILURE_TYPE, restored.failureType)
        assertEquals(OUTPUT_GARBAGE_FAILURE_REASON, restored.failureReason)
    }

    @Test
    fun removeWhere_dropsFavoriteCardsForUnfavoritedLink() = runBlocking {
        val store = InterruptedTaskDataStore(ApplicationProvider.getApplicationContext(), ListSqlStore(ApplicationProvider.getApplicationContext()))
        store.clearAll()
        store.upsert(
            InterruptedTaskDescriptor(
                taskId = "fav-a",
                slot = ModelSlot.SUMMARY,
                taskType = "收藏一句话+标签",
                articleTitle = "A",
                articleLink = "https://example.com/a",
            )
        )
        store.upsert(
            InterruptedTaskDescriptor(
                taskId = "tr-a",
                slot = ModelSlot.SUMMARY,
                taskType = "翻译",
                articleTitle = "A",
                articleLink = "https://example.com/a",
            )
        )
        store.removeWhere {
            it.articleLink == "https://example.com/a" &&
                InterruptedTaskIdentity.isFavoriteSummaryFamily(it.taskType)
        }
        val list = store.getList()
        assertEquals(1, list.size)
        assertEquals("翻译", list.single().taskType)
    }
}
