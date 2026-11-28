package com.xmankevin.lightspot.data.podcast

import kotlinx.serialization.Serializable

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.xmankevin.lightspot.data.prefs.aiAppPreferencesDataStore
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.data.prefs.sql.LegacyListImportCoordinator
import com.xmankevin.lightspot.data.prefs.sql.ListRowJsonEngine
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import com.xmankevin.lightspot.util.concurrent.snapshotConcurrentKeys
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

@Serializable
data class PodcastPlaybackPositionRecord(
    val podcastId: String,
    val positionMs: Long,
    val updatedAtMs: Long,
    val completed: Boolean,
)

/** 进度持久化：按条写入 / 删除，不整表回写。 */
interface PodcastPlaybackPositionBackend {
    suspend fun loadAll(): Map<String, PodcastPlaybackPositionRecord>
    suspend fun put(record: PodcastPlaybackPositionRecord)
    suspend fun delete(podcastId: String)
}

/** 旧版整表 JSON 键，仅作一次性导入源。 */
private val Context.podcastPlaybackPositionDataStore: DataStore<Preferences> by aiAppPreferencesDataStore(
    name = "podcast_playback_positions",
)

private const val LEGACY_KEY = "records"

/** [ListSqlStore] 命名空间一行一条（键 = 播客 id，ts = 更新时间）。 */
class SqlPodcastPlaybackPositionStore(
    private val context: Context,
    private val db: ListSqlStore,
) : PodcastPlaybackPositionBackend {

    private val rows = ListRowJsonEngine("podcast_playback_positions", PodcastPlaybackPositionRecord.serializer())

    private val legacyStore = JsonPreferenceStore<Map<String, PodcastPlaybackPositionRecord>>(
        dataStore = context.podcastPlaybackPositionDataStore,
        keyName = LEGACY_KEY,
        serializer = JsonPreferenceStore.serializerOf<Map<String, PodcastPlaybackPositionRecord>>(),
        default = emptyMap(),
    )

    private val legacy = LegacyListImportCoordinator(
        db = db,
        id = rows.ns,
        touched = listOf(rows.ns),
        readLegacy = {
            val map = legacyStore.read()
            if (map.isEmpty()) null else ({
                rows.replaceOrdered(this, map.entries.map { it.key to it.value }, tsOf = { it.updatedAtMs })
            })
        },
        clearLegacy = {
            val key = stringPreferencesKey(LEGACY_KEY)
            if (context.podcastPlaybackPositionDataStore.data.first()[key] != null) {
                context.podcastPlaybackPositionDataStore.edit { it.remove(key) }
            }
        },
    )

    override suspend fun loadAll(): Map<String, PodcastPlaybackPositionRecord> {
        legacy.ensure()
        return db.query { rows.readMap(it) }
    }

    override suspend fun put(record: PodcastPlaybackPositionRecord) {
        legacy.ensure()
        db.edit(listOf(rows.ns)) { rows.putKeepingOrder(it, record.podcastId, record, ts = record.updatedAtMs) }
    }

    override suspend fun delete(podcastId: String) {
        legacy.ensure()
        db.edit(listOf(rows.ns)) { it.delete(rows.ns, podcastId) }
    }
}

/**
 * 独立进度记忆。禁止经 [com.xmankevin.lightspot.data.prefs.PodcastDataStore.updatePlaybackPosition] 重写整份播客 JSON。
 */
class PodcastPlaybackPositionStore(
    private val backend: PodcastPlaybackPositionBackend,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private val gate = Mutex()
    private val perId = ConcurrentHashMap<String, Mutex>()
    private val cache = ConcurrentHashMap<String, PodcastPlaybackPositionRecord>()
    @Volatile
    private var loaded = false

    suspend fun get(podcastId: String): PodcastPlaybackPositionRecord? {
        ensureLoaded()
        return cache[podcastId]
    }

    suspend fun ids(): Set<String> {
        ensureLoaded()
        return snapshotConcurrentKeys(cache)
    }

    suspend fun positionMsOrZero(podcastId: String): Long =
        get(podcastId)?.takeUnless { it.completed }?.positionMs?.coerceAtLeast(0L) ?: 0L

    /** 已有记录（含 completed=0）不覆盖。返回是否写入。 */
    suspend fun putIfAbsent(podcastId: String, positionMs: Long, completed: Boolean = false): Boolean {
        if (podcastId.isBlank() || (!completed && positionMs <= 0L)) return false
        idLock(podcastId).withLock {
            ensureLoaded()
            if (cache.containsKey(podcastId)) return false
            write(record(podcastId, positionMs, completed))
            return true
        }
    }

    suspend fun upsert(podcastId: String, positionMs: Long, completed: Boolean) {
        if (podcastId.isBlank()) return
        idLock(podcastId).withLock {
            ensureLoaded()
            write(record(podcastId, positionMs, completed))
        }
    }

    suspend fun delete(podcastId: String) {
        if (podcastId.isBlank()) return
        idLock(podcastId).withLock {
            ensureLoaded()
            if (!cache.containsKey(podcastId)) return
            backend.delete(podcastId)
            cache.remove(podcastId)
        }
    }

    private fun record(podcastId: String, positionMs: Long, completed: Boolean) = PodcastPlaybackPositionRecord(
        podcastId = podcastId,
        positionMs = if (completed) 0L else positionMs.coerceAtLeast(0L),
        updatedAtMs = clockMs(),
        completed = completed,
    )

    private suspend fun write(record: PodcastPlaybackPositionRecord) {
        backend.put(record)
        cache[record.podcastId] = record
    }

    private suspend fun ensureLoaded() {
        if (loaded) return
        gate.withLock {
            if (loaded) return
            cache.putAll(backend.loadAll())
            loaded = true
        }
    }

    private fun idLock(podcastId: String): Mutex =
        perId.getOrPut(podcastId) { Mutex() }
}
