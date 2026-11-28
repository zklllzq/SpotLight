package com.xmankevin.lightspot.data.prefs

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DebugAdaptiveSettingsDataStoreTest {

    @Test
    fun forceCandybarLandscapeUi_defaultsToFalse() = runBlocking {
        val store = DebugAdaptiveSettingsDataStore(ApplicationProvider.getApplicationContext())
        assertEquals(false, store.forceCandybarLandscapeUi.first())
    }

    @Test
    fun setForceCandybarLandscapeUi_persists() = runBlocking {
        val store = DebugAdaptiveSettingsDataStore(ApplicationProvider.getApplicationContext())
        store.setForceCandybarLandscapeUi(true)
        assertEquals(true, store.forceCandybarLandscapeUi.first())
        store.setForceCandybarLandscapeUi(false)
        assertEquals(false, store.forceCandybarLandscapeUi.first())
    }
}
