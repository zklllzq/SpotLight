package com.xmankevin.lightspot.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.xmankevin.lightspot.data.llm.InterruptedTaskDescriptor
import com.xmankevin.lightspot.data.llm.orchestration.InterruptedTaskIdentity
import com.xmankevin.lightspot.data.prefs.core.JsonPreferenceStore
import com.xmankevin.lightspot.data.prefs.sql.LegacyListImportCoordinator
import com.xmankevin.lightspot.data.prefs.sql.ListSqlStore
import com.xmankevin.lightspot.data.prefs.sql.ListRowJsonEngine
import com.xmankevin.lightspot.data.prefs.sql.ListSqlTransactionStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.Serializable

/** 旧版整表 JSON 键，仅作一次性导入源。 */
private val Context.interruptedTaskDataStore: DataStore<Preferences> by aiAppPreferencesDataStore(
    name = "interrupted_tasks",
)

/** 已中断任务槽位与 JSON 序列化用：ModelSlot 存 name。 */
private fun ModelSlot.toStoreName(): String = name
private fun String.toModelSlot(): ModelSlot = when (this) {
    "ARTICLE" -> ModelSlot.SUMMARY
    else -> try { ModelSlot.valueOf(this) } catch (_: Exception) { ModelSlot.SUMMARY }
}

@Serializable
data class InterruptedTaskDto(
    val taskId: String,
    val slot: String,
    val taskType: String,
    val articleTitle: String?,
    val articleLink: String?,
    val failureType: String?,
    val failureReason: String?,
    val failedAt: Long?,
)

private fun InterruptedTaskDescriptor.toDto() =
    InterruptedTaskDto(
        taskId = taskId,
        slot = slot.toStoreName(),
        taskType = taskType,
        articleTitle = articleTitle,
        articleLink = articleLink,
        failureType = failureType,
        failureReason = failureReason,
        failedAt = failedAt,
    )

internal const val OUTPUT_GARBAGE_FAILURE_TYPE = "OUTPUT_GARBAGE"
internal const val OUTPUT_GARBAGE_FAILURE_REASON = "端侧输出异常（疑似乱码/垃圾内容）"

/** 旧版写入的乱码失败类型，读入时归一为 [OUTPUT_GARBAGE_FAILURE_TYPE]（与 slot "ARTICLE" 同理）。 */
private const val LEGACY_NPU_GARBAGE_FAILURE_TYPE = "NPU_GARBAGE"

private fun InterruptedTaskDto.toDescriptor(): InterruptedTaskDescriptor {
    val legacyGarbage = failureType == LEGACY_NPU_GARBAGE_FAILURE_TYPE
    return InterruptedTaskDescriptor(
        taskId = taskId,
        slot = slot.toModelSlot(),
        taskType = taskType,
        articleTitle = articleTitle,
        articleLink = articleLink,
        failureType = if (legacyGarbage) OUTPUT_GARBAGE_FAILURE_TYPE else failureType,
        failureReason = if (legacyGarbage) OUTPUT_GARBAGE_FAILURE_REASON else failureReason,
        failedAt = failedAt,
    )
}

private const val LEGACY_KEY = "list"

/** 已中断任务：[ListSqlStore] 一行一条（键 = taskId，ord = 登记先后）。 */
class InterruptedTaskDataStore(private val context: Context, private val db: ListSqlStore) {

    private val rows = ListRowJsonEngine("interrupted_tasks", InterruptedTaskDto.serializer())

    private val legacyStore = JsonPreferenceStore<List<InterruptedTaskDto>>(
        dataStore = context.interruptedTaskDataStore,
        keyName = LEGACY_KEY,
        serializer = JsonPreferenceStore.serializerOf<List<InterruptedTaskDto>>(),
        default = emptyList(),
    )

    private val legacy = LegacyListImportCoordinator(
        db = db,
        id = rows.ns,
        touched = listOf(rows.ns),
        readLegacy = {
            val list = legacyStore.read()
            if (list.isEmpty()) null else ({ writeList(this, list) })
        },
        clearLegacy = {
            val key = stringPreferencesKey(LEGACY_KEY)
            if (context.interruptedTaskDataStore.data.first()[key] != null) {
                context.interruptedTaskDataStore.edit { it.remove(key) }
            }
        },
    )

    /** taskId 为主键：同 taskId 只留最后登记的一条。 */
    private fun writeList(tx: ListSqlTransactionStore, list: List<InterruptedTaskDto>) {
        val latestFirst = list.asReversed().distinctBy { it.taskId }
        rows.replaceOrdered(tx, latestFirst.asReversed().map { it.taskId to it })
    }

    /** 读改写在同一事务内完成；[transform] 返回 null 表示不变。 */
    private suspend fun mutate(transform: (List<InterruptedTaskDto>) -> List<InterruptedTaskDto>?) {
        legacy.ensure()
        db.edit(listOf(rows.ns)) { tx ->
            transform(rows.readList(tx))?.let { writeList(tx, it) }
        }
    }

    fun flow(): Flow<List<InterruptedTaskDescriptor>> = flow {
        legacy.ensure()
        emitAll(db.observe(listOf(rows.ns)) { tx -> rows.readList(tx).map { it.toDescriptor() } })
    }

    suspend fun add(descriptor: InterruptedTaskDescriptor) = mutate { list ->
        list.filterNot { InterruptedTaskIdentity.sameRetrySlot(it.toDescriptor(), descriptor) } + descriptor.toDto()
    }

    /** 与 [add] 语义一致（按 taskId 覆盖），显式命名便于调用方表达“入队即登记待重试快照”。 */
    suspend fun upsert(descriptor: InterruptedTaskDescriptor) = add(descriptor)

    suspend fun removeByTaskId(taskId: String) = mutate { list ->
        list.filter { it.taskId != taskId }.takeIf { it.size != list.size }
    }

    suspend fun remove(descriptor: InterruptedTaskDescriptor) = removeByTaskId(descriptor.taskId)

    /** 按业务身份移除（同资讯 + 同任务族），取消收藏或重试入队前清旧卡。 */
    suspend fun removeWhere(predicate: (InterruptedTaskDescriptor) -> Boolean) = mutate { list ->
        list.filterNot { predicate(it.toDescriptor()) }.takeIf { it.size != list.size }
    }

    /** 按 taskId 集合批量移除已中断任务（编辑模式「移除选中」用）。 */
    suspend fun removeByTaskIds(taskIds: Set<String>) {
        if (taskIds.isEmpty()) return
        mutate { list -> list.filter { it.taskId !in taskIds }.takeIf { it.size != list.size } }
    }

    /** 清空全部已中断任务（编辑模式「全部移除」用）。 */
    suspend fun clearAll() = mutate { emptyList() }

    suspend fun getList(): List<InterruptedTaskDescriptor> {
        legacy.ensure()
        return db.query { tx -> rows.readList(tx).map { it.toDescriptor() } }
    }
}
