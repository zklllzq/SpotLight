package com.xmankevin.lightspot.data.llm.aisearch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class PackedVectorIndexTest {

    private fun unit(vararg xs: Float) = PackedVectorIndex.normalize(xs)

    @Test
    fun search_ranksByCosine_afterInsertOverwriteAndRemove() {
        val index = PackedVectorIndex()
        index.insert("a", unit(1f, 0f, 0f))
        index.insert("b", unit(0f, 1f, 0f))
        index.insert("c", unit(0.8f, 0.2f, 0f))
        val query = floatArrayOf(1f, 0f, 0f)
        assertEquals(listOf("a", "c"), index.search(query, 2).map { it.first })

        index.insert("a", unit(0f, 0f, 1f))
        assertEquals("同 id 原位覆盖，不新增行", 3, index.size())
        assertEquals("c", index.search(query, 1).single().first)

        index.removeIds(setOf("c"))
        assertEquals(listOf("b", "a"), index.search(floatArrayOf(0f, 1f, 0.1f), 2).map { it.first })
        assertEquals(2, index.size())
    }

    @Test
    fun int8Scores_approximateExactCosine() {
        val rnd = Random(7)
        val dim = 384
        val index = PackedVectorIndex()
        val rows = (0 until 200).map { i -> "r$i" to unit(*FloatArray(dim) { rnd.nextFloat() * 2 - 1 }) }
        index.replaceAllFromVectors(rows)
        val query = FloatArray(dim) { rnd.nextFloat() * 2 - 1 }
        val qn = PackedVectorIndex.normalize(query)
        val exact = rows.associate { (id, v) -> id to v.indices.sumOf { (v[it] * qn[it]).toDouble() }.toFloat() }
        val approx = index.search(query, 10)
        approx.forEach { (id, score) -> assertTrue("$id 误差过大", abs(score - exact.getValue(id)) < 0.02f) }
        val exactTop = exact.entries.sortedByDescending { it.value }.take(10).map { it.key }.toSet()
        assertTrue("top-10 重合度", approx.count { it.first in exactTop } >= 8)
    }

    @Test
    fun manyInserts_growAmortized_andKeepAllRows() {
        val index = PackedVectorIndex()
        val rnd = Random(11)
        val vectors = (0 until 5_000).map { unit(*FloatArray(64) { rnd.nextFloat() * 2 - 1 }) }
        vectors.forEachIndexed { i, v -> index.insert("id$i", v) }
        assertEquals(5_000, index.size())
        val hit = index.search(vectors[4321], 1).single()
        assertEquals("id4321", hit.first)
        assertTrue("自身相似度应接近 1：${hit.second}", hit.second > 0.98f)
    }

    @Test
    fun snapshot_roundtrip_keeps_search_order() {
        val index = PackedVectorIndex()
        index.replaceAllFromVectors(listOf("a" to unit(1f, 0f, 0f), "b" to unit(0f, 1f, 0f)))
        val snap = index.toSnapshot()
        val decoded = requireNotNull(PackedVectorSnapshot.decode(snap.dimension, snap.encodeIds(), snap.codes, snap.encodeScales()))
        val restored = PackedVectorIndex()
        restored.restore(decoded)
        val query = floatArrayOf(1f, 0f, 0f)
        assertEquals(index.search(query, 2), restored.search(query, 2))
    }

    @Test
    fun quantize_zeroVector_isSafe() {
        val out = ByteArray(3)
        assertEquals(0f, PackedVectorIndex.quantizeInto(FloatArray(3), out, 0))
        assertTrue(out.all { it == 0.toByte() })
    }
}
