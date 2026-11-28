package com.xmankevin.lightspot.data.prefs

import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CloudApiKeyDataStoreTest {

    @Test
    fun deepSeekSetApiKey_sameValueDoesNotGrowHistory() = runBlocking {
        val store = DeepSeekDataStore(ApplicationProvider.getApplicationContext())
        val key = "sk-test-${System.nanoTime()}"
        store.setApiKey(key)
        assertEquals(1, store.getApiKeyHistory().size)
        store.setApiKey(key)
        assertEquals(1, store.getApiKeyHistory().size)
        assertEquals(key, store.getApiKey())
    }

    @Test
    fun volcSetAccount_sameValueDoesNotGrowHistory() = runBlocking {
        val store = VolcEngineTtsDataStore(ApplicationProvider.getApplicationContext())
        val account = VolcEngineTtsDataStore.SavedAccount("volc-${System.nanoTime()}", "app", "ak", "inst")
        store.setAccount(account)
        val historyBefore = store.getApiKeyHistory()
        assertEquals(true, historyBefore.contains(account.encode()))
        store.setAccount(account.copy(apiKey = " ${account.apiKey} "))
        assertEquals(historyBefore, store.getApiKeyHistory())
    }

    @Test
    fun volcLegacyKeyOnlyHistoryKeepsOtherStoredFields() = runBlocking {
        val store = VolcEngineTtsDataStore(ApplicationProvider.getApplicationContext())
        store.setAccount(VolcEngineTtsDataStore.SavedAccount("current", "app-1", "ak-1", "inst-1"))
        val legacy = requireNotNull(VolcEngineTtsDataStore.SavedAccount.decode("legacy-${System.nanoTime()}"))
        assertEquals(true, legacy.keyOnly)
        val applied = store.restoreAccount(legacy)
        assertEquals(legacy.apiKey, store.getApiKey())
        assertEquals("app-1", store.getAppId())
        assertEquals("ak-1", store.getAccessKey())
        assertEquals("inst-1", store.getInstanceId())
        assertEquals("app-1", applied.appId)
    }
}
