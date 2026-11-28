package com.xmankevin.lightspot.data.prefs

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class OnDeviceLlmDataStoreLastChoiceTest {

    private lateinit var store: OnDeviceLlmDataStore

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        store = OnDeviceLlmDataStore(app)
        runBlocking { store.clearOnDeviceLlmPrefsForTest() }
    }

    @Test
    fun setModelChoiceForCapability_writesLastAndCurrent() = runBlocking {
        store.setModelChoiceForCapability(AiCapability.MULTI_SUMMARY, ModelChoice.CLOUD_ONLY)

        assertEquals(ModelChoice.CLOUD_ONLY, store.getModelChoiceForCapability(AiCapability.MULTI_SUMMARY))
        assertEquals(ModelChoice.CLOUD_ONLY, store.getLastModelChoiceForCapability(AiCapability.MULTI_SUMMARY))
    }

    @Test
    fun setModelChoiceForCapability_disabledPreservesLastChoice() = runBlocking {
        store.setModelChoiceForCapability(AiCapability.MULTI_SUMMARY, ModelChoice.ALWAYS_ON_DEVICE)
        store.setModelChoiceForCapability(AiCapability.MULTI_SUMMARY, ModelChoice.DISABLED)

        assertEquals(ModelChoice.DISABLED, store.getModelChoiceForCapability(AiCapability.MULTI_SUMMARY))
        assertEquals(ModelChoice.ALWAYS_ON_DEVICE, store.getLastModelChoiceForCapability(AiCapability.MULTI_SUMMARY))
    }

    @Test
    fun getLastModelChoiceForCapability_defaultsToCloudOnlyWhenNeverSet() = runBlocking {
        assertEquals(ModelChoice.CLOUD_ONLY, store.getLastModelChoiceForCapability(AiCapability.MULTI_SUMMARY))
    }

    @Test
    fun setModelChoiceForCapability_disabledThenRestored_resumesLastValue() = runBlocking {
        store.setModelChoiceForCapability(AiCapability.MULTI_SUMMARY, ModelChoice.ON_DEVICE_WHEN_OFFLINE)
        store.setModelChoiceForCapability(AiCapability.MULTI_SUMMARY, ModelChoice.DISABLED)

        val last = store.getLastModelChoiceForCapability(AiCapability.MULTI_SUMMARY)
        store.setModelChoiceForCapability(AiCapability.MULTI_SUMMARY, last)

        assertEquals(ModelChoice.ON_DEVICE_WHEN_OFFLINE, store.getModelChoiceForCapability(AiCapability.MULTI_SUMMARY))
        assertEquals(ModelChoice.ON_DEVICE_WHEN_OFFLINE, store.getLastModelChoiceForCapability(AiCapability.MULTI_SUMMARY))
    }
}
