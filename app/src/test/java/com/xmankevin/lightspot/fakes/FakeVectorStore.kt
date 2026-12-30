package com.xmankevin.lightspot.fakes

import com.xmankevin.lightspot.data.llm.prevec.VectorStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** 内存向量库：记录 insert / removeIds / clear 调用顺序，供预向量化与清理特征化测试断言。 */
class FakeVectorStore(
    private val available: Boolean = true,
) : VectorStore {
    private val vectors = linkedMapOf<String, FloatArray>()
    val insertedIds = mutableListOf<String>()
    val removedIds = mutableListOf<Set<String>>()
    var clearCalls = 0
        private set
    private val contentRevision = MutableStateFlow(0L)
    private val updatedAt = HashMap<String, Long>()

    /** 每次按 id 取向量时要了哪些，用来断言没有整库重读。 */
    val vectorReads = mutableListOf<Set<String>>()

    fun seed(vararg ids: String) {
        ids.forEach { vectors[it] = floatArrayOf(1f) }
    }

    fun ids(): Set<String> = vectors.keys.toSet()

    override suspend fun insert(id: String, vector: FloatArray) {
        vectors[id] = vector
        insertedIds += id
        contentRevision.value = contentRevision.value + 1L
        updatedAt[id] = contentRevision.value
    }

    override suspend fun search(queryVector: FloatArray, k: Int): List<Pair<String, Float>> = emptyList()

    override suspend fun getDimension(): Int = vectors.values.firstOrNull()?.size ?: 0

    override suspend fun getVectorsByIds(ids: Set<String>): Map<String, FloatArray> {
        vectorReads += ids
        return ids.mapNotNull { id -> vectors[id]?.let { id to it } }.toMap()
    }

    override suspend fun updatedAtByIds(ids: Set<String>): Map<String, Long> = updatedAt.filterKeys { it in ids }

    override suspend fun containsIds(ids: Set<String>): Set<String> = ids.filter { it in vectors }.toSet()

    override suspend fun getAllIds(): Set<String> = vectors.keys.toSet()

    override suspend fun removeIds(ids: Set<String>) {
        removedIds += ids
        ids.forEach { vectors.remove(it) }
        contentRevision.value = contentRevision.value + 1L
    }

    override suspend fun clear() {
        clearCalls++
        vectors.clear()
        contentRevision.value = contentRevision.value + 1L
    }

    override fun contentRevisionFlow(): Flow<Long> = contentRevision

    override fun isAvailable(): Boolean = available
}
