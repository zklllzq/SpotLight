package com.xmankevin.lightspot.data.llm

import com.xmankevin.lightspot.data.llm.engine.clearOnDeviceDeploymentArtifacts
import com.xmankevin.lightspot.data.llm.engine.resolveManagedModelCleanupTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.io.path.createTempDirectory

class OnDeviceLlmCleanupHelpersTest {

    @Test
    fun resolveManagedModelCleanupTarget_deletesWholeImportedModelDirectory() {
        val slotDir = createTempDirectory(prefix = "slot_dir_").toFile()
        try {
            val modelDir = slotDir.resolve("model_123").apply { mkdirs() }
            val modelFile = modelDir.resolve("llm.mnn").apply { writeText("x") }

            assertEquals(
                modelDir.canonicalFile,
                resolveManagedModelCleanupTarget(modelFile.absolutePath, slotDir)?.canonicalFile
            )
        } finally {
            slotDir.deleteRecursively()
        }
    }

    @Test
    fun clearOnDeviceDeploymentArtifacts_removesModelsAndTempArtifactsButKeepsGeneratedData() {
        val root = createTempDirectory(prefix = "on_device_cleanup_").toFile()
        try {
            val filesDir = root.resolve("files").apply { mkdirs() }
            val cacheDir = root.resolve("cache").apply { mkdirs() }

            filesDir.resolve("on_device_llm_models/summary/model_1").apply { mkdirs() }
                .resolve("llm.mnn").writeText("main")
            filesDir.resolve("mnn_data/mmap/SUMMARY").apply { mkdirs() }
                .resolve("cache.bin").writeText("mmap")
            cacheDir.resolve("on_device_llm_import_1.zip").writeText("zip")
            cacheDir.resolve("draft_extract_1").apply { mkdirs() }
                .resolve("llm.mnn").writeText("draft")
            filesDir.resolve("article_insights").apply { mkdirs() }
                .resolve("saved.json").writeText("keep")

            val removedCount = clearOnDeviceDeploymentArtifacts(filesDir, cacheDir)

            assertEquals(4, removedCount)
            assertFalse(filesDir.resolve("on_device_llm_models").exists())
            assertFalse(filesDir.resolve("mnn_data/mmap").exists())
            assertFalse(cacheDir.resolve("on_device_llm_import_1.zip").exists())
            assertFalse(cacheDir.resolve("draft_extract_1").exists())
            assertTrue(filesDir.resolve("article_insights/saved.json").exists())
        } finally {
            root.deleteRecursively()
        }
    }
}
