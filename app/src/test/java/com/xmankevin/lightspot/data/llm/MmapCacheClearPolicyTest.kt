package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.test.guard.readCode
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

import com.xmankevin.lightspot.data.llm.engine.OpenClRuntimeCachePolicy
import com.xmankevin.lightspot.data.llm.policy.MmapCacheClearPolicy
class MmapCacheClearPolicyTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun isRuntimeCachefileName_matchesBinSuffixes() {
        assertTrue(MmapCacheClearPolicy.isRuntimeCachefileName("model_123_mnn_cachefile.bin"))
        assertTrue(MmapCacheClearPolicy.isRuntimeCachefileName(".mnn_cachefile.bin"))
        assertFalse(MmapCacheClearPolicy.isRuntimeCachefileName("weights.static"))
        assertFalse(MmapCacheClearPolicy.isRuntimeCachefileName(".mnn_cache_version"))
    }

    @Test
    fun clearDirectory_nestedMmapRoot_preservesCachefilesUnderSlots() {
        val mmapRoot = tmp.newFolder("mmap")
        val main = File(mmapRoot, "SUMMARY/main").also { it.mkdirs() }
        val lite = File(mmapRoot, "SUMMARY/main_lite").also { it.mkdirs() }
        val mainCache = File(main, "model_1_mnn_cachefile.bin").also { it.writeText("oc") }
        val liteCache = File(lite, "model_2_mnn_cachefile.bin").also { it.writeText("oc2") }
        File(main, "w.static").writeText("s")
        File(lite, ".mnn_cache_version").writeText("v")

        MmapCacheClearPolicy.clearDirectoryPreservingRuntimeCachefiles(mmapRoot)

        assertTrue(mainCache.exists())
        assertEquals("oc", mainCache.readCode())
        assertTrue(liteCache.exists())
        assertFalse(File(main, "w.static").exists())
        assertFalse(File(lite, ".mnn_cache_version").exists())
    }

    @Test
    fun clearDirectory_preservesCachefilesUnderBackendBuckets() {
        val mmapRoot = tmp.newFolder("mmap")
        val cpu = File(mmapRoot, "SUMMARY/main/cpu").also { it.mkdirs() }
        val opencl = File(mmapRoot, "SUMMARY/main/opencl").also { it.mkdirs() }
        val npu = File(mmapRoot, "SUMMARY/main/npu").also { it.mkdirs() }
        val ocCache = File(opencl, "model_1_mnn_cachefile.bin").also { it.writeText("oc") }
        val npuCache = File(npu, "model_1_mnn_cachefile.bin").also { it.writeText("npu") }
        File(cpu, "w.static").writeText("s")
        File(opencl, "w.static").writeText("g")

        MmapCacheClearPolicy.clearDirectoryPreservingRuntimeCachefiles(mmapRoot)

        assertTrue(ocCache.exists())
        assertTrue(npuCache.exists())
        assertFalse(File(cpu, "w.static").exists())
        assertFalse(File(opencl, "w.static").exists())
    }

    @Test
    fun clearDirectory_preservesOpenClSerialSidecarAndReadySnapshot() {
        val mmapRoot = tmp.newFolder("mmap_serial")
        val opencl = File(mmapRoot, "SUMMARY/main/opencl").also { it.mkdirs() }
        val cache = File(opencl, "model_1_mnn_cachefile.bin").also { it.writeText("oc") }
        val sidecar = File(opencl, OpenClRuntimeCachePolicy.CHUNK_PROGRESS_FILE).also {
            it.writeText("1,2,4,8,16,32,64,128,256,512")
        }
        val snap = File(opencl, OpenClRuntimeCachePolicy.READY_SNAPSHOT_FILE).also {
            it.writeText("ready")
        }
        val limits = File(opencl, OpenClRuntimeCachePolicy.RUNTIME_CHUNK_LIMITS_FILE).also {
            it.writeText("1,2,4,8,16,32,64,128,256,512")
        }
        File(opencl, "w.static").writeText("g")

        MmapCacheClearPolicy.clearDirectoryPreservingRuntimeCachefiles(mmapRoot)

        assertTrue(cache.exists())
        assertTrue(sidecar.exists())
        assertEquals("1,2,4,8,16,32,64,128,256,512", sidecar.readCode())
        assertTrue(snap.exists())
        assertEquals("ready", snap.readCode())
        assertTrue(limits.exists())
        assertEquals("1,2,4,8,16,32,64,128,256,512", limits.readCode())
        assertFalse(File(opencl, "w.static").exists())
    }

    @Test
    fun describeDirectory_reportsCacheAndStaticBytes() {
        val dir = tmp.newFolder("main")
        File(dir, "model_1_mnn_cachefile.bin").writeBytes(ByteArray(100))
        File(dir, "0.static").writeBytes(ByteArray(50))
        val desc = MmapCacheClearPolicy.describeDirectory(dir)
        assertTrue(desc.contains("cacheCount=1"))
        assertTrue(desc.contains("cacheBytes=100"))
        assertTrue(desc.contains("staticCount=1"))
        assertTrue(desc.contains("staticBytes=50"))
        assertEquals(50L, MmapCacheClearPolicy.staticMmapBytes(dir))
    }
}
