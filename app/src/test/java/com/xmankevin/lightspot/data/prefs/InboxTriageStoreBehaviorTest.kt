package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.insight.profile.InboxTriageLabelAtRead
import com.xmankevin.lightspot.data.insight.triage.HomeFeedListMode
import com.xmankevin.lightspot.data.insight.triage.InboxTriageBucketsResult
import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMergeRule
import com.xmankevin.lightspot.data.insight.triage.InboxTriageUserRules
import com.xmankevin.lightspot.data.model.FeedItem
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** 分流库对外行为：跨实例持久化、一次性记号、跳过升现在读、清理缓存、Flow 跟随写入。 */
@RunWith(RobolectricTestRunner::class)
class InboxTriageStoreBehaviorTest {

    private val ctx = ApplicationProvider.getApplicationContext<Context>()

    private fun newStore() = InboxTriageDataStore(ctx, ListSqlStore(ctx))

    private fun item(link: String) = FeedItem(title = link, link = link, description = "d", pubDate = "", source = "S")

    @After
    fun tearDown() = runBlocking {
        val store = newStore()
        store.clearAll()
        store.setHomeListMode(HomeFeedListMode.ORDINARY)
        store.consumeFullRerunPending()
        Unit
    }

    @Test
    fun scalarFlags_persistAcrossInstances_andFullRerunIsConsumedOnce() = runBlocking {
        val store = newStore()
        assertFalse(store.getRunPending())
        store.setRunPending(true)
        store.setLastTriagedCandidateKey("cand-1")
        store.markFullRerunPending()

        val fresh = newStore()
        assertTrue(fresh.getRunPending())
        assertEquals("cand-1", fresh.getLastTriagedCandidateKey())
        assertTrue(fresh.consumeFullRerunPending())
        assertFalse("只消费一次", newStore().consumeFullRerunPending())

        fresh.setLastTriagedCandidateKey("  ")
        assertNull("空白键当成没有", newStore().getLastTriagedCandidateKey())
    }

    @Test
    fun preload_warmsAllPeeks_fromDiskOnFreshInstance() = runBlocking {
        val writer = newStore()
        val a = item("https://a")
        writer.saveHomeDisplaySnapshot(
            buckets = mapOf(InboxTriageBucketsResult.BUCKET_NOW to listOf(a)),
            heaps = listOf(InboxTriageHeapRecord("evt-a", "甲", listOf(InboxTriageHeapMember(a.link, "NOW")))),
            memberItems = listOf(a),
        )
        writer.setHomeListMode(HomeFeedListMode.AI)
        writer.setLastTriagedCandidateKey("cand-2")
        writer.setUserRules(InboxTriageUserRules(ignoredSurgeTopics = listOf("骤增")))

        val reader = newStore()
        assertNull(reader.peekHomeListMode())
        assertNull(reader.peekHomeHeapRecords())
        assertFalse(reader.homeDisplayPeekReady.value)
        reader.preloadHomeDisplaySnapshot()
        assertTrue(reader.homeDisplayPeekReady.value)
        assertEquals(HomeFeedListMode.AI, reader.peekHomeListMode())
        assertEquals(listOf("evt-a"), reader.peekHomeHeapRecords()?.map { it.heapId })
        assertEquals("cand-2", reader.peekLastTriagedCandidateKey())
        assertEquals(listOf("骤增"), reader.peekUserRules()?.ignoredSurgeTopics)
        assertEquals(emptyList<Any>(), reader.peekHomeAnomalyAlerts())
    }

    @Test
    fun flows_followWrites() = runBlocking {
        val store = newStore()
        assertEquals(emptySet<String>(), store.triageDoneLinksFlow.first())
        store.markTriageDone(setOf("x", "y"))
        store.markTriageDone(setOf("z"))
        assertEquals(setOf("x", "y", "z"), store.triageDoneLinksFlow.first())
        store.setRunPending(true)
        assertTrue(store.runPendingFlow.first())
        store.setHomeListMode(HomeFeedListMode.AI)
        assertEquals(HomeFeedListMode.AI, store.homeListModeFlow.first())
        assertEquals(HomeFeedListMode.AI, store.peekHomeListMode())
    }

    @Test
    fun promoteSkipToNow_updatesLabelAndHeapMember_otherLabelsUntouched() = runBlocking {
        val store = newStore()
        val skip = item("https://skip")
        val later = item("https://later")
        val labelOnly = item("https://label-only")
        store.upsertTriageLabels(
            mapOf(
                InboxTriageBucketsResult.BUCKET_SKIP to listOf(skip, labelOnly),
                InboxTriageBucketsResult.BUCKET_LATER to listOf(later),
            ),
        )
        store.saveHomeDisplaySnapshot(
            buckets = emptyMap(),
            heaps = listOf(
                InboxTriageHeapRecord(
                    "evt-1",
                    "组",
                    listOf(InboxTriageHeapMember(skip.link, "SKIP"), InboxTriageHeapMember(later.link, "LATER")),
                ),
            ),
            memberItems = listOf(skip, later),
        )
        assertFalse("稍后读不升", store.promoteSkipToNow(later.link))
        assertTrue(store.promoteSkipToNow(skip.link))
        assertTrue("只在标签里是跳过也升", store.promoteSkipToNow(labelOnly.link))

        val fresh = newStore()
        assertEquals(InboxTriageLabelAtRead.NOW, fresh.getTriageLabel(skip.link))
        assertEquals(InboxTriageLabelAtRead.NOW, fresh.getTriageLabel(labelOnly.link))
        assertEquals(InboxTriageLabelAtRead.LATER, fresh.getTriageLabel(later.link))
        assertEquals(
            mapOf(skip.link to "NOW", later.link to "LATER"),
            fresh.loadHomeHeapRecords().single().members.associate { it.link to it.bucket },
        )
    }

    @Test
    fun clearUserTriageCache_wipesTriageAndFlagsFullRerun() = runBlocking {
        val store = newStore()
        val a = item("https://a")
        store.markTriageDone(setOf(a.link))
        store.upsertTriageLabels(mapOf(InboxTriageBucketsResult.BUCKET_NOW to listOf(a)))
        store.saveHomeDisplaySnapshot(
            buckets = mapOf(InboxTriageBucketsResult.BUCKET_NOW to listOf(a)),
            heaps = listOf(InboxTriageHeapRecord("evt-a", "甲", listOf(InboxTriageHeapMember(a.link, "NOW")))),
            memberItems = listOf(a),
        )
        store.setUserRules(InboxTriageUserRules(merges = listOf(InboxTriageHeapMergeRule("evt-a", "evt-b"))))
        store.setHomeListMode(HomeFeedListMode.AI)
        store.setLastTriagedCandidateKey("cand")
        store.setRunPending(true)
        val cleared = async { withTimeout(5_000) { store.userCacheCleared.first() } }
        kotlinx.coroutines.yield()

        store.clearUserTriageCache()

        cleared.await()
        assertTrue(store.isAutoRunSuppressed())
        val fresh = newStore()
        assertEquals(emptySet<String>(), fresh.triageDoneLinksFlow.first())
        assertEquals(InboxTriageLabelAtRead.UNKNOWN, fresh.getTriageLabel(a.link))
        assertNull(fresh.loadHomeDisplaySnapshot())
        assertTrue(fresh.getUserRules().merges.isEmpty())
        assertEquals(HomeFeedListMode.ORDINARY, fresh.getHomeListMode())
        assertNull(fresh.getLastTriagedCandidateKey())
        assertFalse(fresh.getRunPending())
        assertTrue(fresh.consumeFullRerunPending())
    }

    @Test
    fun saveSnapshot_bucketsHeapsAlertsReadBackTogether_onFreshInstance() = runBlocking {
        val store = newStore()
        val a = item("https://a")
        val b = item("https://b")
        val alert = com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert(
            text = "突发",
            kind = com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert.Kind.BREAKING,
            evidenceLinks = listOf(a.link),
            signature = "sig",
        )
        store.saveHomeDisplaySnapshot(
            buckets = linkedMapOf(
                InboxTriageBucketsResult.BUCKET_LATER to listOf(b),
                InboxTriageBucketsResult.BUCKET_NOW to listOf(a),
                InboxTriageBucketsResult.BUCKET_SKIP to emptyList(),
            ),
            anomalyAlerts = listOf(alert),
            heaps = listOf(
                InboxTriageHeapRecord("evt-b", "乙", listOf(InboxTriageHeapMember(b.link, "LATER"))),
                InboxTriageHeapRecord("evt-a", "甲", listOf(InboxTriageHeapMember(a.link, "NOW"))),
            ),
            memberItems = listOf(a, b),
        )
        val snap = requireNotNull(newStore().loadHomeDisplaySnapshot())
        assertEquals(
            "组的先后、空组都按写入保留",
            listOf(InboxTriageBucketsResult.BUCKET_LATER, InboxTriageBucketsResult.BUCKET_NOW, InboxTriageBucketsResult.BUCKET_SKIP),
            snap.buckets.keys.toList(),
        )
        assertEquals(listOf(b), snap.buckets.getValue(InboxTriageBucketsResult.BUCKET_LATER))
        assertEquals(listOf("evt-b", "evt-a"), snap.heapsOrEmpty.map { it.heapId })
        assertEquals(listOf("sig"), snap.anomalyAlertsOrEmpty.map { it.signature })
        assertTrue(snap.usableAsHeapSnapshot())

        store.saveHomeDisplaySnapshot(
            buckets = mapOf(InboxTriageBucketsResult.BUCKET_NOW to listOf(a)),
            memberItems = listOf(a),
        )
        val next = requireNotNull(newStore().loadHomeDisplaySnapshot())
        assertTrue("无分组时清空分组", next.heapsOrEmpty.isEmpty())
        assertFalse(next.usableAsHeapSnapshot())
        assertEquals(listOf(InboxTriageBucketsResult.BUCKET_NOW), next.buckets.keys.toList())
        assertTrue(next.anomalyAlertsOrEmpty.isEmpty())
    }
}
