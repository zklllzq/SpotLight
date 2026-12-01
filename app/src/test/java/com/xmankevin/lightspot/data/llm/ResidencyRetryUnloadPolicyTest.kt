package com.xmankevin.lightspot.data.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

import com.xmankevin.lightspot.data.llm.engine.ResourcePressureState
import com.xmankevin.lightspot.data.llm.residency.ResidencyRetryUnloadPolicy
import com.xmankevin.lightspot.test.guard.SourceGuard
import com.xmankevin.lightspot.test.guard.hasCode
class ResidencyRetryUnloadPolicyTest {

    @Test
    fun `residency ON without pressure skips unload on retry`() {
        assertFalse(
            ResidencyRetryUnloadPolicy.shouldForceUnloadOnRetry(
                residencySkipIdleUnload = true,
                resourcePressure = ResourcePressureState(),
                forceUnload = false,
                nonRoutinePathSwitch = false,
            ),
        )
    }

    @Test
    fun `resource pressure forces unload even with residency`() {
        assertTrue(
            ResidencyRetryUnloadPolicy.shouldForceUnloadOnRetry(
                residencySkipIdleUnload = true,
                resourcePressure = ResourcePressureState(lowMemory = true),
                forceUnload = false,
            ),
        )
    }

    @Test
    fun `explicit forceUnload always unloads`() {
        assertTrue(
            ResidencyRetryUnloadPolicy.shouldForceUnloadOnRetry(
                residencySkipIdleUnload = true,
                resourcePressure = ResourcePressureState(),
                forceUnload = true,
            ),
        )
    }

    @Test
    fun `non-routine path switch forces unload`() {
        assertTrue(
            ResidencyRetryUnloadPolicy.shouldForceUnloadOnRetry(
                residencySkipIdleUnload = true,
                resourcePressure = ResourcePressureState(),
                forceUnload = false,
                nonRoutinePathSwitch = true,
            ),
        )
    }

    @Test
    fun `Main to Main Lite is not routine path switch`() {
        assertFalse(
            ResidencyRetryUnloadPolicy.isRoutineSummaryPathSwitch(
                "/data/mnn/summary/main",
                "/data/mnn/summary/main_lite",
            ),
        )
    }

    @Test
    fun `Main to Main is routine only when same path`() {
        assertTrue(
            ResidencyRetryUnloadPolicy.isRoutineSummaryPathSwitch(
                "/data/mnn/summary/model_1",
                "/data/mnn/summary/model_1",
                fromIsMainLite = false,
                toIsMainLite = false,
            ),
        )
        assertFalse(
            ResidencyRetryUnloadPolicy.isRoutineSummaryPathSwitch(
                "/data/mnn/summary/model_1",
                "/data/mnn/summary/model_2",
                fromIsMainLite = false,
                toIsMainLite = false,
            ),
        )
    }

    @Test
    fun `model timestamp Main path uses main mmap bucket`() {
        val root = java.io.File("/tmp/mnn_data")
        val main = ResidencyRetryUnloadPolicy.resolveMmapDirectory(
            root,
            com.xmankevin.lightspot.data.prefs.ModelSlot.SUMMARY,
            isMainLitePath = false,
        )
        assertTrue(main.absolutePath.endsWith("mmap/SUMMARY/main"))
    }

    @Test
    fun `resolveMmapDirectory separates Main and Main Lite`() {
        val root = java.io.File("/tmp/mnn_data")
        val main = ResidencyRetryUnloadPolicy.resolveMmapDirectory(
            root,
            com.xmankevin.lightspot.data.prefs.ModelSlot.SUMMARY,
            isMainLitePath = false,
        )
        val lite = ResidencyRetryUnloadPolicy.resolveMmapDirectory(
            root,
            com.xmankevin.lightspot.data.prefs.ModelSlot.SUMMARY,
            isMainLitePath = true,
        )
        assertTrue(main.absolutePath.endsWith("mmap/SUMMARY/main"))
        assertTrue(lite.absolutePath.endsWith("mmap/SUMMARY/main_lite"))
        assertNotEquals(main.absolutePath, lite.absolutePath)
    }

    @Test
    fun `resolveMmapDirectory separates cpu and opencl backend buckets`() {
        val root = java.io.File("/tmp/mnn_data")
        val slot = com.xmankevin.lightspot.data.prefs.ModelSlot.SUMMARY
        val cpu = ResidencyRetryUnloadPolicy.resolveMmapDirectory(root, slot, isMainLitePath = false, backend = "mnn_cpu")
        val opencl = ResidencyRetryUnloadPolicy.resolveMmapDirectory(root, slot, isMainLitePath = false, backend = "mnn_opencl")
        val hexagon = ResidencyRetryUnloadPolicy.resolveMmapDirectory(root, slot, isMainLitePath = false, backend = "mnn_hexagon")
        assertTrue(cpu.absolutePath.endsWith("mmap/SUMMARY/main"))
        assertTrue(opencl.absolutePath.endsWith("mmap/SUMMARY/main/opencl"))
        assertTrue(hexagon.absolutePath.endsWith("mmap/SUMMARY/main/hexagon"))
        assertNotEquals(cpu.absolutePath, opencl.absolutePath)
        assertNotEquals(cpu.absolutePath, hexagon.absolutePath)
    }

    @Test
    fun `mmapBackendBucket maps labels`() {
        assertEquals("opencl", ResidencyRetryUnloadPolicy.mmapBackendBucket("mnn_opencl"))
        assertEquals("hexagon", ResidencyRetryUnloadPolicy.mmapBackendBucket("hexagon"))
        assertEquals("hexagon", ResidencyRetryUnloadPolicy.mmapBackendBucket("mnn_hexagon"))
        assertNull(ResidencyRetryUnloadPolicy.mmapBackendBucket("cpu"))
        assertNull(ResidencyRetryUnloadPolicy.mmapBackendBucket("mnn_cpu"))
        assertNull(ResidencyRetryUnloadPolicy.mmapBackendBucket("mnn_qnn"))
        assertNull(ResidencyRetryUnloadPolicy.mmapBackendBucket(null))
        assertTrue("hexagon" in ResidencyRetryUnloadPolicy.MMAP_BACKEND_BUCKETS)
        assertFalse("npu" in ResidencyRetryUnloadPolicy.MMAP_BACKEND_BUCKETS)
    }

    @Test
    fun `prepareSlotMmapDirectory moves legacy hexagon weights out of the CPU variant root`() {
        val tmp = java.io.File.createTempFile("mmap", "root").apply {
            delete()
            mkdirs()
        }
        try {
            val slot = com.xmankevin.lightspot.data.prefs.ModelSlot.SUMMARY
            val variant = java.io.File(tmp, "mmap/SUMMARY/main").apply { mkdirs() }
            val weight = java.io.File(variant, "hexagon_w_00000000000000ab.bin").apply { writeText("hx") }
            val static = java.io.File(variant, "0_0_0_1_0.static").apply { writeText("s") }
            val prepared = ResidencyRetryUnloadPolicy.prepareSlotMmapDirectory(tmp, slot, false, "hexagon")
            assertEquals(java.io.File(variant, "hexagon").absolutePath, prepared.dir.absolutePath)
            assertEquals(1, prepared.hexagonWeightsMoved)
            assertFalse(weight.exists())
            assertTrue(java.io.File(variant, "hexagon/hexagon_w_00000000000000ab.bin").exists())
            assertTrue("CPU .static 留在变体根", static.exists())
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun `prepareSlotMmapDirectory for CPU does not create empty hexagon bucket`() {
        val tmp = java.io.File.createTempFile("mmap", "root").apply {
            delete()
            mkdirs()
        }
        try {
            val slot = com.xmankevin.lightspot.data.prefs.ModelSlot.SUMMARY
            val prepared = ResidencyRetryUnloadPolicy.prepareSlotMmapDirectory(tmp, slot, false, "cpu")
            assertTrue(prepared.dir.absolutePath.endsWith("mmap/SUMMARY/main"))
            assertEquals(0, prepared.hexagonWeightsMoved)
            assertFalse(java.io.File(prepared.dir, "hexagon").exists())
            assertFalse(java.io.File(prepared.dir, "cpu").exists())
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun `migrateLegacyRuntimeCachefiles moves cachefile into backend dir`() {
        val tmp = java.io.File.createTempFile("mmap", "root").apply {
            delete()
            mkdirs()
        }
        try {
            val variant = java.io.File(tmp, "main").apply { mkdirs() }
            val cache = java.io.File(variant, "model_1_mnn_cachefile.bin").apply { writeText("oc") }
            val junk = java.io.File(variant, "w.static").apply { writeText("s") }
            val dest = java.io.File(variant, "opencl")
            val moved = ResidencyRetryUnloadPolicy.migrateLegacyRuntimeCachefiles(variant, dest)
            assertTrue(moved >= 1)
            assertTrue(java.io.File(dest, "model_1_mnn_cachefile.bin").exists())
            assertFalse(cache.exists())
            assertTrue(junk.exists())
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun `migrateLegacyStaticMmap restores static from cpu subdir to variant`() {
        val tmp = java.io.File.createTempFile("mmap", "root").apply {
            delete()
            mkdirs()
        }
        try {
            val variant = java.io.File(tmp, "main").apply { mkdirs() }
            val cpu = java.io.File(variant, "cpu").apply { mkdirs() }
            val staticFile = java.io.File(cpu, "0_0_0_1_0.static").apply { writeText("s") }
            val cache = java.io.File(variant, "model_1_mnn_cachefile.bin").apply { writeText("oc") }
            val moved = ResidencyRetryUnloadPolicy.migrateLegacyStaticMmap(cpu, variant)
            assertTrue(moved >= 1)
            assertTrue(java.io.File(variant, "0_0_0_1_0.static").exists())
            assertFalse(staticFile.exists())
            assertTrue(cache.exists())
        } finally {
            tmp.deleteRecursively()
        }
    }

    @Test
    fun `encoderTuningCacheKey separates Main and Main Lite`() {
        val slot = com.xmankevin.lightspot.data.prefs.ModelSlot.SUMMARY
        val mainKey = ResidencyRetryUnloadPolicy.encoderTuningCacheKey(slot, "mnn_hexagon", isMainLitePath = false)
        val liteKey = ResidencyRetryUnloadPolicy.encoderTuningCacheKey(slot, "mnn_hexagon", isMainLitePath = true)
        assertNotEquals(mainKey, liteKey)
    }

    @Test
    fun `residency OFF defaults to unload on retry`() {
        assertTrue(
            ResidencyRetryUnloadPolicy.shouldForceUnloadOnRetry(
                residencySkipIdleUnload = false,
                resourcePressure = ResourcePressureState(),
                forceUnload = false,
            ),
        )
    }

    @Test
    fun structuredParseFailureReload_forcesUnloadUnderResidency() {
        val generate = SourceGuard.read("data/llm/engine/LlmOnDeviceGenerate.kt")
        val favorite = SourceGuard.read("data/llm/favoritesummary/FavoriteSummaryRunner.kt")
        for (src in listOf(generate, favorite)) {
            assertTrue(src.hasCode("if (!skipExpensiveReload) {"))
            assertFalse("解析失败重载禁止只 resetSession", src.hasCode("safeUnloadForRetry()"))
        }
        assertTrue(generate.hasCode("if (router.engine.isLoaded()) { router.safeUnloadForRetry(forceUnload = true) }"))
        assertTrue(favorite.hasCode("if (rt.engineAccess.engine.isLoaded()) { llm.safeUnloadForRetry(forceUnload = true) }"))
    }
}
