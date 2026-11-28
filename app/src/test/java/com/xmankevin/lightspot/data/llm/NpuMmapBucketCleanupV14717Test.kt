package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

import com.xmankevin.lightspot.data.llm.residency.ResidencyRetryUnloadPolicy
class NpuMmapBucketCleanupV14717Test {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun deleteNpuBuckets_removesNpuOnly_preservesOpenClAndCpu() {
        val root = tmp.newFolder("mnn_data")
        val main = File(root, "mmap/SUMMARY/main").also { it.mkdirs() }
        val opencl = File(main, "opencl").also { it.mkdirs() }
        val npu = File(main, "npu").also { it.mkdirs() }
        val cpuStatic = File(main, "weights.static").also { it.writeText("cpu") }
        File(opencl, "x_mnn_cachefile.bin").writeText("ocl")
        File(npu, "dead.bin").writeText("npu")

        val removed = ResidencyRetryUnloadPolicy.deleteNpuMmapBuckets(root)
        assertTrue(removed > 0)
        assertFalse(npu.exists())
        assertTrue(opencl.exists())
        assertTrue(File(opencl, "x_mnn_cachefile.bin").exists())
        assertTrue(cpuStatic.exists())
    }
}
