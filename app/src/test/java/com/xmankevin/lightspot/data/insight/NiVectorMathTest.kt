package com.xmankevin.lightspot.data.insight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.insight.store.cosineSimilarityFloatVectors
import com.xmankevin.lightspot.data.insight.store.maxCosineWithPrototypeVectors
class NiVectorMathTest {

    @Test
    fun cosineSimilarity_identicalVectors_isOne() {
        val v = floatArrayOf(3f, 4f)
        assertEquals(1f, cosineSimilarityFloatVectors(v, v), 0.001f)
    }

    @Test
    fun cosineSimilarity_orthogonalVectors_isZero() {
        val a = floatArrayOf(1f, 0f)
        val b = floatArrayOf(0f, 1f)
        assertEquals(0f, cosineSimilarityFloatVectors(a, b), 0.001f)
    }

    @Test
    fun maxCosineWithPrototypeVectors_returnsHighestMatch() {
        val vec = floatArrayOf(1f, 0f)
        val protos = listOf(floatArrayOf(0f, 1f), floatArrayOf(1f, 0f))
        assertEquals(1f, maxCosineWithPrototypeVectors(vec, protos), 0.001f)
    }
}
