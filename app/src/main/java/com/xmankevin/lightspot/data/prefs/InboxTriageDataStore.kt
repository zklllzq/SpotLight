package com.xmankevin.lightspot.data.prefs

import kotlinx.serialization.Serializable

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.xmankevin.lightspot.data.insight.anomaly.AnomalyAlert
import com.xmankevin.lightspot.data.insight.anomaly.EVIDENCE_TIME_PARSE_REV
import com.xmankevin.lightspot.data.insight.anomaly.bumpEvidenceTimeParseLruEpoch
import com.xmankevin.lightspot.data.insight.anomaly.refreshAnomalyEvidenceTimesList
import com.xmankevin.lightspot.data.insight.anomaly.reopenImpreciseEvidenceTimes
import com.xmankevin.lightspot.data.insight.triage.HomeFeedListMode
import com.xmankevin.lightspot.data.insight.triage.InboxTriageBucketsResult
import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMemberOrderPolicy
import com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapUserPolicy
import com.xmankevin.lightspot.data.insight.triage.InboxTriageUserRules
import com.xmankevin.lightspot.data.insight.triage.mergeImportedInboxTriageHeapRecords
import com.xmankevin.lightspot.data.insight.profile.InboxTriageLabelAtRead
import com.xmankevin.lightspot.data.insight.triage.parseHomeFeedListMode
import com.xmankevin.lightspot.data.insight.triage.toStorageValue
import com.xmankevin.lightspot.data.llm.inboxtriage.writeInboxTriageReleaseHeapsDump
import com.xmankevin.lightspot.data.model.FeedItem
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.data.prefs.sql.LegacyListImportCoordinator
import com.xmankevin.lightspot.data.prefs.sql.ListRowJsonEngine
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import com.xmankevin.lightspot.data.prefs.sql.ListSqlTransactionStore
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicBoolean

/** 1.4.9.10 以前的整份 Preferences，仅作一次性导入源。 */
private val Context.inboxTriagePrefs: DataStore<Preferences> by aiAppPreferencesDataStore(
    name = "inbox_triage",
)

@Serializable
data class InboxTriageHeapMember(
    val link: String,
    val bucket: String,
)

@Serializable
data class InboxTriageHeapRecord(
    val heapId: String,
    val title: String,
    val members: List<InboxTriageHeapMember> = emptyList(),
)

@Serializable
data class InboxTriageHomeSnapshot(
    val buckets: Map<String, List<FeedItem>>,
    /**
     * 与分流同次输出的异常提醒。旧快照 JSON 无此字段时可能为 null，读侧用 [anomalyAlertsOrEmpty]。
     */
    val anomalyAlerts: List<AnomalyAlert>? = null,
    val heaps: List<InboxTriageHeapRecord>? = null,
    val snapshotFormat: Int = INBOX_TRIAGE_BUCKETS_SNAPSHOT_FORMAT,
) {
    val anomalyAlertsOrEmpty: List<AnomalyAlert>
        get() = anomalyAlerts.orEmpty()

    val heapsOrEmpty: List<InboxTriageHeapRecord>
        get() = heaps.orEmpty()
}

internal const val INBOX_TRIAGE_BUCKETS_SNAPSHOT_FORMAT = 1
internal const val INBOX_TRIAGE_HEAP_SNAPSHOT_FORMAT = 2

internal fun InboxTriageHomeSnapshot.usableAsHeapSnapshot(): Boolean =
    snapshotFormat >= INBOX_TRIAGE_HEAP_SNAPSHOT_FORMAT && heapsOrEmpty.isNotEmpty()

internal fun InboxTriageHomeSnapshot.shouldRestoreToHomeUi(): Boolean =
    usableAsHeapSnapshot() ||
        buckets.values.any { it.isNotEmpty() } ||
        anomalyAlertsOrEmpty.isNotEmpty()

/** 旧版分组键的 JSON 形态，仅作一次性导入源。 */
@Serializable
internal data class InboxTriageHeapsBlob(
    val heaps: List<InboxTriageHeapRecord> = emptyList(),
)

@Serializable
internal data class InboxTriageUserRulesBlob(
    val merges: List<com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMergeRule> = emptyList(),
    val ignoredSurgeTopics: List<String> = emptyList(),
    val followedHeapTitles: List<String> = emptyList(),
    val memberPlacements: List<com.xmankevin.lightspot.data.insight.triage.InboxTriageMemberPlacement> = emptyList(),
    val lockedHeapTitles: List<com.xmankevin.lightspot.data.insight.triage.InboxTriageLockedHeapTitle> = emptyList(),
    val ignoredSurgeSeeds: Map<String, String> = emptyMap(),
)

/** 三组展示快照的表头：组的先后（含空组）、同次异常提醒、格式号。组内资讯另存一行一条。 */
@Serializable
internal data class InboxTriageHomeSnapshotHeader(
    val bucketOrder: List<String> = emptyList(),
    val anomalyAlerts: List<AnomalyAlert> = emptyList(),
    val snapshotFormat: Int = INBOX_TRIAGE_BUCKETS_SNAPSHOT_FORMAT,
)

/**
 * AI 首页分流库：[ListSqlStore] 一行一条。
 *
 * - 已分流 link、分流标签、分组、三组展示里的资讯各一个命名空间；表头、合并规则、列表模式等标量在状态命名空间。
 * - 跨命名空间的写入（存快照连分组、裁剪已分流连标签、配置导入）在同一事务内提交。
 * - [runPendingFlow]：上一轮分流未正常收尾（如进程被杀、协程取消）时为 true，冷启动后用于重新计算候选并续跑。
 * - [saveHomeDisplaySnapshot] / [loadHomeDisplaySnapshot]：持久化三组展示 + 同次分流异常提醒 + 分组，
 *   避免冷启动后仅内存状态丢失而「列表空了但 done 仍在」或「异常 tip 随进程消失」。
 */
class InboxTriageDataStore(private val context: Context, private val db: ListSqlStore) {
    private val bucketsMutex = Mutex()
    private val heapsMutex = Mutex()
    @Volatile
    private var bucketsCache: InboxTriageHomeSnapshot? = null
    @Volatile
    private var bucketsCacheReady = false
    @Volatile private var evidenceTimeParseChecked = false
    @Volatile
    private var heapsCache: List<InboxTriageHeapRecord> = emptyList()
    @Volatile
    private var heapsCacheReady = false
    @Volatile
    private var listModeCache: HomeFeedListMode = HomeFeedListMode.ORDINARY
    @Volatile
    private var listModeCacheReady = false
    @Volatile
    private var lastTriagedCandidateKeyCache: String? = null
    @Volatile
    private var lastTriagedCandidateKeyCacheReady = false
    @Volatile
    private var userRulesCache: InboxTriageUserRules = InboxTriageUserRules.Empty
    @Volatile
    private var userRulesCacheReady = false
    private val _homeDisplayPeekReady = MutableStateFlow(false)
    val homeDisplayPeekReady: StateFlow<Boolean> = _homeDisplayPeekReady.asStateFlow()
    private val autoRunSuppressed = AtomicBoolean(false)
    private val userCacheClearedFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** 清理分流缓存后通知首页卸掉内存分组并回到普通列表。 */
    val userCacheCleared: SharedFlow<Unit> = userCacheClearedFlow

    fun isAutoRunSuppressed(): Boolean = autoRunSuppressed.get()

    fun clearAutoRunSuppression() {
        autoRunSuppressed.set(false)
    }

    private fun refreshHomeDisplayPeekReady() {
        val ready = bucketsCacheReady && heapsCacheReady && listModeCacheReady
        if (_homeDisplayPeekReady.value != ready) _homeDisplayPeekReady.value = ready
    }

    companion object {
        /** 每个展示分组保留的最大卡片数，避免展示快照无界膨胀（B3）。 */
        private const val MAX_ITEMS_PER_BUCKET = 30
        private val TRIAGE_LABEL_VALUES = setOf("NOW", "LATER", "SKIP")

        private const val NS_DONE_LINKS = "inbox_triage_done_links"
        private const val NS_LABEL_BY_LINK = "inbox_triage_label_by_link"
        private const val NS_HEAPS = "inbox_triage_heaps"
        private const val NS_BUCKET_ITEMS = "inbox_triage_bucket_items"
        private const val STATE_NS = "inbox_triage_state"
        private const val ROW_HOME_SNAPSHOT = "inbox_triage_home_snapshot"
        private const val ROW_USER_RULES = "inbox_triage_user_rules"
        private const val ROW_HOME_LIST_MODE = "inbox_triage_home_list_mode"
        private const val ROW_RUN_PENDING = "inbox_triage_run_pending"
        private const val ROW_FULL_RERUN_PENDING = "inbox_triage_full_rerun_pending"
        private const val ROW_LAST_CANDIDATE_KEY = "inbox_triage_last_candidate_key"
        private const val ROW_EVIDENCE_TIME_PARSE_REV = "inbox_triage_evidence_time_parse_rev"

        /** 组内资讯行键 = 组名 + 分隔符 + 组内位置；按位置而非 link 作键，同组重复 link 也不丢。 */
        private const val BUCKET_ITEM_SEPARATOR = '\u0001'

        private val ALL_NS = listOf(NS_DONE_LINKS, NS_LABEL_BY_LINK, NS_HEAPS, NS_BUCKET_ITEMS, STATE_NS)
        private val SNAPSHOT_NS = listOf(NS_BUCKET_ITEMS, NS_HEAPS, STATE_NS)

        private fun heapKey(index: Int): String = index.toString().padStart(5, '0')
        private fun bucketItemKey(bucket: String, index: Int): String =
            bucket + BUCKET_ITEM_SEPARATOR + index.toString().padStart(4, '0')
    }

    private val heapRows = ListRowJsonEngine(NS_HEAPS, InboxTriageHeapRecord.serializer())
    private val bucketItemRows = ListRowJsonEngine(NS_BUCKET_ITEMS, FeedItem.serializer())
    private val snapshotHeaderRow = ListRowJsonEngine(STATE_NS, InboxTriageHomeSnapshotHeader.serializer())
    private val userRulesRow = ListRowJsonEngine(STATE_NS, InboxTriageUserRulesBlob.serializer())

    private val legacyDoneLinksKey = stringSetPreferencesKey("inbox_triage_done_links")
    private val legacyRunPendingKey = booleanPreferencesKey("inbox_triage_run_pending")
    private val legacyHomeListModeKey = stringPreferencesKey("inbox_triage_home_list_mode")
    private val legacyFullRerunPendingKey = booleanPreferencesKey("inbox_triage_full_rerun_pending")
    private val legacyLastCandidateKey = stringPreferencesKey("inbox_triage_last_candidate_key")
    private val legacySnapshotStore = JsonPreferenceStore<InboxTriageHomeSnapshot?>(
        dataStore = context.inboxTriagePrefs,
        keyName = "inbox_triage_home_snapshot_json",
        serializer = JsonPreferenceStore.serializerOf<InboxTriageHomeSnapshot>(),
        default = null,
    )
    private val legacyHeapsStore = JsonPreferenceStore<InboxTriageHeapsBlob?>(
        dataStore = context.inboxTriagePrefs,
        keyName = "inbox_triage_home_heaps_json",
        serializer = JsonPreferenceStore.serializerOf<InboxTriageHeapsBlob>(),
        default = null,
    )
    private val legacyLabelStore = JsonPreferenceStore<Map<String, String>>(
        dataStore = context.inboxTriagePrefs,
        keyName = "inbox_triage_label_by_link",
        serializer = JsonPreferenceStore.serializerOf<Map<String, String>>(),
        default = emptyMap(),
    )
    private val legacyUserRulesStore = JsonPreferenceStore<InboxTriageUserRulesBlob?>(
        dataStore = context.inboxTriagePrefs,
        keyName = "inbox_triage_user_rules_json",
        serializer = JsonPreferenceStore.serializerOf<InboxTriageUserRulesBlob>(),
        default = null,
    )

    private val legacy = LegacyListImportCoordinator(
        db = db,
        id = "inbox_triage",
        touched = ALL_NS,
        readLegacy = {
            val prefs = context.inboxTriagePrefs.data.first()
            if (prefs.asMap().isEmpty()) null else ({ importLegacy(this, prefs) })
        },
        clearLegacy = {
            if (context.inboxTriagePrefs.data.first().asMap().isNotEmpty()) {
                context.inboxTriagePrefs.edit { it.clear() }
            }
        },
    )

    /** 旧整份 Preferences → 行；旧快照里内嵌的分组（无独立分组键时）一并拆出。 */
    internal fun importLegacy(tx: ListSqlTransactionStore, prefs: Preferences) {
        prefs[legacyDoneLinksKey].orEmpty().forEach { tx.upsert(NS_DONE_LINKS, it) }
        legacyLabelStore.decodeFrom(prefs).forEach { (link, label) -> tx.upsert(NS_LABEL_BY_LINK, link, label) }
        val snapshot = legacySnapshotStore.decodeFrom(prefs)
        val heaps = legacyHeapsStore.decodeFrom(prefs)?.heaps ?: snapshot?.heapsOrEmpty.orEmpty()
        snapshot?.let { writeBucketsSnapshot(tx, it.copy(anomalyAlerts = it.anomalyAlertsOrEmpty, heaps = emptyList())) }
        writeHeaps(tx, sanitizeHeaps(heaps))
        legacyUserRulesStore.decodeFrom(prefs)?.let { userRulesRow.put(tx, ROW_USER_RULES, it) }
        prefs[legacyRunPendingKey]?.let { putFlag(tx, ROW_RUN_PENDING, it) }
        prefs[legacyFullRerunPendingKey]?.let { putFlag(tx, ROW_FULL_RERUN_PENDING, it) }
        putScalar(tx, ROW_HOME_LIST_MODE, prefs[legacyHomeListModeKey])
        putScalar(tx, ROW_LAST_CANDIDATE_KEY, prefs[legacyLastCandidateKey]?.takeIf { it.isNotBlank() })
    }

    // ---- 行读写 ----

    private fun scalar(tx: ListSqlTransactionStore, row: String): String? = tx.row(STATE_NS, row)?.value

    private fun putScalar(tx: ListSqlTransactionStore, row: String, value: String?) {
        if (value == null) tx.delete(STATE_NS, row) else tx.upsert(STATE_NS, row, value)
    }

    private fun flag(tx: ListSqlTransactionStore, row: String): Boolean = scalar(tx, row) == "true"

    private fun putFlag(tx: ListSqlTransactionStore, row: String, value: Boolean) {
        tx.upsert(STATE_NS, row, value.toString())
    }

    private fun readUserRulesBlob(tx: ListSqlTransactionStore): InboxTriageUserRulesBlob =
        userRulesRow.get(tx, ROW_USER_RULES) ?: InboxTriageUserRulesBlob()

    private fun readHeaps(tx: ListSqlTransactionStore): List<InboxTriageHeapRecord> =
        sanitizeHeaps(heapRows.readList(tx))

    private fun writeHeaps(tx: ListSqlTransactionStore, heaps: List<InboxTriageHeapRecord>) {
        heapRows.replaceOrdered(tx, heaps.mapIndexed { index, heap -> heapKey(index) to heap })
    }

    private fun readBucketsSnapshot(tx: ListSqlTransactionStore): InboxTriageHomeSnapshot? {
        val header = snapshotHeaderRow.get(tx, ROW_HOME_SNAPSHOT) ?: return null
        val buckets = LinkedHashMap<String, MutableList<FeedItem>>()
        header.bucketOrder.forEach { buckets[it] = ArrayList() }
        for (row in tx.rows(NS_BUCKET_ITEMS)) {
            val item = bucketItemRows.decode(row) ?: continue
            buckets.getOrPut(row.key.substringBeforeLast(BUCKET_ITEM_SEPARATOR)) { ArrayList() }.add(item)
        }
        return InboxTriageHomeSnapshot(
            buckets = buckets,
            anomalyAlerts = header.anomalyAlerts,
            heaps = emptyList(),
            snapshotFormat = header.snapshotFormat,
        )
    }

    private fun writeBucketsSnapshot(tx: ListSqlTransactionStore, snapshot: InboxTriageHomeSnapshot) {
        snapshotHeaderRow.put(
            tx,
            ROW_HOME_SNAPSHOT,
            InboxTriageHomeSnapshotHeader(
                bucketOrder = snapshot.buckets.keys.toList(),
                anomalyAlerts = snapshot.anomalyAlertsOrEmpty,
                snapshotFormat = snapshot.snapshotFormat,
            ),
        )
        val entries = snapshot.buckets.flatMap { (bucket, items) ->
            items.mapIndexed { index, item -> bucketItemKey(bucket, index) to item }
        }
        bucketItemRows.replaceOrdered(tx, entries)
    }

    private fun clearBucketsSnapshot(tx: ListSqlTransactionStore) {
        tx.delete(STATE_NS, ROW_HOME_SNAPSHOT)
        tx.clear(NS_BUCKET_ITEMS)
    }

    /**
     * 展示快照仅需轻量字段；剥离 [FeedItem.descriptionHtml]（正文 HTML，最大字段）并限制每组数量（B3）。
     */
    private fun sanitizeSnapshotBuckets(
        buckets: Map<String, List<FeedItem>>,
    ): Map<String, List<FeedItem>> = buckets.mapValues { (_, items) ->
        items.take(MAX_ITEMS_PER_BUCKET).map { it.copy(descriptionHtml = null) }
    }

    /** 与内存里挂着的组同一口径：不按条数截断，否则冷启动只剩最早两组、新组丢失。 */
    private fun sanitizeAnomalyAlerts(alerts: List<AnomalyAlert>): List<AnomalyAlert> =
        refreshAnomalyEvidenceTimesList(
            alerts.filter { it.signature.isNotBlank() }.distinctBy { it.signature },
        )

    private fun sanitizeHeaps(heaps: List<InboxTriageHeapRecord>): List<InboxTriageHeapRecord> =
        heaps.mapNotNull { heap ->
            val id = heap.heapId.trim()
            val title = heap.title.trim().ifBlank { id }
            val members = heap.members.filter { it.link.isNotBlank() && it.bucket.isNotBlank() }
            if (id.isEmpty() || members.isEmpty()) null
            else heap.copy(heapId = id, title = title, members = members)
        }

    private fun rulesOf(blob: InboxTriageUserRulesBlob) = InboxTriageUserRules(
        merges = blob.merges,
        ignoredSurgeTopics = blob.ignoredSurgeTopics,
        followedHeapTitles = blob.followedHeapTitles,
        memberPlacements = blob.memberPlacements,
        lockedHeapTitles = blob.lockedHeapTitles,
        ignoredSurgeSeeds = blob.ignoredSurgeSeeds,
    )

    private fun blobOf(rules: InboxTriageUserRules) = InboxTriageUserRulesBlob(
        merges = rules.merges,
        ignoredSurgeTopics = rules.ignoredSurgeTopics,
        followedHeapTitles = rules.followedHeapTitles,
        memberPlacements = rules.memberPlacements,
        lockedHeapTitles = rules.lockedHeapTitles,
        ignoredSurgeSeeds = rules.ignoredSurgeSeeds,
    )

    // ---- 对外接口 ----

    val triageDoneLinksFlow: Flow<Set<String>> = flow {
        legacy.ensure()
        emitAll(db.observe(listOf(NS_DONE_LINKS)) { it.keys(NS_DONE_LINKS) })
    }

    private val skipPromoted = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val skipPromotedToNow: SharedFlow<String> = skipPromoted

    val runPendingFlow: Flow<Boolean> = flow {
        legacy.ensure()
        emitAll(db.observe(listOf(STATE_NS)) { flag(it, ROW_RUN_PENDING) })
    }

    val homeListModeFlow: Flow<HomeFeedListMode> = flow {
        legacy.ensure()
        emitAll(
            db.observe(listOf(STATE_NS)) { tx ->
                scalar(tx, ROW_HOME_LIST_MODE) to scalar(tx, ROW_LAST_CANDIDATE_KEY)
            },
        )
    }.map { (storedMode, lastKey) ->
        parseHomeFeedListMode(storedMode).also { mode ->
            listModeCache = mode
            listModeCacheReady = true
            lastTriagedCandidateKeyCache = lastKey?.takeIf { it.isNotBlank() }
            lastTriagedCandidateKeyCacheReady = true
            refreshHomeDisplayPeekReady()
        }
    }

    fun peekHomeListMode(): HomeFeedListMode? = if (listModeCacheReady) listModeCache else null

    fun peekHomeHeapRecords(): List<InboxTriageHeapRecord>? = if (heapsCacheReady) heapsCache else null

    /** 桶快照已热时返回异常组（可为空列表）；未热返回 null，禁止当成「没有异常」。 */
    fun peekHomeAnomalyAlerts(): List<AnomalyAlert>? =
        if (bucketsCacheReady) bucketsCache?.anomalyAlertsOrEmpty.orEmpty() else null

    fun peekLastTriagedCandidateKey(): String? =
        if (lastTriagedCandidateKeyCacheReady) lastTriagedCandidateKeyCache else null

    fun peekUserRules(): InboxTriageUserRules? =
        if (userRulesCacheReady) userRulesCache else null

    suspend fun getHomeListMode(): HomeFeedListMode = homeListModeFlow.first()

    suspend fun preloadHomeListMode() {
        if (listModeCacheReady) return
        getHomeListMode()
    }

    suspend fun setHomeListMode(mode: HomeFeedListMode) {
        listModeCache = mode
        listModeCacheReady = true
        refreshHomeDisplayPeekReady()
        legacy.ensure()
        db.edit(listOf(STATE_NS)) { putScalar(it, ROW_HOME_LIST_MODE, mode.toStorageValue()) }
    }

    suspend fun getUserRules(): InboxTriageUserRules {
        legacy.ensure()
        val rules = rulesOf(db.query { readUserRulesBlob(it) })
        userRulesCache = rules
        userRulesCacheReady = true
        return rules
    }

    /** 落库前给缺组名的合并规则按已存分组补组名，重新分流后才认得出组（见 [com.xmankevin.lightspot.data.insight.triage.InboxTriageHeapMergeRule]）。 */
    suspend fun setUserRules(rules: InboxTriageUserRules) {
        legacy.ensure()
        val titled = rules.copy(merges = InboxTriageHeapUserPolicy.withRuleTitles(rules.merges, loadHomeHeapRecords()))
        userRulesCache = titled
        userRulesCacheReady = true
        db.edit(listOf(STATE_NS)) { userRulesRow.put(it, ROW_USER_RULES, blobOf(titled)) }
    }

    /** 覆盖安装 / 配置导入后：已存合并规则里是否有能按已存分组补上组名的旧规则。 */
    suspend fun mergeRulesNeedTitles(): Boolean {
        legacy.ensure()
        val merges = db.query { readUserRulesBlob(it) }.merges
        if (merges.isEmpty()) return false
        return InboxTriageHeapUserPolicy.withRuleTitles(merges, loadHomeHeapRecords()) !== merges
    }

    /** 按已存分组给旧合并规则补组名并写回，返回补上的规则条数。 */
    suspend fun fillMergeRuleTitles(): Int {
        legacy.ensure()
        val blob = db.query { readUserRulesBlob(it) }
        val filled = InboxTriageHeapUserPolicy.withRuleTitles(blob.merges, loadHomeHeapRecords())
        if (filled === blob.merges) return 0
        val next = blob.copy(merges = filled)
        db.edit(listOf(STATE_NS)) { userRulesRow.put(it, ROW_USER_RULES, next) }
        userRulesCache = rulesOf(next)
        userRulesCacheReady = true
        return filled.indices.count { filled[it] !== blob.merges[it] }
    }

    suspend fun getLastTriagedCandidateKey(): String? {
        legacy.ensure()
        return db.query { scalar(it, ROW_LAST_CANDIDATE_KEY) }
            ?.takeIf { it.isNotBlank() }
            .also {
                lastTriagedCandidateKeyCache = it
                lastTriagedCandidateKeyCacheReady = true
            }
    }

    suspend fun setLastTriagedCandidateKey(key: String?) {
        val stored = key?.takeIf { it.isNotBlank() }
        lastTriagedCandidateKeyCache = stored
        lastTriagedCandidateKeyCacheReady = true
        legacy.ensure()
        db.edit(listOf(STATE_NS)) { putScalar(it, ROW_LAST_CANDIDATE_KEY, stored) }
    }

    suspend fun getRunPending(): Boolean {
        legacy.ensure()
        return db.query { flag(it, ROW_RUN_PENDING) }
    }

    suspend fun setRunPending(value: Boolean) {
        legacy.ensure()
        db.edit(listOf(STATE_NS)) { putFlag(it, ROW_RUN_PENDING, value) }
    }

    suspend fun markTriageDone(links: Set<String>) {
        if (links.isEmpty()) return
        legacy.ensure()
        db.edit(listOf(NS_DONE_LINKS)) { tx -> links.forEach { tx.upsert(NS_DONE_LINKS, it) } }
    }

    /**
     * 裁剪已分流 link（只增不减会无界膨胀）：只保留与当前 feed 交集的 link（B3，issue-4），分流标签同一事务一起裁。
     * 列表中已不存在的卡片不会再展示，删其 done 记录不会触发重复分流推理；天然有界（≤ feed 条数）。
     */
    suspend fun pruneDoneLinks(currentFeedLinks: Set<String>) {
        legacy.ensure()
        db.edit(listOf(NS_DONE_LINKS, NS_LABEL_BY_LINK)) { tx ->
            tx.deleteAll(NS_DONE_LINKS, tx.keys(NS_DONE_LINKS) - currentFeedLinks)
            tx.deleteAll(NS_LABEL_BY_LINK, tx.keys(NS_LABEL_BY_LINK) - currentFeedLinks)
        }
    }

    suspend fun getTriageLabel(link: String): InboxTriageLabelAtRead {
        legacy.ensure()
        return when (db.query { it.row(NS_LABEL_BY_LINK, link)?.value }?.uppercase()) {
            "NOW" -> InboxTriageLabelAtRead.NOW
            "LATER" -> InboxTriageLabelAtRead.LATER
            "SKIP" -> InboxTriageLabelAtRead.SKIP
            else -> InboxTriageLabelAtRead.UNKNOWN
        }
    }

    suspend fun upsertTriageLabels(buckets: Map<String, List<FeedItem>>) {
        if (buckets.isEmpty()) return
        legacy.ensure()
        db.edit(listOf(NS_LABEL_BY_LINK)) { tx ->
            buckets[InboxTriageBucketsResult.BUCKET_NOW].orEmpty().forEach { tx.upsert(NS_LABEL_BY_LINK, it.link, "NOW") }
            buckets[InboxTriageBucketsResult.BUCKET_LATER].orEmpty().forEach { tx.upsert(NS_LABEL_BY_LINK, it.link, "LATER") }
            buckets[InboxTriageBucketsResult.BUCKET_SKIP].orEmpty().forEach { tx.upsert(NS_LABEL_BY_LINK, it.link, "SKIP") }
        }
    }

    /** 配置导出：link → NOW / LATER / SKIP。 */
    suspend fun loadTriageLabelsForExport(): Map<String, String> {
        legacy.ensure()
        return db.query { tx ->
            tx.rows(NS_LABEL_BY_LINK).mapNotNull { row -> row.value?.let { row.key to it } }.toMap()
        }
    }

    /** 可跳过被收藏或生成文章播客后升为现在读。其它档位不动。标签与分组同一事务写入。 */
    suspend fun promoteSkipToNow(link: String): Boolean {
        if (link.isBlank()) return false
        val heaps = loadHomeHeapRecords()
        val heapSkip = heaps.any { heap ->
            heap.members.any { it.link == link && it.bucket.equals("SKIP", ignoreCase = true) }
        }
        if (getTriageLabel(link) != InboxTriageLabelAtRead.SKIP && !heapSkip) {
            return false
        }
        val next = if (!heapSkip) null else heaps.map { heap ->
            heap.copy(
                members = heap.members.map { member ->
                    if (member.link == link && member.bucket.equals("SKIP", ignoreCase = true)) {
                        member.copy(bucket = "NOW")
                    } else {
                        member
                    }
                },
            )
        }
        if (next != null) {
            heapsMutex.withLock {
                heapsCache = next
                heapsCacheReady = true
            }
        }
        db.edit(listOf(NS_LABEL_BY_LINK, NS_HEAPS)) { tx ->
            tx.upsert(NS_LABEL_BY_LINK, link, "NOW")
            if (next != null) writeHeaps(tx, next)
        }
        skipPromoted.tryEmit(link)
        return true
    }

    /**
     * 三组展示、异常提醒、分组同一事务落库。
     * @param memberItems 分组成员对应的资讯（取发布时间），落库前按 [InboxTriageHeapMemberOrderPolicy] 排好组内次序。
     */
    suspend fun saveHomeDisplaySnapshot(
        buckets: Map<String, List<FeedItem>>,
        anomalyAlerts: List<AnomalyAlert> = emptyList(),
        heaps: List<InboxTriageHeapRecord> = emptyList(),
        memberItems: List<FeedItem>,
    ) {
        val sanitizedHeaps = InboxTriageHeapMemberOrderPolicy.orderRecords(
            sanitizeHeaps(heaps),
            InboxTriageHeapMemberOrderPolicy.pubMsByLink(memberItems),
        )
        val bucketsSnap = InboxTriageHomeSnapshot(
            buckets = sanitizeSnapshotBuckets(buckets),
            anomalyAlerts = sanitizeAnomalyAlerts(anomalyAlerts),
            heaps = emptyList(),
            snapshotFormat = if (sanitizedHeaps.isNotEmpty()) {
                INBOX_TRIAGE_HEAP_SNAPSHOT_FORMAT
            } else {
                INBOX_TRIAGE_BUCKETS_SNAPSHOT_FORMAT
            },
        )
        bucketsMutex.withLock {
            bucketsCache = bucketsSnap
            bucketsCacheReady = true
        }
        heapsMutex.withLock {
            heapsCache = sanitizedHeaps
            heapsCacheReady = true
        }
        refreshHomeDisplayPeekReady()
        legacy.ensure()
        db.edit(SNAPSHOT_NS) { tx ->
            writeBucketsSnapshot(tx, bucketsSnap)
            writeHeaps(tx, sanitizedHeaps)
        }
        writeInboxTriageReleaseHeapsDump(context, sanitizedHeaps)
    }

    private class DiskHome(
        val buckets: InboxTriageHomeSnapshot?,
        val heaps: List<InboxTriageHeapRecord>,
        val listMode: String?,
        val lastCandidateKey: String?,
        val userRules: InboxTriageUserRulesBlob,
    )

    /**
     * 升级一次性：旧版 snippet 优先抽错的证据时间按 URL 优先重写落盘，并抬 LRU epoch。
     * 仅 IO；幂等。本进程确认过版本后不再开写事务（冷启动预载每次都会走到这里）。
     */
    private suspend fun ensureEvidenceTimeParseMigrated() {
        if (evidenceTimeParseChecked) return
        legacy.ensure()
        var bumped = false
        var refreshedSnap: InboxTriageHomeSnapshot? = null
        db.edit(SNAPSHOT_NS) { tx ->
            val rev = scalar(tx, ROW_EVIDENCE_TIME_PARSE_REV)?.toIntOrNull() ?: 0
            if (rev >= EVIDENCE_TIME_PARSE_REV) return@edit
            val snap = readBucketsSnapshot(tx)
            if (snap != null) {
                val alerts = sanitizeAnomalyAlerts(snap.anomalyAlertsOrEmpty).map(::reopenImpreciseEvidenceTimes)
                val next = snap.copy(anomalyAlerts = alerts)
                refreshedSnap = next
                writeBucketsSnapshot(tx, next)
            }
            putScalar(tx, ROW_EVIDENCE_TIME_PARSE_REV, EVIDENCE_TIME_PARSE_REV.toString())
            bumped = true
        }
        evidenceTimeParseChecked = true
        if (bumped) {
            bumpEvidenceTimeParseLruEpoch()
            refreshedSnap?.let { snap ->
                bucketsMutex.withLock {
                    bucketsCache = snap
                    bucketsCacheReady = true
                }
            }
        }
    }

    /** 冷启动一次读齐首页要 peek 的全部状态（单个只读快照）。 */
    suspend fun preloadHomeDisplaySnapshot() {
        if (bucketsCacheReady && heapsCacheReady && listModeCacheReady && userRulesCacheReady) {
            refreshHomeDisplayPeekReady()
            return
        }
        legacy.ensure()
        ensureEvidenceTimeParseMigrated()
        val disk = db.query { tx ->
            DiskHome(
                buckets = readBucketsSnapshot(tx),
                heaps = readHeaps(tx),
                listMode = scalar(tx, ROW_HOME_LIST_MODE),
                lastCandidateKey = scalar(tx, ROW_LAST_CANDIDATE_KEY),
                userRules = readUserRulesBlob(tx),
            )
        }
        if (!bucketsCacheReady) {
            bucketsMutex.withLock {
                if (!bucketsCacheReady) {
                    bucketsCache = disk.buckets
                    bucketsCacheReady = true
                }
            }
        }
        if (!heapsCacheReady) {
            heapsMutex.withLock {
                if (!heapsCacheReady) {
                    heapsCache = disk.heaps
                    heapsCacheReady = true
                }
            }
        }
        if (!listModeCacheReady) {
            listModeCache = parseHomeFeedListMode(disk.listMode)
            listModeCacheReady = true
            lastTriagedCandidateKeyCache = disk.lastCandidateKey?.takeIf { it.isNotBlank() }
            lastTriagedCandidateKeyCacheReady = true
        }
        if (!userRulesCacheReady) {
            userRulesCache = rulesOf(disk.userRules)
            userRulesCacheReady = true
        }
        refreshHomeDisplayPeekReady()
    }

    /** 摘要/每日选材只用三桶，禁止为了摘要去解析主题堆。 */
    suspend fun loadHomeBucketsSnapshot(): InboxTriageHomeSnapshot? {
        if (bucketsCacheReady) return bucketsCache
        ensureEvidenceTimeParseMigrated()
        return bucketsMutex.withLock {
            if (bucketsCacheReady) return@withLock bucketsCache
            legacy.ensure()
            val loaded = db.query { readBucketsSnapshot(it) }
            bucketsCache = loaded
            bucketsCacheReady = true
            refreshHomeDisplayPeekReady()
            loaded
        }
    }

    suspend fun loadHomeHeapRecords(): List<InboxTriageHeapRecord> {
        if (heapsCacheReady) return heapsCache
        return heapsMutex.withLock {
            if (heapsCacheReady) return@withLock heapsCache
            legacy.ensure()
            val loaded = db.query { readHeaps(it) }
            heapsCache = loaded
            heapsCacheReady = true
            refreshHomeDisplayPeekReady()
            loaded
        }
    }

    suspend fun loadHomeDisplaySnapshot(): InboxTriageHomeSnapshot? {
        val buckets = loadHomeBucketsSnapshot()
        val heaps = loadHomeHeapRecords()
        if (buckets == null && heaps.isEmpty()) return null
        val base = buckets ?: InboxTriageHomeSnapshot(buckets = emptyMap())
        return base.copy(
            heaps = heaps,
            snapshotFormat = if (heaps.isNotEmpty()) {
                INBOX_TRIAGE_HEAP_SNAPSHOT_FORMAT
            } else {
                base.snapshotFormat
            },
        )
    }

    /** 覆盖安装 / 配置导入后：已落库分组的组内次序是否不合 [InboxTriageHeapMemberOrderPolicy]。 */
    suspend fun heapMembersNeedReorder(memberItems: List<FeedItem>): Boolean {
        val heaps = loadHomeHeapRecords()
        if (heaps.isEmpty()) return false
        return InboxTriageHeapMemberOrderPolicy.needsReorder(
            heaps,
            InboxTriageHeapMemberOrderPolicy.pubMsByLink(memberItems),
        )
    }

    /** 按 [InboxTriageHeapMemberOrderPolicy] 重排已落库分组的组内成员并写回，返回改动的组数。 */
    suspend fun reorderHeapMembers(memberItems: List<FeedItem>): Int {
        val pubByLink = InboxTriageHeapMemberOrderPolicy.pubMsByLink(memberItems)
        legacy.ensure()
        val changed = heapsMutex.withLock {
            val current = if (heapsCacheReady) heapsCache else db.query { readHeaps(it) }
            val ordered = InboxTriageHeapMemberOrderPolicy.orderRecords(current, pubByLink)
            if (ordered === current) return@withLock 0
            heapsCache = ordered
            heapsCacheReady = true
            db.edit(listOf(NS_HEAPS)) { writeHeaps(it, ordered) }
            ordered.indices.count { ordered[it] !== current[it] }
        }
        if (changed > 0) refreshHomeDisplayPeekReady()
        return changed
    }

    suspend fun clearAll() {
        bucketsMutex.withLock {
            bucketsCache = null
            bucketsCacheReady = true
        }
        heapsMutex.withLock {
            heapsCache = emptyList()
            heapsCacheReady = true
        }
        refreshHomeDisplayPeekReady()
        legacy.ensure()
        db.edit(ALL_NS) { tx ->
            tx.clear(NS_DONE_LINKS)
            putFlag(tx, ROW_RUN_PENDING, false)
            clearBucketsSnapshot(tx)
            tx.clear(NS_HEAPS)
            tx.clear(NS_LABEL_BY_LINK)
            tx.delete(STATE_NS, ROW_USER_RULES)
            tx.delete(STATE_NS, ROW_LAST_CANDIDATE_KEY)
        }
        userRulesCache = InboxTriageUserRules.Empty
        userRulesCacheReady = true
    }

    suspend fun markFullRerunPending() {
        legacy.ensure()
        db.edit(listOf(STATE_NS)) { putFlag(it, ROW_FULL_RERUN_PENDING, true) }
    }

    suspend fun consumeFullRerunPending(): Boolean {
        legacy.ensure()
        return db.edit(listOf(STATE_NS)) { tx ->
            flag(tx, ROW_FULL_RERUN_PENDING).also { pending ->
                if (pending) tx.delete(STATE_NS, ROW_FULL_RERUN_PENDING)
            }
        }
    }

    suspend fun clearUserTriageCache() {
        autoRunSuppressed.set(true)
        clearAll()
        setHomeListMode(HomeFeedListMode.ORDINARY)
        markFullRerunPending()
        userCacheClearedFlow.tryEmit(Unit)
    }

    /**
     * 配置导入。已分流 link、分流标签、分组与本地合并（冲突以本地为准）；
     * 三桶展示 / 异常提醒、列表模式按导入覆盖。导入包缺哪一项，本地那一项原样保留。
     * 不改动分流进行中记号。组内次序由导入后迁移重检统一清洗。全部写入同一事务。
     */
    suspend fun replaceAllForImport(
        doneLinks: Set<String>,
        snapshot: InboxTriageHomeSnapshot?,
        userRules: InboxTriageUserRules? = null,
        importedHeaps: List<InboxTriageHeapRecord>? = null,
        listMode: HomeFeedListMode? = null,
        labelByLink: Map<String, String>? = null,
    ) {
        legacy.ensure()
        bucketsMutex.withLock {
            heapsMutex.withLock {
                val (writtenBuckets, finalHeaps) = db.edit(ALL_NS) { tx ->
                    doneLinks.forEach { tx.upsert(NS_DONE_LINKS, it) }
                    val localSnapshot = readBucketsSnapshot(tx)
                    val localHeaps = readHeaps(tx)
                    val finalHeaps = importedHeaps
                        ?.let { sanitizeHeaps(mergeImportedInboxTriageHeapRecords(localHeaps, sanitizeHeaps(it))) }
                        ?: localHeaps
                    val bucketsSource = snapshot ?: localSnapshot
                    val bucketsOnly = if (bucketsSource != null || finalHeaps.isNotEmpty()) {
                        InboxTriageHomeSnapshot(
                            buckets = sanitizeSnapshotBuckets(bucketsSource?.buckets.orEmpty()),
                            anomalyAlerts = sanitizeAnomalyAlerts(bucketsSource?.anomalyAlertsOrEmpty.orEmpty()),
                            heaps = emptyList(),
                            snapshotFormat = if (finalHeaps.isNotEmpty()) {
                                INBOX_TRIAGE_HEAP_SNAPSHOT_FORMAT
                            } else {
                                INBOX_TRIAGE_BUCKETS_SNAPSHOT_FORMAT
                            },
                        ).also { writeBucketsSnapshot(tx, it) }
                    } else {
                        null
                    }
                    writeHeaps(tx, finalHeaps)
                    labelByLink
                        ?.filter { (link, label) -> link.isNotBlank() && label.uppercase() in TRIAGE_LABEL_VALUES }
                        ?.forEach { (link, label) ->
                            if (!tx.contains(NS_LABEL_BY_LINK, link)) tx.upsert(NS_LABEL_BY_LINK, link, label.uppercase())
                        }
                    if (listMode != null) putScalar(tx, ROW_HOME_LIST_MODE, listMode.toStorageValue())
                    bucketsOnly to finalHeaps
                }
                if (writtenBuckets != null) {
                    bucketsCache = writtenBuckets
                    bucketsCacheReady = true
                }
                heapsCache = finalHeaps
                heapsCacheReady = true
                if (listMode != null) {
                    listModeCache = listMode
                    listModeCacheReady = true
                }
            }
        }
        refreshHomeDisplayPeekReady()
        if (userRules != null) {
            setUserRules(userRules)
        }
    }
}
