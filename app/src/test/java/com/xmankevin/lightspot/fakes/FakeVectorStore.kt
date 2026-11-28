package com.xmankevin.lightspot.fakes

import com.xmankevin.lightspot.data.llm.prevec.VectorStore

/** 内存向量库：记录 insert / removeIds / clear 调用顺序，供预向量化与清理特征化测试断言。 */
class FakeVectorStore(
    private val available: Boolean = true,
) : VectorStore {
    private val vectors = linkedMapOf<String, FloatArray>()
    val insertedIds = mutableListOf<String>()
    val removedIds = mutableListOf<Set<String>>()
    var clearCalls = 0
        private set

    fun seed(vararg ids: String) {
        ids.forEach { vectors[it] = floatArrayOf(1f) }
    }

    fun ids(): Set<String> = vectors.keys.toSet()

    override suspend fun insert(id: String, vector: FloatArray) {
        vectors[id] = vector
        insertedIds += id
    }

    override suspend fun search(queryVector: FloatArray, k: Int): List<Pair<String, Float>> = emptyList()

    override suspend fun getDimension(): Int = vectors.values.firstOrNull()?.size ?: 0

    override suspend fun getVectorsByIds(ids: Set<String>): Map<String, FloatArray> =
        ids.mapNotNull { id -> vectors[id]?.let { id to it } }.toMap()

    override suspend fun containsIds(ids: Set<String>): Set<String> = ids.filter { it in vectors }.toSet()

    override suspend fun getAllIds(): Set<String> = vectors.keys.toSet()

    override suspend fun removeIds(ids: Set<String>) {
        removedIds += ids
        ids.forEach { vectors.remove(it) }
    }

    override suspend fun clear() {
        clearCalls++
        vectors.clear()
    }

    override fun isAvailable(): Boolean = available
}
