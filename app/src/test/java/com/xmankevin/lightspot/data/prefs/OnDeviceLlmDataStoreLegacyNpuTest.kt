package com.xmankevin.lightspot.data.prefs

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 旧 NPU 存量只在两处收口：写入/读入时档位归一为 CPU，1.4.9.07 迁移删掉设置页探测落下的键。
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class OnDeviceLlmDataStoreLegacyNpuTest {

    private lateinit var store: OnDeviceLlmDataStore

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        store = OnDeviceLlmDataStore(app)
        runBlocking { store.clearOnDeviceLlmPrefsForTest() }
    }

    @Test
    fun capabilityNpuTier_isStoredAsCpu_otherTiersUntouched() = runBlocking {
        store.setForcedLevelForCapability(AiCapability.TRANSLATION, ForcedBackendTier.NPU)
        store.setForcedLevelForCapability(AiCapability.AI_TOPIC_CLASSIFY, ForcedBackendTier.GPU_OPENCL)
        store.setForcedLevelForCapability(AiCapability.SEMANTIC_SEARCH, ForcedBackendTier.CPU)

        assertEquals(ForcedBackendTier.CPU, store.getForcedLevelForCapability(AiCapability.TRANSLATION))
        assertEquals(ForcedBackendTier.GPU_OPENCL, store.getForcedLevelForCapability(AiCapability.AI_TOPIC_CLASSIFY))
        assertEquals(ForcedBackendTier.CPU, store.getForcedLevelForCapability(AiCapability.SEMANTIC_SEARCH))
        assertEquals(ForcedBackendTier.AUTO, store.getForcedLevelForCapability(AiCapability.FAVORITE_SUMMARY))
    }

    @Test
    fun embeddingNpuMode_isStoredAsCpu_otherModesUntouched() = runBlocking {
        store.setEmbeddingBackendMode(EmbeddingBackendMode.NPU)
        assertEquals(EmbeddingBackendMode.CPU, store.getEmbeddingBackendMode())

        store.setEmbeddingBackendMode(EmbeddingBackendMode.OPENCL)
        assertEquals(EmbeddingBackendMode.OPENCL, store.getEmbeddingBackendMode())
    }

    @Test
    fun legacyNpuProbeKeys_removedForEverySlot_andIdempotent() = runBlocking {
        assertFalse(store.hasLegacyNpuKeys())
        assertEquals(0, store.removeLegacyNpuKeys())

        store.seedLegacyNpuProbeKeysForTest(ModelSlot.SUMMARY)
        store.seedLegacyNpuProbeKeysForTest(ModelSlot.EMBED)
        store.setEmbeddingBackendMode(EmbeddingBackendMode.OPENCL)
        assertTrue(store.hasLegacyNpuKeys())

        assertEquals(6, store.removeLegacyNpuKeys())
        assertFalse(store.hasLegacyNpuKeys())
        assertEquals(0, store.removeLegacyNpuKeys())
        assertEquals("探测键之外的设置不得被删", EmbeddingBackendMode.OPENCL, store.getEmbeddingBackendMode())
    }

    /** 1.4.7.17 只删过一次；之后旧版本又写回的调优开关与运行态垃圾计数也要收掉，运行态其它键保留。 */
    @Test
    fun post14717TuningAndGarbageKeys_removedFromBothStores() = runBlocking {
        store.seedPost14717NpuKeysForTest()
        store.runtimeState.setLastBackendForSlot(ModelSlot.SUMMARY, "mnn_opencl")
        assertTrue(store.hasLegacyNpuKeys())

        assertEquals(5, store.removeLegacyNpuKeys())
        assertFalse(store.hasLegacyNpuKeys())
        assertFalse(store.hasNpuGarbageOrTuningKeysForTest())
        assertEquals("mnn_opencl", store.runtimeState.getLastBackendForSlot(ModelSlot.SUMMARY))
    }
}
