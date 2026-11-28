package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

import com.xmankevin.lightspot.data.llm.aisearch.resolvePreVecEncodeBatch
import com.xmankevin.lightspot.data.llm.engine.OnDeviceEmbeddingSearchException
import com.xmankevin.lightspot.data.llm.policy.OnDeviceFailureMessages
class PreVecEncodeBatchFailureTest {

    @Test
    fun resolvePreVecEncodeBatch_deferredReturnsNull() {
        assertNull(
            resolvePreVecEncodeBatch(
                deferred = true,
                vectors = null,
                expectedSize = 3,
            ),
        )
    }

    @Test
    fun resolvePreVecEncodeBatch_successReturnsVectors() {
        val vectors = listOf(floatArrayOf(1f), floatArrayOf(2f))
        assertEquals(
            vectors,
            resolvePreVecEncodeBatch(
                deferred = false,
                vectors = vectors,
                expectedSize = 2,
            ),
        )
    }

    @Test(expected = OnDeviceEmbeddingSearchException::class)
    fun resolvePreVecEncodeBatch_nullVectorsThrowsEncodeFailed() {
        resolvePreVecEncodeBatch(
            deferred = false,
            vectors = null,
            expectedSize = 2,
        )
    }

    @Test(expected = OnDeviceEmbeddingSearchException::class)
    fun resolvePreVecEncodeBatch_sizeMismatchThrowsEncodeFailed() {
        resolvePreVecEncodeBatch(
            deferred = false,
            vectors = listOf(floatArrayOf(1f)),
            expectedSize = 2,
        )
    }

    @Test
    fun encodeFailedUsesEmbedEncodeMessage() {
        try {
            resolvePreVecEncodeBatch(
                deferred = false,
                vectors = null,
                expectedSize = 1,
            )
            error("expected OnDeviceEmbeddingSearchException")
        } catch (e: OnDeviceEmbeddingSearchException) {
            assertEquals(OnDeviceEmbeddingSearchException.Kind.ENCODE, e.kind)
            assertEquals(OnDeviceFailureMessages.forEmbedEncodeFailed(), e.message)
        }
    }
}
