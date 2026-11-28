package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import com.xmankevin.lightspot.data.insight.triage.InboxTriageBucketsResult
import com.xmankevin.lightspot.data.model.FeedItem
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class InboxTriageHeapSnapshotTest {


    private fun item(link: String, title: String) = FeedItem(
        title = title,
        link = link,
        description = "d",
        pubDate = "",
        source = "S",
    )

    @Test
    fun oldBucketsOnlySnapshot_isNotHeapFormat() {
        val oldJson = LightSpotJsonEngine.shared.encodeToString(
            InboxTriageHomeSnapshot.serializer(),
            InboxTriageHomeSnapshot(
                buckets = mapOf(
                    InboxTriageBucketsResult.BUCKET_NOW to listOf(item("https://a", "A")),
                ),
                anomalyAlerts = emptyList(),
            ),
        )
        val snap = LightSpotJsonEngine.shared.decodeFromString(InboxTriageHomeSnapshot.serializer(), oldJson)
        assertFalse(snap.usableAsHeapSnapshot())
    }

    @Test
    fun heapSnapshot_roundTripsHeapIdTitleMembersAndBuckets() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = InboxTriageDataStore(ctx, ListSqlStore(ctx))
        val a = item("https://a", "A")
        val b = item("https://b", "B")
        val heaps = listOf(
            InboxTriageHeapRecord(
                heapId = "evt-huawei",
                title = "华为智驾搭载量突破",
                members = listOf(
                    InboxTriageHeapMember(a.link, "NOW"),
                    InboxTriageHeapMember(b.link, "LATER"),
                ),
            ),
        )
        store.saveHomeDisplaySnapshot(
            buckets = mapOf(
                InboxTriageBucketsResult.BUCKET_NOW to listOf(a),
                InboxTriageBucketsResult.BUCKET_LATER to listOf(b),
            ),
            heaps = heaps,
            memberItems = listOf(a, b),
        )
        val snap = requireNotNull(store.loadHomeDisplaySnapshot())
        assertTrue(snap.usableAsHeapSnapshot())
        assertEquals("evt-huawei", snap.heapsOrEmpty.single().heapId)
        assertEquals("华为智驾搭载量突破", snap.heapsOrEmpty.single().title)
        assertEquals(
            listOf(a.link to "NOW", b.link to "LATER"),
            snap.heapsOrEmpty.single().members.map { it.link to it.bucket },
        )
        assertEquals(listOf(a.link), snap.buckets[InboxTriageBucketsResult.BUCKET_NOW]?.map { it.link })
        val bucketsOnly = requireNotNull(store.loadHomeBucketsSnapshot())
        assertTrue(bucketsOnly.heapsOrEmpty.isEmpty())
        assertEquals(listOf(a.link), bucketsOnly.buckets[InboxTriageBucketsResult.BUCKET_NOW]?.map { it.link })
    }

    @Test
    fun peekHomeAnomalyAlerts_readyAfterSave_nullOnFreshStoreUntilPreload() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val writer = InboxTriageDataStore(ctx, ListSqlStore(ctx))
        val a = item("https://a", "A")
        val alert = com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert(
            text = "突发",
            kind = com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert.Kind.BREAKING,
            evidenceLinks = listOf(a.link),
            signature = "sig-a",
        )
        writer.saveHomeDisplaySnapshot(
            buckets = mapOf(InboxTriageBucketsResult.BUCKET_NOW to listOf(a)),
            anomalyAlerts = listOf(alert),
            heaps = listOf(
                InboxTriageHeapRecord(
                    heapId = "evt-a",
                    title = "主题",
                    members = listOf(InboxTriageHeapMember(a.link, "NOW")),
                ),
            ),
            memberItems = listOf(a),
        )
        assertEquals(listOf("sig-a"), writer.peekHomeAnomalyAlerts()?.map { it.signature })
        val reader = InboxTriageDataStore(ctx, ListSqlStore(ctx))
        assertEquals(null, reader.peekHomeAnomalyAlerts())
        reader.preloadHomeDisplaySnapshot()
        assertEquals(listOf("sig-a"), reader.peekHomeAnomalyAlerts()?.map { it.signature })
    }

    @Test
    fun anomalyAlertsBeyondPerRunCap_surviveColdStart() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val writer = InboxTriageDataStore(ctx, ListSqlStore(ctx))
        val a = item("https://a", "A")
        val alerts = listOf("sig-old-1", "sig-old-2", "sig-new").map { sig ->
            com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert(
                text = "结论反转",
                kind = com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert.Kind.REVERSAL,
                evidenceLinks = listOf(a.link),
                signature = sig,
            )
        }
        writer.saveHomeDisplaySnapshot(
            buckets = mapOf(InboxTriageBucketsResult.BUCKET_NOW to listOf(a)),
            anomalyAlerts = alerts,
            memberItems = listOf(a),
        )
        val reader = InboxTriageDataStore(ctx, ListSqlStore(ctx))
        reader.preloadHomeDisplaySnapshot()
        assertEquals(
            listOf("sig-old-1", "sig-old-2", "sig-new"),
            reader.peekHomeAnomalyAlerts()?.map { it.signature },
        )
    }
}
