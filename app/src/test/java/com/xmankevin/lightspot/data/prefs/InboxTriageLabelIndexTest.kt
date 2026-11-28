package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.insight.triage.InboxTriageBucketsResult
import com.xmankevin.lightspot.data.insight.profile.InboxTriageLabelAtRead
import com.xmankevin.lightspot.data.model.FeedItem
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class InboxTriageLabelIndexTest {

    private lateinit var store: InboxTriageDataStore

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        store = InboxTriageDataStore(ctx, ListSqlStore(ctx))
        runBlocking { store.clearAll() }
    }

    @Test
    fun upsertAndGetTriageLabel() = runBlocking {
        val item = FeedItem("t", "https://x/a", "d", "today", "src")
        store.upsertTriageLabels(
            mapOf(
                InboxTriageBucketsResult.BUCKET_NOW to listOf(item),
            ),
        )
        assertEquals(InboxTriageLabelAtRead.NOW, store.getTriageLabel(item.link))
    }

    @Test
    fun pruneDoneLinks_alsoPrunesLabels() = runBlocking {
        val item = FeedItem("t", "https://x/b", "d", "today", "src")
        store.upsertTriageLabels(
            mapOf(InboxTriageBucketsResult.BUCKET_LATER to listOf(item)),
        )
        store.pruneDoneLinks(emptySet())
        assertEquals(InboxTriageLabelAtRead.UNKNOWN, store.getTriageLabel(item.link))
    }
}
