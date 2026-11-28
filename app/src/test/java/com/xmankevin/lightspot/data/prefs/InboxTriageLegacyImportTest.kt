package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.test.core.app.ApplicationProvider
import com.xmankevin.lightspot.data.insight.profile.InboxTriageLabelAtRead
import com.xmankevin.lightspot.data.insight.triage.HomeFeedListMode
import com.xmankevin.lightspot.data.insight.triage.InboxTriageBucketsResult
import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMergeRule
import com.xmankevin.lightspot.data.json.LightSpotJsonEngine
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 1.4.9.10 分流库从整份 Preferences 改行存储：旧形态各键逐一落到行里。
 * 不经私有 `aiAppPreferencesDataStore` 委托写旧文件（JVM 内单例，跨测试串文件），直接喂 [InboxTriageDataStore.importLegacy]。
 */
@RunWith(RobolectricTestRunner::class)
class InboxTriageLegacyImportTest {

    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val json = LightSpotJsonEngine.shared

    private fun item(link: String) = FeedItem(title = link, link = link, description = "d", pubDate = "", source = "S")

    @Test
    fun legacyPreferences_withHeapsEmbeddedInSnapshot_landInRows() = runBlocking {
        val a = item("https://a")
        val b = item("https://b")
        val embeddedHeap = InboxTriageHeapRecord("evt-a", "甲", listOf(InboxTriageHeapMember(a.link, "SKIP")))
        val legacySnapshot = InboxTriageHomeSnapshot(
            buckets = linkedMapOf(
                InboxTriageBucketsResult.BUCKET_NOW to listOf(a),
                InboxTriageBucketsResult.BUCKET_LATER to listOf(b),
            ),
            anomalyAlerts = null,
            heaps = listOf(embeddedHeap),
            snapshotFormat = 2,
        )
        val prefs = mutablePreferencesOf(
            stringSetPreferencesKey("inbox_triage_done_links") to setOf(a.link, b.link),
            booleanPreferencesKey("inbox_triage_run_pending") to true,
            booleanPreferencesKey("inbox_triage_full_rerun_pending") to true,
            stringPreferencesKey("inbox_triage_home_list_mode") to "ai",
            stringPreferencesKey("inbox_triage_last_candidate_key") to "cand-old",
            stringPreferencesKey("inbox_triage_home_snapshot_json") to
                json.encodeToString(InboxTriageHomeSnapshot.serializer(), legacySnapshot),
            stringPreferencesKey("inbox_triage_label_by_link") to
                json.encodeToString(kotlinx.serialization.serializer<Map<String, String>>(), mapOf(a.link to "SKIP", b.link to "LATER")),
            stringPreferencesKey("inbox_triage_user_rules_json") to
                json.encodeToString(
                    InboxTriageUserRulesBlob.serializer(),
                    InboxTriageUserRulesBlob(merges = listOf(InboxTriageHeapMergeRule("evt-a", "evt-b"))),
                ),
        )
        val db = ListSqlStore(ctx)
        val importer = InboxTriageDataStore(ctx, db)
        db.edit(emptyList()) { tx ->
            importer.importLegacy(tx, prefs)
            tx.setMeta("imported:inbox_triage", "1")
        }

        val store = InboxTriageDataStore(ctx, ListSqlStore(ctx))
        assertEquals(setOf(a.link, b.link), store.triageDoneLinksFlow.first())
        assertTrue(store.getRunPending())
        assertEquals(HomeFeedListMode.AI, store.getHomeListMode())
        assertEquals("cand-old", store.getLastTriagedCandidateKey())
        assertEquals(InboxTriageLabelAtRead.SKIP, store.getTriageLabel(a.link))
        assertEquals(mapOf(a.link to "SKIP", b.link to "LATER"), store.loadTriageLabelsForExport())
        assertEquals(listOf("evt-a"), store.getUserRules().merges.map { it.sourceCatalogId })

        val snap = requireNotNull(store.loadHomeDisplaySnapshot())
        assertEquals(
            listOf(InboxTriageBucketsResult.BUCKET_NOW, InboxTriageBucketsResult.BUCKET_LATER),
            snap.buckets.keys.toList(),
        )
        assertEquals(listOf(a), snap.buckets.getValue(InboxTriageBucketsResult.BUCKET_NOW))
        assertTrue("旧快照内嵌分组拆进分组行", snap.usableAsHeapSnapshot())
        assertEquals(listOf(embeddedHeap), store.loadHomeHeapRecords())
        assertTrue(store.consumeFullRerunPending())
    }
}
