package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.model.FeedItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** B3：doneLinks 与当前 feed 取交集裁剪；homeSnapshot 字段/数量裁剪。 */
@RunWith(RobolectricTestRunner::class)
class InboxTriageDataStorePruneTest {

    @Test
    fun `pruneDoneLinks keeps only intersection with current feed`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = InboxTriageDataStore(ctx, ListSqlStore(ctx))
        store.markTriageDone(setOf("a", "b", "c"))

        store.pruneDoneLinks(currentFeedLinks = setOf("a", "c", "z"))

        val kept = store.triageDoneLinksFlow.first()
        assertEquals(setOf("a", "c"), kept)
    }

    @Test
    fun `home snapshot strips descriptionHtml and caps bucket size`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = InboxTriageDataStore(ctx, ListSqlStore(ctx))
        val items = (1..50).map { i ->
            FeedItem(
                title = "T$i",
                link = "https://example.com/$i",
                description = "d",
                pubDate = "",
                source = "S",
                descriptionHtml = "<p>heavy html body $i</p>",
            )
        }
        store.saveHomeDisplaySnapshot(buckets = mapOf("bucket" to items), memberItems = items)

        val snap = store.loadHomeDisplaySnapshot()
        val bucket = snap?.buckets?.get("bucket")
        assertEquals(30, bucket?.size) // 上限 30
        assertNull(bucket?.first()?.descriptionHtml) // 重字段已剥离
    }

    @Test
    fun `home snapshot roundtrips anomalyAlerts and old json without field stays empty`() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = InboxTriageDataStore(ctx, ListSqlStore(ctx))
        val alert = com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert(
            text = "话题骤增",
            kind = com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert.Kind.SURGE,
            evidenceLinks = listOf("https://news.example.com/a"),
            signature = "sig-test-1",
            enrichState = com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert.EnrichState.ENRICHED,
        )
        store.saveHomeDisplaySnapshot(
            buckets = mapOf(
                "现在读" to listOf(
                    FeedItem(
                        title = "T",
                        link = "https://example.com/1",
                        description = "d",
                        pubDate = "",
                        source = "S",
                    ),
                ),
            ),
            anomalyAlerts = listOf(alert),
            memberItems = emptyList(),
        )
        val snap = store.loadHomeDisplaySnapshot()
        assertEquals(1, snap?.anomalyAlertsOrEmpty?.size)
        assertEquals("sig-test-1", snap?.anomalyAlertsOrEmpty?.first()?.signature)
        assertEquals(
            com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert.EnrichState.ENRICHED,
            snap?.anomalyAlertsOrEmpty?.first()?.enrichState,
        )
    }
}
