package com.xmankevin.lightspot.data.prefs

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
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
class OnDeviceLlmRuntimeSplitTest {

    private lateinit var store: OnDeviceLlmDataStore

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        store = OnDeviceLlmDataStore(app)
        runBlocking { store.clearOnDeviceLlmPrefsForTest() }
    }

    @Test
    fun applyEngineOwnedMigrations_copiesRuntimeKeysThenRemovesFromSettings() = runBlocking {
        store.seedSettingsRuntimeLeftoverForTest()
        assertTrue(store.needsRuntimeSplit())

        store.applyEngineOwnedMigrations()

        assertFalse(store.needsRuntimeSplit())
        assertEquals(42, store.deployProgress(ModelSlot.SUMMARY).first())
        assertEquals("mnn_cpu", store.getLastBackendForSlot(ModelSlot.SUMMARY))
        assertEquals(10, store.getEncoderTuningCache(ModelSlot.SUMMARY, "mnn_cpu", false))
        assertTrue(store.runtimeState.hasAnyRuntimeValue())
    }

    @Test
    fun applyEngineOwnedMigrations_isIdempotentOnRerun() = runBlocking {
        store.seedSettingsRuntimeLeftoverForTest()
        store.applyEngineOwnedMigrations()
        assertFalse(store.needsEngineOwnedMigrations())

        store.applyEngineOwnedMigrations()

        assertFalse(store.needsEngineOwnedMigrations())
        assertEquals(42, store.deployProgress(ModelSlot.SUMMARY).first())
        assertEquals("mnn_cpu", store.getLastBackendForSlot(ModelSlot.SUMMARY))
    }

    @Test
    fun applyEngineOwnedMigrations_partialLeftover_onlyCopiesPresentKeys() = runBlocking {
        store.seedSettingsRuntimeLeftoverForTest(includeEncoderCache = false)

        store.applyEngineOwnedMigrations()

        assertFalse(store.needsRuntimeSplit())
        assertEquals(42, store.deployProgress(ModelSlot.SUMMARY).first())
        assertEquals(null, store.getEncoderTuningCache(ModelSlot.SUMMARY, "mnn_cpu", false))
    }
}
