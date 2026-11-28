package com.xmankevin.lightspot.data.llm.prevec
/**
 * 向量存储占位实现；集成 sqlite-vec/SQLite-Vector 后可替换为真实实现。
 */
class StubVectorStore : VectorStore {

    override suspend fun insert(id: String, vector: FloatArray) {}

    override suspend fun search(queryVector: FloatArray, k: Int): List<Pair<String, Float>> = emptyList()

    override suspend fun getDimension(): Int = 0

    override suspend fun getVectorsByIds(ids: Set<String>): Map<String, FloatArray> = emptyMap()

    override suspend fun containsIds(ids: Set<String>): Set<String> = emptySet()

    override suspend fun getAllIds(): Set<String> = emptySet()

    override suspend fun removeIds(ids: Set<String>) {}

    override suspend fun clear() {}

    override fun isAvailable(): Boolean = false
}
