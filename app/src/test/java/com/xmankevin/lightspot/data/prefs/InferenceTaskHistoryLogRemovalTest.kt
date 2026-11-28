package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.llm.inference.InferenceExecutionDetail
import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import com.xmankevin.lightspot.data.llm.inference.stripExecutionDetailFields
import com.xmankevin.lightspot.data.llm.inference.toExecutionDetail
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class InferenceTaskHistoryLogRemovalTest {

    private lateinit var store: InferenceTaskHistoryDataStore

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        store = InferenceTaskHistoryDataStore(context, ListSqlStore(context))
        runBlocking { store.clearAllRecords() }
    }

    @Test
    fun removeRecordsByRecordKeys_clearsPersistedExecutionLogs() = runBlocking {
        val record = InferenceTaskRecord(
            taskId = "del-log-1",
            taskType = "翻译",
            backend = "云端",
            articleTitle = null,
            articleLink = null,
            completedAt = 42L,
            durationMs = 1000L,
            traceId = "del-log-1",
        )
        val captured = listOf("05-29 10:00:00.000 D/LightSpotAPI: traceId=del-log-1")
        store.addRecord(record, capturedExecutionLogLines = captured)
        val key = store.recordKey(record)
        val merged = store.getRecords().single()
        assertEquals(captured, merged.executionLogLines)

        store.removeRecordsByRecordKeys(setOf(key))
        assertTrue(store.getRecords().isEmpty())

        val reloaded = InferenceTaskHistoryDataStore(
            ApplicationProvider.getApplicationContext(),
            ListSqlStore(ApplicationProvider.getApplicationContext()),
        ).getRecords()
        assertTrue(reloaded.isEmpty())
    }

    @Test
    fun addRecord_persistsRuntimeSnapshotInExecutionDetailCache() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val record = InferenceTaskRecord(
            taskId = "snap-store-1",
            taskType = "翻译",
            backend = "端侧",
            articleTitle = null,
            articleLink = null,
            completedAt = 1_700_000_001_234L,
            durationMs = 500L,
        )
        store.addRecord(record)

        val merged = store.getRecords().single()
        val snap = merged.runtimeSnapshot
        assertNotNull(snap)
        assertEquals(android.os.Build.MODEL, snap!!.deviceModel)
        assertTrue(snap.cpuCores >= 1)
        assertTrue(snap.availMemGb.isNotBlank())
        assertTrue(snap.totalMemGb.isNotBlank())
        assertTrue(snap.thermalStatus.isNotBlank())
        assertTrue(snap.thermalStatusShort.isNotBlank())
        assertNull(merged.stripExecutionDetailFields().runtimeSnapshot)

        val reloaded = InferenceTaskHistoryDataStore(context, ListSqlStore(context)).getRecords().single()
        assertEquals(snap, reloaded.runtimeSnapshot)
    }

    @Test
    fun addRecord_withoutCapture_storesSyntheticLogsInDetail() = runBlocking {
        val record = InferenceTaskRecord(
            taskId = "syn-log-1",
            taskType = "收藏摘要",
            backend = "端侧 NPU",
            articleTitle = null,
            articleLink = null,
            completedAt = 99L,
            durationMs = 2000L,
            modelPipeline = "Qwen3.5-4B",
        )
        store.addRecord(record)
        val merged = store.getRecords().single()
        assertTrue(!merged.executionLogLines.isNullOrEmpty())
        assertTrue(merged.executionLogLines!!.any { it.contains("InferencePerf") || it.contains("MNN") })
    }

    @Test
    fun pruneToMaxRecords_keepsNewest200ByCompletedAt() = runBlocking {
        repeat(250) { index ->
            store.addRecord(
                InferenceTaskRecord(
                    taskId = "prune-$index",
                    taskType = if (index % 3 == 0) "AI 搜索" else "翻译",
                    backend = "云端",
                    articleTitle = null,
                    articleLink = null,
                    completedAt = index.toLong(),
                    durationMs = 1000L,
                    searchResultLinks = if (index % 3 == 0) listOf("link-$index") else null,
                ),
                capturedExecutionLogLines = listOf("log-$index"),
            )
        }
        store.pruneToMaxRecords()
        val records = store.getRecords()
        assertEquals(200, records.size)
        assertTrue(records.none { it.taskId == "prune-0" })
        assertTrue(records.any { it.taskId == "prune-249" })
        assertTrue(records.all { it.completedAt >= 50L })
    }

    @Test
    fun addRecord_201stRecord_prunesOldestDetailsAndLogs() = runBlocking {
        repeat(200) { index ->
            store.addRecord(
                InferenceTaskRecord(
                    taskId = "cap-$index",
                    taskType = "翻译",
                    backend = "云端",
                    articleTitle = null,
                    articleLink = null,
                    completedAt = (index + 1).toLong(),
                    durationMs = 500L,
                ),
                capturedExecutionLogLines = listOf("old-log-$index"),
            )
        }
        val oldestBefore = store.getRecords().last()
        assertEquals("cap-0", oldestBefore.taskId)

        store.addRecord(
            InferenceTaskRecord(
                taskId = "cap-new",
                taskType = "AI 搜索",
                backend = "端侧",
                articleTitle = "q",
                articleLink = null,
                completedAt = 999L,
                durationMs = 800L,
                searchResultLinks = listOf("a", "b"),
            ),
            capturedExecutionLogLines = listOf("new-log"),
        )

        val records = store.getRecords()
        assertEquals(200, records.size)
        assertTrue(records.none { it.taskId == "cap-0" })
        assertEquals("cap-new", records.first().taskId)
        assertEquals(listOf("a", "b"), records.first().searchResultLinks)
        assertEquals(listOf("new-log"), records.first().executionLogLines)
    }

    @Test
    fun toExecutionDetail_withOnlyLogs_isPersisted() {
        val record = InferenceTaskRecord(
            taskId = "log-only",
            taskType = "翻译",
            backend = "云端",
            articleTitle = null,
            articleLink = null,
            completedAt = 1L,
            durationMs = 1L,
            executionLogLines = listOf("line-a"),
        )
        val detail = record.toExecutionDetail()
        assertEquals(listOf("line-a"), detail?.executionLogLines)
        val slim = record.stripExecutionDetailFields()
        assertNull(slim.executionLogLines)
    }

    @Test
    fun addRecord_unreadableExistingJson_restoresLastReadableInsteadOfWiping() = runBlocking {
        store.addRecord(
            InferenceTaskRecord(
                taskId = "keep-1",
                taskType = "翻译",
                backend = "云端",
                articleTitle = null,
                articleLink = null,
                completedAt = 10L,
                durationMs = 100L,
            ),
        )
        store.overwriteRawRecordsJsonForTest("{not-json")
        store.addRecord(
            InferenceTaskRecord(
                taskId = "compile-1",
                taskType = com.xmankevin.lightspot.data.llm.InferenceTaskCoordinator.TASK_TYPE_OPENCL_CHUNK_COMPILE,
                backend = "mnn_opencl",
                articleTitle = "Main OpenCL 分块编译",
                articleLink = null,
                completedAt = 20L,
                durationMs = 1000L,
                tokensPerSec = Double.NaN,
            ),
        )
        val records = store.getRecords()
        assertEquals(2, records.size)
        assertTrue(records.any { it.taskId == "keep-1" })
        assertTrue(records.any { it.taskId == "compile-1" })
        assertNull(records.first { it.taskId == "compile-1" }.tokensPerSec)
        val raw = store.rawRecordsJsonForTest()
        assertNotNull(raw)
        assertTrue(raw!!.trimStart().startsWith("["))
    }

    @Test
    fun addRecord_unreadableJsonWithoutMemoryCopy_doesNotWriteEmptyOrNewOnly() = runBlocking {
        store.overwriteRawRecordsJsonForTest("{not-json")
        val fresh = InferenceTaskHistoryDataStore(
            ApplicationProvider.getApplicationContext(),
            ListSqlStore(ApplicationProvider.getApplicationContext()),
        )
        val before = fresh.rawRecordsJsonForTest()
        fresh.addRecord(
            InferenceTaskRecord(
                taskId = "only-new",
                taskType = "翻译",
                backend = "云端",
                articleTitle = null,
                articleLink = null,
                completedAt = 1L,
                durationMs = 1L,
            ),
        )
        assertEquals(before, fresh.rawRecordsJsonForTest())
        assertTrue(fresh.getRecords().isEmpty())
    }
}
