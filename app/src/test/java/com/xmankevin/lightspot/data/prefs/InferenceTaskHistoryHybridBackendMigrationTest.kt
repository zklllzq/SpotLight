package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.llm.InferenceBackendLabels
import com.xmankevin.lightspot.data.llm.NOT_INTERESTED_CONSOLIDATION_TASK
import com.xmankevin.lightspot.data.llm.inference.InferenceStageEvent
import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import com.xmankevin.lightspot.data.remote.CloudPipelineLabel
import com.xmankevin.lightspot.data.remote.DeepSeekModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class InferenceTaskHistoryHybridBackendMigrationTest {

    private lateinit var store: InferenceTaskHistoryDataStore

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        store = InferenceTaskHistoryDataStore(context, ListSqlStore(context))
        runBlocking {
            store.clearAllRecords()
            store.resetHybridBackendMigrationForTest()
        }
    }

    private suspend fun migrateHybridBackendOnce() {
        store.resetHybridBackendMigrationForTest()
        store.migrateStaleHybridPodcastBackend()
    }

    @Test
    fun migrateStaleHybridPodcastBackend_fixesCloudBackendWithSystemTtsPipeline() = runBlocking {
        store.addRecord(
            InferenceTaskRecord(
                taskId = "hybrid-pod-1",
                taskType = "播客（单人云端）",
                backend = "云端",
                articleTitle = "标题",
                articleLink = null,
                completedAt = 100L,
                durationMs = 5_000L,
                success = true,
                pipelineDescription = CloudPipelineLabel.podcastCloudDeepSeekAndSystemTts(DeepSeekModel.DISPLAY_V4_PRO),
                modelPipeline = "云端",
            ),
        )

        migrateHybridBackendOnce()

        val fixed = store.getRecords().single()
        assertEquals(InferenceBackendLabels.HYBRID_BACKEND, fixed.backend)
        assertEquals(InferenceBackendLabels.HYBRID_BACKEND, fixed.modelPipeline)

        val reloaded = InferenceTaskHistoryDataStore(
            ApplicationProvider.getApplicationContext(),
            ListSqlStore(ApplicationProvider.getApplicationContext()),
        ).getRecords().single()
        assertEquals(InferenceBackendLabels.HYBRID_BACKEND, reloaded.backend)
    }

    @Test
    fun migrateStaleHybridPodcastBackend_isIdempotent() = runBlocking {
        store.addRecord(
            InferenceTaskRecord(
                taskId = "hybrid-pod-2",
                taskType = "播客（双人对话）",
                backend = "云端",
                articleTitle = null,
                articleLink = null,
                completedAt = 200L,
                durationMs = 4_000L,
                success = true,
                stageEvents = listOf(
                    InferenceStageEvent("request", "请求", durationMs = 300L),
                    InferenceStageEvent("tts_synth_round_1", "TTS 合成", durationMs = 400L),
                ),
            ),
        )

        migrateHybridBackendOnce()
        store.migrateStaleHybridPodcastBackend()

        val fixed = store.getRecords().single()
        assertEquals(InferenceBackendLabels.HYBRID_BACKEND, fixed.backend)
    }

    @Test
    fun migrateStaleHybridPodcastBackend_skipsPureCloudVolcPodcast() = runBlocking {
        store.addRecord(
            InferenceTaskRecord(
                taskId = "cloud-volc-1",
                taskType = "播客（单人云端）",
                backend = "云端",
                articleTitle = null,
                articleLink = null,
                completedAt = 300L,
                durationMs = 3_000L,
                success = true,
                pipelineDescription = CloudPipelineLabel.VOLCENGINE_DISPLAY,
                stageEvents = listOf(
                    InferenceStageEvent("request", "请求", durationMs = 200L),
                    InferenceStageEvent("stream", "流式", durationMs = 800L),
                ),
            ),
        )

        migrateHybridBackendOnce()

        val unchanged = store.getRecords().single()
        assertEquals("云端", unchanged.backend)
        assertFalse(InferenceBackendLabels.isHybridBackend(unchanged.backend))
    }

    @Test
    fun migrateStaleHybridPodcastBackend_leavesAlreadyHybridUntouched() = runBlocking {
        store.addRecord(
            InferenceTaskRecord(
                taskId = "already-hybrid",
                taskType = "播客（单人云端）",
                backend = InferenceBackendLabels.HYBRID_BACKEND,
                articleTitle = null,
                articleLink = null,
                completedAt = 400L,
                durationMs = 2_000L,
                success = true,
                modelPipeline = CloudPipelineLabel.podcastCloudDeepSeekAndSystemTts(DeepSeekModel.DISPLAY_V4_PRO),
            ),
        )

        migrateHybridBackendOnce()

        val record = store.getRecords().single()
        assertEquals(InferenceBackendLabels.HYBRID_BACKEND, record.backend)
        assertTrue(record.modelPipeline!!.contains("系统 TTS"))
    }

    @Test
    fun rewriteLegacyNpuLabels_notInterestedToCpu_otherTasksToOnDevice() = runBlocking {
        store.addRecord(
            InferenceTaskRecord(
                taskId = "ni-qnn",
                taskType = NOT_INTERESTED_CONSOLIDATION_TASK,
                backend = "端侧",
                articleTitle = null,
                articleLink = null,
                completedAt = 500L,
                durationMs = 80L,
                success = true,
                modelPipeline = "QNN NPU",
                hardwareBackend = "QNN NPU",
                pipelineDescription = "Embedding",
            ),
        )
        store.addRecord(
            InferenceTaskRecord(
                taskId = "prevec-qnn",
                taskType = "后台预向量化",
                backend = "端侧",
                articleTitle = null,
                articleLink = null,
                completedAt = 600L,
                durationMs = 80L,
                success = true,
                modelPipeline = "QNN NPU",
                hardwareBackend = "QNN NPU",
            ),
        )

        store.addRecord(
            InferenceTaskRecord(
                taskId = "opencl-clean",
                taskType = "后台预向量化",
                backend = "端侧",
                articleTitle = null,
                articleLink = null,
                completedAt = 700L,
                durationMs = 80L,
                success = true,
                modelPipeline = "GPU (OpenCL)",
                hardwareBackend = "GPU (OpenCL)",
            ),
        )

        assertTrue(store.hasLegacyNpuLabels())
        assertEquals(2, store.rewriteLegacyNpuLabels())

        val byId = store.getRecords().associateBy { it.taskId }
        assertEquals("CPU", byId.getValue("ni-qnn").modelPipeline)
        assertEquals("CPU", byId.getValue("ni-qnn").hardwareBackend)
        assertEquals("端侧", byId.getValue("ni-qnn").backend)
        assertEquals("端侧", byId.getValue("prevec-qnn").modelPipeline)
        assertEquals("端侧", byId.getValue("prevec-qnn").hardwareBackend)
        assertEquals("GPU (OpenCL)", byId.getValue("opencl-clean").modelPipeline)

        assertFalse(store.hasLegacyNpuLabels())
        assertEquals(0, store.rewriteLegacyNpuLabels())
    }
}
