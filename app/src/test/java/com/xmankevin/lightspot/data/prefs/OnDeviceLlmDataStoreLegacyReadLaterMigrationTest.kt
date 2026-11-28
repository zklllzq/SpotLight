package com.xmankevin.lightspot.data.prefs

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class OnDeviceLlmDataStoreLegacyReadLaterMigrationTest {

    private lateinit var store: OnDeviceLlmDataStore

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        store = OnDeviceLlmDataStore(app)
        runBlocking { store.clearOnDeviceLlmPrefsForTest() }
    }

    @Test
    fun migrateLegacyReadLaterOrganize_copiesThreeKeysWhenInboxMissing() = runBlocking {
        store.seedLegacyReadLaterOrganizePrefsForTest(
            modelChoice = ModelChoice.CLOUD_ONLY,
            forcedLevel = 4, // 旧版 L4 → 1.4.3.05 起 tier 2（GPU）
            variant = "main_lite",
        )

        assertEquals(ModelChoice.CLOUD_ONLY, store.getModelChoiceForCapability(AiCapability.HOME_INBOX_TRIAGE))
        assertEquals(2, store.getForcedLevelForCapability(AiCapability.HOME_INBOX_TRIAGE))
        assertEquals(OnDeviceLlmVariant.MAIN, store.getLlmVariantForCapability(AiCapability.HOME_INBOX_TRIAGE))
    }

    @Test
    fun migrateLegacyReadLaterOrganize_doesNotOverwriteExistingInbox() = runBlocking {
        store.setModelChoiceForCapability(AiCapability.HOME_INBOX_TRIAGE, ModelChoice.ALWAYS_ON_DEVICE)
        store.seedLegacyReadLaterOrganizePrefsForTest(modelChoice = ModelChoice.CLOUD_ONLY)

        assertEquals(ModelChoice.ALWAYS_ON_DEVICE, store.getModelChoiceForCapability(AiCapability.HOME_INBOX_TRIAGE))
    }
}
