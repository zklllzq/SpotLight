package com.xmankevin.lightspot.data.prefs

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class OnDeviceLlmDataStoreResidencyV14717MigrationTest {

    private lateinit var store: OnDeviceLlmDataStore

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        store = OnDeviceLlmDataStore(app)
        runBlocking { store.clearOnDeviceLlmPrefsForTest() }
    }

    @Test
    fun freshInstall_modelResidencyDefaultsFalse() = runBlocking {
        assertFalse(store.getModelResidencyEnabled())
    }

    @Test
    fun upgrade_migratesExistingTrueToFalseOnce() = runBlocking {
        store.seedModelResidencyEnabledForTest(true)
        assertFalse(
            "v14717 must migrate stored true → false",
            store.getModelResidencyEnabled(),
        )
        // Second ensureMigrated path must not flip user who re-enables later
        store.setModelResidencyEnabled(true)
        assertEquals(true, store.getModelResidencyEnabled())
    }

    @Test
    fun upgrade_clearsNpuGarbageAndTuningKeys() = runBlocking {
        store.seedNpuLegacyKeysForTest()
        store.getModelResidencyEnabled() // triggers migration
        assertFalse(store.hasNpuGarbageOrTuningKeysForTest())
    }
}
