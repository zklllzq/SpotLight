package com.xmankevin.lightspot.data.llm.aisearch

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PackedVectorSnapshotTest {

    @Test
    fun empty_snapshot_roundtrip() {
        val snap = PackedVectorSnapshot(dimension = 0, ids = emptyList(), codes = ByteArray(0), scales = FloatArray(0))
        assertTrue(snap.isConsistent())
        val decoded = PackedVectorSnapshot.decode(0, snap.encodeIds(), snap.codes, snap.encodeScales())
        requireNotNull(decoded)
        assertEquals(0, decoded.ids.size)
        assertEquals(0, decoded.codes.size)
    }

    @Test
    fun roundtrip_keepsCodesAndScales() {
        val snap = PackedVectorSnapshot(
            dimension = 2,
            ids = listOf("a", "b"),
            codes = byteArrayOf(127, 0, -5, 9),
            scales = floatArrayOf(0.01f, 0.02f),
        )
        val decoded = requireNotNull(PackedVectorSnapshot.decode(2, snap.encodeIds(), snap.codes, snap.encodeScales()))
        assertEquals(listOf("a", "b"), decoded.ids)
        assertArrayEquals(snap.codes, decoded.codes)
        assertArrayEquals(snap.scales, decoded.scales, 0f)
    }

    @Test
    fun decode_rejects_count_mismatch() {
        val snap = PackedVectorSnapshot(
            dimension = 2,
            ids = listOf("a"),
            codes = byteArrayOf(1, 0, 0, 1),
            scales = floatArrayOf(1f),
        )
        assertTrue(!snap.isConsistent())
        assertNull(PackedVectorSnapshot.decode(2, snap.encodeIds(), snap.codes, snap.encodeScales()))
    }
}
