package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

import com.xmankevin.lightspot.data.llm.engine.OpenClChunkWarmupSizes
import com.xmankevin.lightspot.data.llm.engine.OpenClRuntimeCachePolicy
class OpenClRuntimeCachePolicyTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun size1Cache_skipsSize1ButNeedsGpuRuntimeRest() {
        val dir = tmp.newFolder("opencl")
        val f = java.io.File(dir, "model_1_mnn_cachefile.bin")
        f.writeBytes(ByteArray(1_001_648))
        assertFalse(OpenClRuntimeCachePolicy.isSerialChunkCacheReady(dir))
        assertEquals(setOf(1), OpenClRuntimeCachePolicy.inferCompletedSizes(dir))
        assertArrayEquals(
            intArrayOf(2, 4, 8, 16, 32, 64, 128, 256, 512),
            OpenClRuntimeCachePolicy.sizesNeedingWarmup(dir),
        )
    }

    @Test
    fun serialChunkCache_isReady() {
        val dir = tmp.newFolder("opencl_full")
        val f = java.io.File(dir, "model_1_mnn_cachefile.bin")
        f.writeBytes(ByteArray(3_700_000))
        OpenClRuntimeCachePolicy.markRuntimeChunkLimits(dir)
        assertTrue(OpenClRuntimeCachePolicy.isSerialChunkCacheReady(dir))
        assertArrayEquals(intArrayOf(), OpenClRuntimeCachePolicy.sizesNeedingWarmup(dir))
    }

    @Test
    fun legacyFullCache_withoutRuntimeLimits_recompilesPaddedSizes() {
        val dir = tmp.newFolder("opencl_legacy")
        java.io.File(dir, "model_1_mnn_cachefile.bin").writeBytes(ByteArray(3_700_000))
        OpenClRuntimeCachePolicy.markSerialComplete(dir)
        assertTrue(OpenClRuntimeCachePolicy.isSerialChunkCacheReady(dir))
        assertArrayEquals(
            intArrayOf(2, 4, 8, 16, 32),
            OpenClRuntimeCachePolicy.sizesNeedingWarmup(dir),
        )
    }

    @Test
    fun sidecar_resumesFromLastCompletedSize() {
        val dir = tmp.newFolder("opencl_resume")
        java.io.File(dir, "model_1_mnn_cachefile.bin").writeBytes(ByteArray(1_001_648))
        OpenClRuntimeCachePolicy.recordCompletedSize(dir, 1)
        OpenClRuntimeCachePolicy.recordCompletedSize(dir, 64)
        assertEquals(setOf(1, 64), OpenClRuntimeCachePolicy.inferCompletedSizes(dir))
        assertArrayEquals(
            intArrayOf(2, 4, 8, 16, 32, 128, 256, 512),
            OpenClRuntimeCachePolicy.sizesNeedingWarmup(dir),
        )
    }

    @Test
    fun partialSize16Cache_isNotReady() {
        val dir = tmp.newFolder("opencl_partial")
        java.io.File(dir, "model_1_mnn_cachefile.bin").writeBytes(ByteArray(2_122_152))
        OpenClRuntimeCachePolicy.recordCompletedSize(dir, 2)
        OpenClRuntimeCachePolicy.recordCompletedSize(dir, 4)
        OpenClRuntimeCachePolicy.recordCompletedSize(dir, 8)
        OpenClRuntimeCachePolicy.recordCompletedSize(dir, 16)
        assertFalse(OpenClRuntimeCachePolicy.isSerialChunkCacheReady(dir))
        assertFalse(OpenClRuntimeCachePolicy.snapshotReadyCache(dir))
        assertArrayEquals(
            OpenClChunkWarmupSizes.SERIAL,
            OpenClRuntimeCachePolicy.sizesNeedingWarmup(dir),
        )
    }

    @Test
    fun restoreReadySnapshot_afterLoadClobber() {
        val dir = tmp.newFolder("opencl_snap")
        val live = java.io.File(dir, "model_1_mnn_cachefile.bin")
        live.writeBytes(ByteArray(3_728_116))
        assertTrue(OpenClRuntimeCachePolicy.snapshotReadyCache(dir))
        val snap = java.io.File(dir, OpenClRuntimeCachePolicy.READY_SNAPSHOT_FILE)
        assertTrue(snap.length() >= OpenClRuntimeCachePolicy.MIN_SERIAL_CHUNK_CACHE_BYTES)
        live.writeBytes(ByteArray(1_012_400))
        assertFalse(OpenClRuntimeCachePolicy.isSerialChunkCacheReady(dir))
        assertTrue(OpenClRuntimeCachePolicy.restoreReadyCacheIfClobbered(dir))
        assertTrue(OpenClRuntimeCachePolicy.isSerialChunkCacheReady(dir))
        assertEquals(3_728_116L, live.length())
        assertEquals(
            OpenClChunkWarmupSizes.GPU_RUNTIME.toSet(),
            OpenClRuntimeCachePolicy.inferCompletedSizes(dir),
        )
        assertArrayEquals(
            intArrayOf(2, 4, 8, 16, 32),
            OpenClRuntimeCachePolicy.sizesNeedingWarmup(dir),
        )
    }

    @Test
    fun sidecarComplete_butFileClobbered_withoutSnapshot_needsGpuRuntime() {
        val dir = tmp.newFolder("opencl_lie")
        java.io.File(dir, "model_1_mnn_cachefile.bin").writeBytes(ByteArray(1_012_400))
        OpenClRuntimeCachePolicy.markSerialComplete(dir)
        assertFalse(OpenClRuntimeCachePolicy.isSerialChunkCacheReady(dir))
        assertArrayEquals(
            intArrayOf(2, 4, 8, 16, 32, 64, 128, 256, 512),
            OpenClRuntimeCachePolicy.sizesNeedingWarmup(dir),
        )
    }

    @Test
    fun sidecarComplete_withReadySnapshot_stillRecompilesLegacyPaddedSizes() {
        val dir = tmp.newFolder("opencl_snap_small")
        val live = java.io.File(dir, "model_1_mnn_cachefile.bin")
        live.writeBytes(ByteArray(2_500_000))
        OpenClRuntimeCachePolicy.markGpuRuntimeComplete(dir)
        assertTrue(OpenClRuntimeCachePolicy.snapshotReadyCache(dir))
        live.writeBytes(ByteArray(1_012_400))
        OpenClRuntimeCachePolicy.markSerialComplete(dir)
        assertFalse(OpenClRuntimeCachePolicy.isSerialChunkCacheReady(dir))
        assertTrue(OpenClRuntimeCachePolicy.restoreReadyCacheIfClobbered(dir))
        assertTrue(OpenClRuntimeCachePolicy.isSerialChunkCacheReady(dir))
        assertArrayEquals(
            intArrayOf(2, 4, 8, 16, 32),
            OpenClRuntimeCachePolicy.sizesNeedingWarmup(dir),
        )
    }

    @Test
    fun snapshotReadyCache_doesNotClobberExistingSnapshotWithSize1Live() {
        val dir = tmp.newFolder("opencl_no_clobber")
        val live = java.io.File(dir, "model_1_mnn_cachefile.bin")
        live.writeBytes(ByteArray(2_500_000))
        OpenClRuntimeCachePolicy.markGpuRuntimeComplete(dir)
        assertTrue(OpenClRuntimeCachePolicy.snapshotReadyCache(dir))
        live.writeBytes(ByteArray(1_001_648))
        assertFalse(OpenClRuntimeCachePolicy.snapshotReadyCache(dir))
        assertEquals(2_500_000L, OpenClRuntimeCachePolicy.readySnapshotBytes(dir))
    }
}
