package com.xmankevin.lightspot.data.prefs

import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.xmankevin.lightspot.data.insight.profile.AiUserProfileHistorySnapshot
import com.xmankevin.lightspot.data.llm.InferenceBackendLabels
import com.xmankevin.lightspot.data.llm.inference.InferenceExecutionDetail
import com.xmankevin.lightspot.data.llm.relabelLegacyNpuHistoryRecord
import com.xmankevin.lightspot.data.llm.inference.InferenceExecutionReport
import com.xmankevin.lightspot.data.llm.inference.InferenceExecutionRuntimeCache
import com.xmankevin.lightspot.data.llm.InferenceTaskRecord
import com.xmankevin.lightspot.data.llm.inference.captureInferenceExecutionRuntimeSnapshot
import com.xmankevin.lightspot.data.llm.inference.stripExecutionDetailFields
import com.xmankevin.lightspot.data.llm.inference.toExecutionDetail
import com.xmankevin.lightspot.data.llm.inference.withExecutionDetail
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

private val Context.inferenceTaskHistoryDataStore: DataStore<Preferences> by aiAppPreferencesDataStore(
    name = "inference_task_history",
)

class InferenceTaskHistoryDataStore(private val context: Context, db: ListSqlStore) {
    private val shards = InferenceTaskHistorySqlStore(
        context = context,
        db = db,
        json = JsonPreferenceStore.sharedJson,
        prefsStore = context.inferenceTaskHistoryDataStore,
    )
    private val epoch = MutableStateFlow(0L)

    @Volatile
    private var lastReadableSlimRecords: List<InferenceTaskRecord> = emptyList()

    companion object {
        private const val TAG = "InferenceTaskHistory"
        private val KEY_HYBRID_MODEL_PIPELINE_MIGRATION_DONE =
            booleanPreferencesKey("hybrid_model_pipeline_migration_v1_done")
        private val KEY_HYBRID_BACKEND_MIGRATION_DONE =
            booleanPreferencesKey("hybrid_podcast_backend_migration_v1_done")
        private const val MAX_RECORDS = 200
    }

    fun recordsFlow(): Flow<List<InferenceTaskRecord>> =
        flow {
            epoch.collect {
                emit(
                    runCatching { snapshotMerged() }.getOrElse { e ->
                        Log.e(TAG, "recordsFlow failed", e)
                        mergeRecordsWithDetails(lastReadableSlimRecords, emptyMap())
                    },
                )
            }
        }

    suspend fun getRecords(): List<InferenceTaskRecord> = snapshotMerged()

    /** 旧 DataStore 整表键或 1.4.9.03 分片文件尚未导入库。 */
    suspend fun needsStorageMigration(): Boolean = shards.needsStorageMigration()

    suspend fun migrateStorageIfNeeded() {
        shards.migrateIfNeeded()
        bump()
    }

    suspend fun exportRecordsForConfig(): List<InferenceTaskRecord> =
        getRecords().forConfigExport()

    suspend fun addRecord(
        record: InferenceTaskRecord,
        capturedExecutionLogLines: List<String>? = null,
        aiProfileBefore: AiUserProfileHistorySnapshot? = null,
        aiProfileAfter: AiUserProfileHistorySnapshot? = null,
    ) {
        val sanitized = record.copy(tokensPerSec = record.tokensPerSec?.takeIf { it.isFinite() })
        val runtimeSnapshot = captureInferenceExecutionRuntimeSnapshot(context)
        val removed = mutate { list, details ->
            val key = recordKey(sanitized)
            val logLines = InferenceExecutionReport.resolvePersistedLogLines(sanitized, capturedExecutionLogLines)
            val baseDetail = sanitized.toExecutionDetail()
            details[key] = (baseDetail ?: InferenceExecutionDetail()).copy(
                executionLogLines = logLines.takeIf { it.isNotEmpty() },
                runtimeSnapshot = runtimeSnapshot,
                aiProfileBefore = aiProfileBefore ?: baseDetail?.aiProfileBefore,
                aiProfileAfter = aiProfileAfter ?: baseDetail?.aiProfileAfter,
            )
            val slim = sanitized.stripExecutionDetailFields()
            val mergedList = listOf(slim) + list
            val (keptList, removedKeys) = trimListToMaxRecords(mergedList, MAX_RECORDS)
            val removedIds = mergedList.filter { recordKey(it) in removedKeys }.map { it.taskId }.toSet()
            val keptKeys = keptList.map { recordKey(it) }.toSet()
            Mutation(keptList, details.filterKeys { it in keptKeys }, removedIds)
        } ?: return
        if (removed.isNotEmpty()) afterHistoryRemoval(removed) else syncRuntimeCachesAfterMutation()
    }

    suspend fun pruneToMaxRecords(max: Int = MAX_RECORDS) {
        if (max <= 0) return
        val removed = mutate { list, details ->
            if (list.size <= max) return@mutate null
            val (keptList, removedKeys) = trimListToMaxRecords(list, max)
            val removedIds = list.filter { recordKey(it) in removedKeys }.map { it.taskId }.toSet()
            Mutation(keptList, details.filterKeys { it !in removedKeys }, removedIds)
        } ?: emptySet()
        if (removed.isNotEmpty()) afterHistoryRemoval(removed) else syncRuntimeCachesAfterMutation()
    }

    suspend fun removeRecordsWithArticleLinks(links: Set<String>) {
        if (links.isEmpty()) return
        afterHistoryRemoval(filterOut { it.articleLink in links })
    }

    suspend fun removeRecordsByTaskIds(taskIds: Set<String>) {
        if (taskIds.isEmpty()) return
        afterHistoryRemoval(filterOut { it.taskId in taskIds })
    }

    fun recordKey(record: InferenceTaskRecord): String = InferenceTaskHistorySqlStore.recordKey(record)

    suspend fun removeRecordsByRecordKeys(keys: Set<String>) {
        if (keys.isEmpty()) return
        afterHistoryRemoval(filterOut { recordKey(it) in keys })
    }

    suspend fun mergeOneForImport(record: InferenceTaskRecord) {
        val sanitized = listOf(record).sanitizeImportedInferenceHistory().firstOrNull() ?: return
        mutate { existing, details ->
            val key = recordKey(sanitized)
            val inlineDetail = sanitized.toExecutionDetail()
            val recordToStore = if (inlineDetail != null) {
                details[key] = inlineDetail
                sanitized.stripExecutionDetailFields()
            } else {
                sanitized
            }
            val capped = (listOf(recordToStore) + existing.filter { recordKey(it) != key }).take(MAX_RECORDS)
            val keptKeys = capped.map { recordKey(it) }.toSet()
            Mutation(capped, details.filterKeys { it in keptKeys }, emptySet())
        }
        syncRuntimeCachesAfterMutation()
    }

    suspend fun clearAllRecords() {
        shards.clearRecordsAndDetails()
        context.inferenceTaskHistoryDataStore.edit { prefs ->
            prefs.remove(KEY_HYBRID_MODEL_PIPELINE_MIGRATION_DONE)
            prefs.remove(KEY_HYBRID_BACKEND_MIGRATION_DONE)
        }
        lastReadableSlimRecords = emptyList()
        bump()
        InferenceExecutionRuntimeCache.pruneOrphans(emptySet())
    }

    suspend fun migrateStaleHybridModelPipelineLabels() {
        val prefs = context.inferenceTaskHistoryDataStore.data.first()
        if (prefs[KEY_HYBRID_MODEL_PIPELINE_MIGRATION_DONE] == true) return
        val result = mutate { list, details ->
            var changed = false
            val migrated = list.map { record ->
                if (InferenceBackendLabels.needsStaleHybridModelPipelineFix(record.backend, record.modelPipeline)) {
                    changed = true
                    record.copy(modelPipeline = InferenceBackendLabels.HYBRID_BACKEND)
                } else record
            }
            if (!changed) return@mutate null
            Mutation(migrated, details, emptySet())
        }
        if (result == null) return
        context.inferenceTaskHistoryDataStore.edit { it[KEY_HYBRID_MODEL_PIPELINE_MIGRATION_DONE] = true }
    }

    suspend fun migrateStaleHybridPodcastBackend() {
        val prefs = context.inferenceTaskHistoryDataStore.data.first()
        if (prefs[KEY_HYBRID_BACKEND_MIGRATION_DONE] == true) return
        val result = mutate { list, details ->
            var changed = false
            val migrated = list.map { slim ->
                val merged = mergeRecordsWithDetails(listOf(slim), details).first()
                if (!InferenceBackendLabels.needsStaleHybridBackendFix(merged)) {
                    slim
                } else {
                    changed = true
                    val fixedPipeline = when {
                        merged.modelPipeline == null -> InferenceBackendLabels.HYBRID_BACKEND
                        InferenceBackendLabels.isPureCloudBackend(merged.modelPipeline) ->
                            InferenceBackendLabels.HYBRID_BACKEND
                        else -> merged.modelPipeline
                    }
                    slim.copy(
                        backend = InferenceBackendLabels.HYBRID_BACKEND,
                        modelPipeline = fixedPipeline,
                    )
                }
            }
            if (!changed) return@mutate null
            Mutation(migrated, details, emptySet())
        }
        if (result == null) return
        context.inferenceTaskHistoryDataStore.edit { it[KEY_HYBRID_BACKEND_MIGRATION_DONE] = true }
    }

    /** 历史里是否还有带旧 NPU 运行标签的记录。 */
    suspend fun hasLegacyNpuLabels(): Boolean =
        getRecords().any { relabelLegacyNpuHistoryRecord(it) != null }

    /**
     * 改写旧 NPU 运行标签（规则见 [relabelLegacyNpuHistoryRecord]）。
     * 列表行与详情行（hardwareBackend 存在详情里）一起改。
     * @return 改写的记录数
     */
    suspend fun rewriteLegacyNpuLabels(): Int {
        var rewritten = 0
        mutate { list, details ->
            val migrated = list.map { slim ->
                val key = recordKey(slim)
                val fixed = relabelLegacyNpuHistoryRecord(
                    mergeRecordsWithDetails(listOf(slim), details).first(),
                ) ?: return@map slim
                rewritten++
                details[key]?.let { detail ->
                    details[key] = detail.copy(hardwareBackend = fixed.hardwareBackend)
                }
                fixed.stripExecutionDetailFields()
            }
            if (rewritten == 0) return@mutate null
            Mutation(migrated, details, emptySet())
        }
        return rewritten
    }

    internal suspend fun resetHybridBackendMigrationForTest() {
        context.inferenceTaskHistoryDataStore.edit { prefs ->
            prefs.remove(KEY_HYBRID_BACKEND_MIGRATION_DONE)
        }
    }

    internal suspend fun resetHybridModelPipelineMigrationForTest() {
        context.inferenceTaskHistoryDataStore.edit { prefs ->
            prefs.remove(KEY_HYBRID_MODEL_PIPELINE_MIGRATION_DONE)
        }
    }

    suspend fun needsEngineOwnedMigrations(): Boolean {
        val prefs = context.inferenceTaskHistoryDataStore.data.first()
        return prefs[KEY_HYBRID_MODEL_PIPELINE_MIGRATION_DONE] != true ||
            prefs[KEY_HYBRID_BACKEND_MIGRATION_DONE] != true ||
            shards.needsStorageMigration()
    }

    suspend fun migrateAndPruneExecutionDetailCache() {
        mutate { list, details ->
            val migrated = list.map { record ->
                val key = recordKey(record)
                val inline = record.toExecutionDetail()
                if (inline != null) {
                    details[key] = inline
                    record.stripExecutionDetailFields()
                } else record
            }
            val keptKeys = migrated.map { recordKey(it) }.toSet()
            Mutation(migrated, details.filterKeys { it in keptKeys }, emptySet())
        }
        syncRuntimeCachesAfterMutation()
    }

    internal suspend fun overwriteRawRecordsJsonForTest(json: String) {
        shards.overwriteRawRecordsJsonForTest(json)
        bump()
    }

    internal suspend fun rawRecordsJsonForTest(): String? = shards.rawRecordsJsonForTest()

    internal fun corruptShardFilesForTest(): List<java.io.File> = shards.corruptFilesForTest()

    private suspend fun snapshotMerged(): List<InferenceTaskRecord> {
        val (slim, details) = shards.load()
        lastReadableSlimRecords = slim
        return mergeRecordsWithDetails(slim, details)
    }

    private suspend fun filterOut(predicate: (InferenceTaskRecord) -> Boolean): Set<String> {
        return mutate { list, details ->
            val removed = list.filter(predicate)
            if (removed.isEmpty()) return@mutate null
            val keys = removed.map { recordKey(it) }.toSet()
            Mutation(
                list.filterNot(predicate),
                details.filterKeys { it !in keys },
                removed.map { it.taskId }.toSet(),
            )
        } ?: emptySet()
    }

    private data class Mutation(
        val list: List<InferenceTaskRecord>,
        val details: Map<String, InferenceExecutionDetail>,
        val removedTaskIds: Set<String>,
    )

    private suspend fun mutate(
        block: (List<InferenceTaskRecord>, MutableMap<String, InferenceExecutionDetail>) -> Mutation?,
    ): Set<String>? {
        val loaded = shards.loadForMutation(lastReadableSlimRecords) ?: return null
        val mutation = block(loaded.first, loaded.second.toMutableMap()) ?: return emptySet()
        shards.persist(mutation.list, mutation.details)
        lastReadableSlimRecords = mutation.list
        bump()
        return mutation.removedTaskIds
    }

    private fun bump() {
        epoch.value = epoch.value + 1
    }

    private suspend fun afterHistoryRemoval(removedTaskIds: Set<String>) {
        InferenceExecutionRuntimeCache.purgeForTaskIds(removedTaskIds)
        syncRuntimeCachesAfterMutation()
    }

    private suspend fun syncRuntimeCachesAfterMutation() {
        val records = getRecords()
        val retained = records.map { it.taskId }.toSet()
        val coordinator = com.xmankevin.lightspot.data.llm.orchestration.InferenceExecutionGraph.runtime
            ?.inferenceTaskCoordinator
        val activeQueueIds = coordinator?.liveQueueTaskIds().orEmpty()
        InferenceExecutionRuntimeCache.pruneOrphans(retained + activeQueueIds)
    }

    private fun trimListToMaxRecords(
        list: List<InferenceTaskRecord>,
        max: Int,
    ): Pair<List<InferenceTaskRecord>, Set<String>> {
        if (list.size <= max) return list to emptySet()
        val sorted = list.sortedByDescending { it.completedAt }
        val kept = sorted.take(max)
        val keptKeys = kept.map { recordKey(it) }.toSet()
        val removedKeys = sorted.drop(max).map { recordKey(it) }.toSet()
        return kept to removedKeys
    }

    private fun mergeRecordsWithDetails(
        list: List<InferenceTaskRecord>,
        details: Map<String, InferenceExecutionDetail>,
    ): List<InferenceTaskRecord> =
        list.map { record ->
            val detail = details[recordKey(record)]
            if (detail == null && record.toExecutionDetail() != null) {
                record
            } else {
                record.withExecutionDetail(detail)
            }
        }
}
