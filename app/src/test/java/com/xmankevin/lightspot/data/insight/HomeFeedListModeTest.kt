package com.xmankevin.lightspot.data.insight

import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.prefs.InboxTriageDataStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

import com.xmankevin.lightspot.data.insight.triage.HOME_FEED_LIST_MODE_AI_VALUE
import com.xmankevin.lightspot.data.insight.triage.HomeFeedListMode
import com.xmankevin.lightspot.data.insight.triage.parseHomeFeedListMode
import com.xmankevin.lightspot.data.insight.triage.orOrdinaryIfDisabled
@RunWith(RobolectricTestRunner::class)
class HomeFeedListModeTest {

    @Test
    fun missingKey_defaultsToOrdinary() {
        assertEquals(HomeFeedListMode.ORDINARY, parseHomeFeedListMode(null))
        assertEquals(HomeFeedListMode.ORDINARY, parseHomeFeedListMode(""))
        assertEquals(HomeFeedListMode.ORDINARY, parseHomeFeedListMode("   "))
    }

    @Test
    fun storedAi_restoresAi() {
        assertEquals(HomeFeedListMode.AI, parseHomeFeedListMode(HOME_FEED_LIST_MODE_AI_VALUE))
        assertEquals(HomeFeedListMode.AI, parseHomeFeedListMode("AI"))
    }

    @Test
    fun unknownValue_defaultsToOrdinary() {
        assertEquals(HomeFeedListMode.ORDINARY, parseHomeFeedListMode("topics"))
    }

    @Test
    fun orOrdinaryIfDisabled_forcesOrdinaryWhenCapabilityOff() {
        assertEquals(HomeFeedListMode.ORDINARY, HomeFeedListMode.AI.orOrdinaryIfDisabled(false))
        assertEquals(HomeFeedListMode.ORDINARY, HomeFeedListMode.ORDINARY.orOrdinaryIfDisabled(false))
        assertEquals(HomeFeedListMode.AI, HomeFeedListMode.AI.orOrdinaryIfDisabled(true))
        assertEquals(HomeFeedListMode.ORDINARY, HomeFeedListMode.ORDINARY.orOrdinaryIfDisabled(true))
    }

    @Test
    fun dataStore_missingKeyIsOrdinary_thenPersistsAi() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = InboxTriageDataStore(ctx, ListSqlStore(ctx))
        assertEquals(HomeFeedListMode.ORDINARY, store.getHomeListMode())
        store.setHomeListMode(HomeFeedListMode.AI)
        assertEquals(HomeFeedListMode.AI, store.getHomeListMode())
        store.setHomeListMode(HomeFeedListMode.ORDINARY)
        assertEquals(HomeFeedListMode.ORDINARY, store.getHomeListMode())
    }
}
