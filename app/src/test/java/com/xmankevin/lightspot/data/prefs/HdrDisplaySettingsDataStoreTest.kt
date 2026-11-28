package com.xmankevin.lightspot.data.prefs

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HdrDisplaySettingsDataStoreTest {

    @Test
    fun hdrDisplayEnabled_defaultsToTrueWhenUnset() = runBlocking {
        val store = HdrDisplaySettingsDataStore(ApplicationProvider.getApplicationContext())
        assertEquals(true, store.hdrDisplayEnabled.first())
    }

    @Test
    fun setHdrDisplayEnabled_false_persistsAndEmitsFalse() = runBlocking {
        val store = HdrDisplaySettingsDataStore(ApplicationProvider.getApplicationContext())
        store.setHdrDisplayEnabled(false)
        assertEquals(false, store.hdrDisplayEnabled.first())
    }

    @Test
    fun setHdrDisplayEnabled_true_afterFalse_persistsAndEmitsTrue() = runBlocking {
        val store = HdrDisplaySettingsDataStore(ApplicationProvider.getApplicationContext())
        store.setHdrDisplayEnabled(false)
        store.setHdrDisplayEnabled(true)
        assertEquals(true, store.hdrDisplayEnabled.first())
    }
}
